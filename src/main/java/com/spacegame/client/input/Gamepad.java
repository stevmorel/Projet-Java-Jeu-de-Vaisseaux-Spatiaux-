package com.spacegame.client.input;

import java.lang.invoke.MethodHandle;
import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.util.Optional;

/**
 * Manette de jeu (Xbox ou compatible XInput) lue directement dans la bibliothèque système de Windows
 * ({@code xinput1_4.dll}) grâce à l'API « Foreign Function & Memory » de Java SE ({@code java.lang.foreign},
 * Java 22 et plus) : aucune bibliothèque externe. L'API est appelée par réflexion, pour que le projet compile
 * aussi en Java 17 ; sur une version trop ancienne ou un autre système, la manette est simplement indisponible.
 * <p>
 * À interroger régulièrement avec {@link #poll()} (une fois par image).
 */
public final class Gamepad {

    // Boutons XInput
    public static final int DPAD_UP = 0x0001;
    public static final int DPAD_DOWN = 0x0002;
    public static final int DPAD_LEFT = 0x0004;
    public static final int DPAD_RIGHT = 0x0008;
    public static final int START = 0x0010;
    public static final int BACK = 0x0020;
    public static final int LEFT_THUMB = 0x0040;
    public static final int RIGHT_THUMB = 0x0080;
    public static final int LB = 0x0100;
    public static final int RB = 0x0200;
    public static final int A = 0x1000;
    public static final int B = 0x2000;
    public static final int X = 0x4000;
    public static final int Y = 0x8000;
    // Bits « virtuels » ajoutés par cette classe : gâchettes et directions des sticks vues comme des boutons
    public static final int LT_BIT = 0x10000;
    public static final int RT_BIT = 0x20000;
    public static final int LS_UP = 0x40000;
    public static final int LS_DOWN = 0x80000;
    public static final int LS_LEFT = 0x100000;
    public static final int LS_RIGHT = 0x200000;

    private static final int ERROR_SUCCESS = 0;
    /** Zone morte des sticks (valeurs XInput recommandées). */
    private static final double STICK_DEADZONE = 7849 / 32767.0;
    private static final double TRIGGER_THRESHOLD = 30 / 255.0;

    private final MethodHandle getState;
    private final MethodHandle setState;
    private final Object stateBuffer;
    private final Object vibrationBuffer;
    private final Method getShort;
    private final Method getByte;
    private final Method setShort;
    private final Object shortLayout;
    private final Object byteLayout;
    private final String status;

    private int index = -1;
    private long nextScan;
    private int buttons;
    private int previousButtons;
    private double leftX;
    private double leftY;
    private double rightX;
    private double rightY;
    private double leftTrigger;
    private double rightTrigger;
    private double rumbleTime;
    private boolean activity;

    private Gamepad(MethodHandle getState, MethodHandle setState, Object stateBuffer, Object vibrationBuffer,
                    Method getShort, Method getByte, Method setShort, Object shortLayout, Object byteLayout,
                    String status) {
        this.getState = getState;
        this.setState = setState;
        this.stateBuffer = stateBuffer;
        this.vibrationBuffer = vibrationBuffer;
        this.getShort = getShort;
        this.getByte = getByte;
        this.setShort = setShort;
        this.shortLayout = shortLayout;
        this.byteLayout = byteLayout;
        this.status = status;
    }

    private static Gamepad shared;

    /** Manette partagée par tout le jeu (ouverte au premier appel). */
    public static synchronized Gamepad shared() {
        if (shared == null) {
            shared = open();
        }
        return shared;
    }

    /** Ouvre XInput ; ne lève jamais d'exception (manette indisponible avec une explication). */
    static Gamepad open() {
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) {
            return unavailable("Manette : prise en charge sous Windows (XInput)");
        }
        if (Runtime.version().feature() < 22) {
            return unavailable("Manette : Java 22 ou plus requis (Java " + Runtime.version().feature() + " détecté)");
        }
        for (String lib : new String[]{"xinput1_4", "xinput9_1_0", "xinput1_3"}) {
            try {
                Native nat = new Native(lib);
                MethodHandle get = nat.downcall("XInputGetState", true, int.class, Object.class);
                MethodHandle set = nat.downcall("XInputSetState", true, int.class, Object.class);
                Object state = nat.allocate(16);
                Object vib = nat.allocate(4);
                return new Gamepad(get, set, state, vib, nat.getShort, nat.getByte, nat.setShort, nat.javaShort,
                        nat.javaByte, "Manette : XInput prêt (" + lib + ")");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                // bibliothèque suivante
            }
        }
        return unavailable("Manette : XInput introuvable sur ce système");
    }

    private static Gamepad unavailable(String why) {
        return new Gamepad(null, null, null, null, null, null, null, null, null, why);
    }

    /** Vrai si XInput a pu être chargé (une manette peut quand même être débranchée). */
    public boolean supported() {
        return getState != null;
    }

    /** Vrai si une manette est branchée. */
    public boolean connected() {
        return index >= 0;
    }

    /** Explication affichée dans les Options. */
    public String status() {
        if (!supported()) {
            return status;
        }
        return connected() ? "Manette connectée (joueur " + (index + 1) + ")" : "Aucune manette branchée";
    }

    /** Lit l'état de la manette (à appeler une fois par image). */
    public synchronized void poll(double dt) {
        previousButtons = buttons;
        activity = false;
        if (!supported()) {
            return;
        }
        long now = System.nanoTime();
        if (index < 0) {
            if (now < nextScan) {
                return; // interroger une manette absente est lent : on ne cherche que toutes les 2 s
            }
            nextScan = now + 2_000_000_000L;
            for (int i = 0; i < 4 && index < 0; i++) {
                if (read(i)) {
                    index = i;
                }
            }
            if (index < 0) {
                clearState();
                return;
            }
        } else if (!read(index)) {
            index = -1;
            clearState();
            return;
        }
        if (rumbleTime > 0) {
            rumbleTime -= dt;
            if (rumbleTime <= 0) {
                vibrate(0, 0);
            }
        }
        activity = buttons != previousButtons || leftTrigger > TRIGGER_THRESHOLD || rightTrigger > TRIGGER_THRESHOLD
                || Math.hypot(leftX, leftY) > 0 || Math.hypot(rightX, rightY) > 0;
    }

    private boolean read(int user) {
        try {
            int result = (int) getState.invoke(user, stateBuffer);
            if (result != ERROR_SUCCESS) {
                return false;
            }
            buttons = Short.toUnsignedInt((short) getShort.invoke(stateBuffer, shortLayout, 4L));
            leftTrigger = Byte.toUnsignedInt((byte) getByte.invoke(stateBuffer, byteLayout, 6L)) / 255.0;
            rightTrigger = Byte.toUnsignedInt((byte) getByte.invoke(stateBuffer, byteLayout, 7L)) / 255.0;
            double[] l = deadzone((short) getShort.invoke(stateBuffer, shortLayout, 8L),
                    (short) getShort.invoke(stateBuffer, shortLayout, 10L));
            double[] r = deadzone((short) getShort.invoke(stateBuffer, shortLayout, 12L),
                    (short) getShort.invoke(stateBuffer, shortLayout, 14L));
            leftX = l[0];
            leftY = -l[1]; // XInput : haut = positif ; écran : haut = négatif
            rightX = r[0];
            rightY = -r[1];
            if (leftTrigger > 0.45) {
                buttons |= LT_BIT;
            }
            if (rightTrigger > 0.45) {
                buttons |= RT_BIT;
            }
            if (leftY < -0.55) {
                buttons |= LS_UP;
            }
            if (leftY > 0.55) {
                buttons |= LS_DOWN;
            }
            if (leftX < -0.55) {
                buttons |= LS_LEFT;
            }
            if (leftX > 0.55) {
                buttons |= LS_RIGHT;
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private void clearState() {
        buttons = 0;
        leftX = 0;
        leftY = 0;
        rightX = 0;
        rightY = 0;
        leftTrigger = 0;
        rightTrigger = 0;
    }

    /** Zone morte radiale, puis remise à l'échelle 0..1. */
    static double[] deadzone(short rawX, short rawY) {
        double x = Math.max(-1, rawX / 32767.0);
        double y = Math.max(-1, rawY / 32767.0);
        double m = Math.hypot(x, y);
        if (m < STICK_DEADZONE) {
            return new double[]{0, 0};
        }
        double k = Math.min(1, (m - STICK_DEADZONE) / (1 - STICK_DEADZONE)) / m;
        return new double[]{x * k, y * k};
    }

    /** Fait vibrer la manette (forces 0 à 1) pendant {@code seconds}. */
    public synchronized void rumble(double low, double high, double seconds) {
        if (!connected()) {
            return;
        }
        vibrate(low, high);
        rumbleTime = Math.max(rumbleTime, seconds);
    }

    private void vibrate(double low, double high) {
        try {
            setShort.invoke(vibrationBuffer, shortLayout, 0L, (short) (int) Math.round(Math.max(0, Math.min(1, low)) * 65535));
            setShort.invoke(vibrationBuffer, shortLayout, 2L, (short) (int) Math.round(Math.max(0, Math.min(1, high)) * 65535));
            int ignored = (int) setState.invoke(index, vibrationBuffer);
            if (ignored != ERROR_SUCCESS) {
                rumbleTime = 0;
            }
        } catch (Throwable t) {
            rumbleTime = 0;
        }
    }

    /** Pour les tests : impose un état (boutons et stick gauche) comme si la manette l'avait envoyé. */
    public synchronized void simulate(int newButtons, double lx, double ly) {
        previousButtons = buttons;
        buttons = newButtons;
        leftX = lx;
        leftY = ly;
        activity = true;
    }

    public synchronized boolean held(int button) {
        return (buttons & button) != 0;
    }

    /** Vrai seulement à l'image où le bouton vient d'être enfoncé. */
    public synchronized boolean pressed(int button) {
        return (buttons & button) != 0 && (previousButtons & button) == 0;
    }

    public synchronized double leftX() {
        return leftX;
    }

    public synchronized double leftY() {
        return leftY;
    }

    public synchronized double rightX() {
        return rightX;
    }

    public synchronized double rightY() {
        return rightY;
    }

    public synchronized double leftTrigger() {
        return leftTrigger;
    }

    public synchronized double rightTrigger() {
        return rightTrigger;
    }

    /** Vrai si la manette a été utilisée à cette image (pour basculer automatiquement en mode manette). */
    public synchronized boolean hadActivity() {
        return activity;
    }

    // ------------------------------------------------------------------------------------------
    // Accès à java.lang.foreign par réflexion
    // ------------------------------------------------------------------------------------------

    /** Petite enveloppe autour de l'API Foreign Function & Memory (appelée par réflexion). */
    static final class Native {
        private final Object linker;
        private final Class<?> linkerType;
        private final Class<?> lookupType;
        private final Object lookup;
        private final Object arena;
        private final Class<?> memoryLayout;
        private final Class<?> segment;
        private final Class<?> descriptor;
        private final Class<?> option;
        private final Object javaInt;
        private final Object address;
        final Object javaShort;
        final Object javaByte;
        final Method getShort;
        final Method getByte;
        final Method setShort;

        /** Ouvre une bibliothèque du système (ex. {@code xinput1_4}, {@code kernel32}, {@code libc.so.6}). */
        Native(String library) throws ReflectiveOperationException {
            Class<?> arenaClass = Class.forName("java.lang.foreign.Arena");
            Class<?> lookupClass = Class.forName("java.lang.foreign.SymbolLookup");
            Class<?> linkerClass = Class.forName("java.lang.foreign.Linker");
            Class<?> valueLayout = Class.forName("java.lang.foreign.ValueLayout");
            memoryLayout = Class.forName("java.lang.foreign.MemoryLayout");
            segment = Class.forName("java.lang.foreign.MemorySegment");
            descriptor = Class.forName("java.lang.foreign.FunctionDescriptor");
            option = Class.forName("java.lang.foreign.Linker$Option");
            linkerType = linkerClass;
            lookupType = lookupClass;
            arena = arenaClass.getMethod("global").invoke(null);
            lookup = lookupClass.getMethod("libraryLookup", String.class, arenaClass).invoke(null, library, arena);
            linker = linkerClass.getMethod("nativeLinker").invoke(null);
            javaInt = valueLayout.getField("JAVA_INT").get(null);
            javaShort = valueLayout.getField("JAVA_SHORT").get(null);
            javaByte = valueLayout.getField("JAVA_BYTE").get(null);
            address = valueLayout.getField("ADDRESS").get(null);
            getShort = segment.getMethod("get", Class.forName("java.lang.foreign.ValueLayout$OfShort"), long.class);
            getByte = segment.getMethod("get", Class.forName("java.lang.foreign.ValueLayout$OfByte"), long.class);
            setShort = segment.getMethod("set", Class.forName("java.lang.foreign.ValueLayout$OfShort"), long.class,
                    short.class);
        }

        /**
         * Fonction native renvoyant un entier ({@code returnsInt}) et prenant des arguments {@code int.class}
         * (entier 32 bits) ou {@code Object.class} (pointeur vers un bloc mémoire).
         */
        MethodHandle downcall(String name, boolean returnsInt, Class<?>... args) throws ReflectiveOperationException {
            Optional<?> symbol = (Optional<?>) lookupType.getMethod("find", String.class).invoke(lookup, name);
            Object address0 = symbol.orElseThrow(() -> new NoSuchMethodException(name));
            Object layouts = Array.newInstance(memoryLayout, args.length);
            for (int i = 0; i < args.length; i++) {
                Array.set(layouts, i, args[i] == int.class ? javaInt : address);
            }
            Object desc = returnsInt
                    ? descriptor.getMethod("of", memoryLayout, layouts.getClass()).invoke(null, javaInt, layouts)
                    : descriptor.getMethod("ofVoid", layouts.getClass()).invoke(null, layouts);
            Object options = Array.newInstance(option, 0);
            Method m = linkerType.getMethod("downcallHandle", segment, descriptor, options.getClass());
            return (MethodHandle) m.invoke(linker, address0, desc, options);
        }

        /** Bloc mémoire natif de {@code size} octets, mis à zéro. */
        Object allocate(long size) throws ReflectiveOperationException {
            Method m = Class.forName("java.lang.foreign.SegmentAllocator").getMethod("allocate", long.class);
            return m.invoke(arena, size);
        }
    }

    /**
     * Vérifie que l'appel de fonctions natives par réflexion fonctionne sur cette machine (identifiant du
     * processus via kernel32 sous Windows ou la libc sous Linux). Renvoie {@code -1} si indisponible.
     */
    public static long nativeSelfTest() {
        try {
            boolean windows = System.getProperty("os.name", "").toLowerCase().contains("win");
            Native nat = new Native(windows ? "kernel32" : "libc.so.6");
            MethodHandle pid = nat.downcall(windows ? "GetCurrentProcessId" : "getpid", true);
            Object buf = nat.allocate(16);
            nat.setShort.invoke(buf, nat.javaShort, 4L, (short) 0x1234);
            short back = (short) nat.getShort.invoke(buf, nat.javaShort, 4L);
            return back == 0x1234 ? ((Number) pid.invoke()).longValue() : -1;
        } catch (Throwable t) {
            return -1;
        }
    }
}
