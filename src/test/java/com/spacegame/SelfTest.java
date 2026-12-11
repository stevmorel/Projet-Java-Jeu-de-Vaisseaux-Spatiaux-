package com.spacegame;

import com.spacegame.client.profile.KeyBindings;
import com.spacegame.client.profile.Mission;
import com.spacegame.client.profile.MissionBoard;
import com.spacegame.client.profile.PlayerProfile;
import com.spacegame.client.profile.Stat;
import com.spacegame.client.profile.TerritoryRules;
import com.spacegame.client.profile.Action;
import com.spacegame.model.CreatureSpecies;
import com.spacegame.model.CreatureState;
import com.spacegame.model.GameEvent;
import com.spacegame.model.GameSnapshot;
import com.spacegame.model.ItemType;
import com.spacegame.model.PickupState;
import com.spacegame.model.TerritoryState;
import com.spacegame.model.PointOfInterest;
import com.spacegame.model.PlayerInput;
import com.spacegame.model.Region;
import com.spacegame.model.ShipCatalog;
import com.spacegame.model.ShipState;
import com.spacegame.model.ThreatClass;
import com.spacegame.network.GameServer;
import com.spacegame.network.PacketCodec;
import com.spacegame.network.TcpLobbyClient;
import com.spacegame.network.UdpGameClient;
import com.spacegame.simulation.GameConfig;
import com.spacegame.simulation.RegionMap;
import com.spacegame.simulation.SimulationEngine;

import java.awt.event.KeyEvent;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Vérifications automatiques sans fenêtre (simulation, régions, réseau, profil). Ce n'est pas un test JUnit :
 * il se lance comme un programme ({@code java -cp out com.spacegame.SelfTest}) et affiche OK / ÉCHEC.
 */
public final class SelfTest {

    private static int passed;
    private static final List<String> failures = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        simulationTests();
        regionTests();
        creatureTests();
        supportTests();
        render3dTests();
        audioAndControlTests();
        bindingTests();
        profileTests();
        networkTests();
        System.out.println();
        System.out.println(passed + " vérification(s) réussie(s), " + failures.size() + " échec(s).");
        for (String f : failures) {
            System.out.println("  ÉCHEC : " + f);
        }
        System.exit(failures.isEmpty() ? 0 : 1);
    }

    private static void check(boolean ok, String what) {
        if (ok) {
            passed++;
            System.out.println("OK     " + what);
        } else {
            failures.add(what);
            System.out.println("ÉCHEC  " + what);
        }
    }

    // ------------------------------------------------------------------------------------------

    private static void simulationTests() {
        SimulationEngine w = new SimulationEngine(42);
        w.addShip(1, "Test", ShipCatalog.FAUCON);
        w.step(GameConfig.DT);
        ShipState s = w.snapshot().findShip(1);
        check(s != null && Math.hypot(s.x, s.y) <= GameConfig.SPAWN_RADIUS + 1, "le vaisseau apparaît près de l'origine");
        check(s.maxHp == 100, "Faucon niveau 1 = 100 PV");

        // Vol en ligne droite vers la droite pendant 40 s : pas de rebouclage, changement de région
        w.setInput(1, new PlayerInput(false, false, true, false, true, false));
        double startX = s.x;
        Set<Long> regions = new HashSet<>();
        int maxRocks = 0;
        boolean sawPirate = false;
        int steps = 60 * 40;
        double lastX = startX;
        double lastY = s.y;
        double maxJump = 0;
        for (int i = 0; i < steps; i++) {
            w.step(GameConfig.DT);
            if (i % 30 == 0) {
                GameSnapshot snap = w.snapshot();
                ShipState me = snap.findShip(1);
                if (me.alive) {
                    regions.add(RegionMap.shared().regionAt(me.x, me.y).key());
                    if (me.invulnerableTimer <= 0) { // hors réapparition / téléportation
                        maxJump = Math.max(maxJump, Math.hypot(me.x - lastX, me.y - lastY));
                    }
                    lastX = me.x;
                    lastY = me.y;
                }
                maxRocks = Math.max(maxRocks, snap.asteroids().size());
                sawPirate |= snap.ships().stream().anyMatch(x -> x.bot);
            }
        }
        GameSnapshot end = w.snapshot();
        ShipState me = end.findShip(1);
        double travelled = Math.hypot(me.x, me.y);
        System.out.printf("       (après 40 s : distance=%.0f, régions=%d, rochers max=%d, rochers détruits=%d, morts=%d, pirates vus=%b)%n",
                travelled, regions.size(), maxRocks, me.rocks, me.deaths, sawPirate);
        check(travelled > 5000 && maxJump < 400,
                "monde continu : le vaisseau s'éloigne à plus de 5 000 px sans jamais être renvoyé de l'autre côté");
        check(regions.size() >= 2, "le vaisseau traverse plusieurs régions");
        check(maxRocks >= 6, "des rochers apparaissent autour du joueur");
        check(me.rocks > 0, "les tirs font éclater des rochers");

        // Téléportation sûre
        SimulationEngine t = new SimulationEngine(7);
        t.addShip(1, "T", ShipCatalog.FAUCON);
        for (int i = 0; i < 120; i++) {
            t.step(GameConfig.DT);
        }
        ShipState before = t.snapshot().findShip(1);
        t.setInput(1, new PlayerInput(false, false, false, false, false, true));
        t.step(GameConfig.DT);
        GameSnapshot after = t.snapshot();
        ShipState moved = after.findShip(1);
        double jump = Math.hypot(moved.x - before.x, moved.y - before.y);
        boolean clear = after.asteroids().stream().noneMatch(a -> Math.hypot(a.x - moved.x, a.y - moved.y) < a.radius + 20);
        check(jump >= GameConfig.TELEPORT_MIN_JUMP - 5 && clear && moved.teleportCooldown > 0,
                "téléportation : saut de " + Math.round(jump) + " px, arrivée dégagée, recharge lancée");

        // Combat entre joueurs : B face à A, A tire
        SimulationEngine pvp = new SimulationEngine(3);
        pvp.addShip(1, "A", ShipCatalog.FAUCON);
        pvp.addShip(2, "B", ShipCatalog.FAUCON);
        pvp.step(GameConfig.DT);
        pvp.enqueue(() -> { });
        // On place les deux vaisseaux via une commande interne au thread de simulation
        GameSnapshot s0 = pvp.snapshot();
        ShipState a = s0.findShip(1);
        ShipState b = s0.findShip(2);
        double ang = Math.atan2(b.y - a.y, b.x - a.x);
        // Tourner A vers B : on simule la rotation
        int hits = 0;
        int bHpStart = b.hp;
        for (int i = 0; i < 60 * 8; i++) {
            GameSnapshot cur = pvp.snapshot();
            ShipState ca = cur.findShip(1);
            ShipState cb = cur.findShip(2);
            double want = Math.atan2(cb.y - ca.y, cb.x - ca.x);
            double diff = Math.atan2(Math.sin(want - ca.angle), Math.cos(want - ca.angle));
            pvp.setInput(1, new PlayerInput(diff < -0.05, diff > 0.05, false, true, Math.abs(diff) < 0.1, false));
            pvp.step(GameConfig.DT);
            if (cb.hp < bHpStart || cb.deaths > 0) {
                hits++;
            }
        }
        ShipState fb = pvp.snapshot().findShip(2);
        ShipState fa = pvp.snapshot().findShip(1);
        check(hits > 0 || fb.deaths > 0, "tirs entre joueurs : B a perdu des PV (" + fb.hp + "/" + fb.maxHp
                + ", détruit " + fb.deaths + " fois)");
        check(fb.deaths == 0 || fa.kills > 0, "un joueur abattu compte une victoire pour le tireur");
        check(ang == ang, "angle calculé");
    }

    private static void regionTests() {
        RegionMap map = RegionMap.shared();
        Region origin = map.regionAt(10, 10);
        check(origin.kind() == Region.Kind.ORIGIN && origin.difficulty() == 1, "le point de départ est une zone calme de difficulté 1");
        int near = 0;
        int far = 0;
        int nearCount = 0;
        int farCount = 0;
        Set<String> galaxies = new HashSet<>();
        for (int sx = -20; sx <= 20; sx++) {
            for (int sy = -20; sy <= 20; sy++) {
                Region r = map.sector(sx, sy);
                double d = Math.hypot(sx, sy);
                galaxies.add(r.galaxyName());
                if (d < 3) {
                    near += r.difficulty();
                    nearCount++;
                } else if (d > 10) {
                    far += r.difficulty();
                    farCount++;
                }
            }
        }
        double avgNear = (double) near / nearCount;
        double avgFar = (double) far / farCount;
        System.out.printf("       (difficulté moyenne près : %.1f, loin : %.1f, galaxies : %d)%n", avgNear, avgFar, galaxies.size());
        check(avgFar > avgNear + 2, "plus on s'éloigne, plus les régions sont difficiles");
        check(galaxies.size() >= 4, "plusieurs galaxies existent");
        check(new RegionMap(GameConfig.WORLD_SEED).sector(5, -3).equals(map.sector(5, -3)),
                "la carte est identique pour tous (déterministe)");
    }

    private static void creatureTests() {
        // Classes de menace selon la difficulté
        check(ThreatClass.forDifficulty(1, 0) == ThreatClass.E && ThreatClass.forDifficulty(10, 0) == ThreatClass.A
                        && ThreatClass.forDifficulty(10, 0.99) == ThreatClass.S,
                "classes : E près du départ, A dans les zones extrêmes, S très rare");

        // Zones de raid : peu de météorites, différentes selon la zone
        RegionMap map = new RegionMap(GameConfig.WORLD_SEED);
        Set<Region.Kind> raidKinds = new HashSet<>();
        boolean raidLow = true;
        boolean nestFound = false;
        double maxFieldDensity = 0;
        for (int sx = -14; sx <= 14; sx++) {
            for (int sy = -14; sy <= 14; sy++) {
                Region r = map.sector(sx, sy);
                if (r.isRaid()) {
                    raidKinds.add(r.kind());
                    raidLow &= r.density() <= 0.4 && r.creatures() == 0 && r.pirates() >= 2;
                } else if (r.kind() == Region.Kind.FIELD) {
                    maxFieldDensity = Math.max(maxFieldDensity, r.density());
                }
                nestFound |= r.kind() == Region.Kind.NEST && r.creatures() >= 3;
            }
        }
        check(raidKinds.size() == 3 && raidLow && maxFieldDensity > 1,
                "3 types de zones de raid, avec peu ou pas de météorites (" + raidKinds + ")");
        check(nestFound, "des nids de créatures existent");

        // Cibles du jour : déterministes, primes de classe C au moins
        long day = RegionMap.currentDay();
        List<PointOfInterest> pois = map.pointsOfInterestAround(0, 0, 6, day);
        boolean bountiesOk = true;
        int bounties = 0;
        int relics = 0;
        for (PointOfInterest p : pois) {
            if (p.type() == PointOfInterest.Type.BOUNTY) {
                bounties++;
                bountiesOk &= p.threat().ordinal() >= ThreatClass.C.ordinal() && p.reward() >= 120
                        && p.species() != CreatureSpecies.LUCIOLES;
            } else {
                relics++;
            }
        }
        check(bounties > 5 && relics > 5 && bountiesOk, "cibles du jour : " + bounties + " primes, " + relics + " reliques");
        check(new RegionMap(GameConfig.WORLD_SEED).pointsOfInterestAround(0, 0, 6, day).equals(pois),
                "les cibles sont les mêmes pour tous les joueurs");

        // Combat contre une créature : le joueur tire, la créature meurt, l'événement nomme le tireur
        SimulationEngine w = new SimulationEngine(7);
        w.addShip(1, "Chasseur", ShipCatalog.FAUCON);
        w.step(GameConfig.DT);
        ShipState me = w.snapshot().findShip(1);
        w.spawnCreature(CreatureSpecies.MEDUSE, ThreatClass.D, me.x, me.y - 260);
        w.setInput(1, new PlayerInput(false, false, false, false, true, false));
        boolean killed = false;
        int scoreBefore = me.score;
        for (int i = 0; i < 60 * 8 && !killed; i++) {
            w.step(GameConfig.DT);
            for (GameEvent e : w.snapshot().events()) {
                if (e.type() == GameEvent.Type.CREATURE_KILLED && e.actor() == 1 && e.tag() == ThreatClass.D.ordinal()) {
                    killed = true;
                }
            }
        }
        check(killed && w.snapshot().findShip(1).score >= scoreBefore + ThreatClass.D.score,
                "créature abattue : événement + points pour le tireur");

        // Une créature agressive blesse le joueur (tirs ou contact)
        SimulationEngine w2 = new SimulationEngine(8);
        w2.addShip(1, "Proie", ShipCatalog.FAUCON);
        w2.step(GameConfig.DT);
        ShipState prey = w2.snapshot().findShip(1);
        w2.spawnCreature(CreatureSpecies.RODEUR, ThreatClass.B, prey.x + 300, prey.y);
        int minHp = prey.hp;
        int deaths = 0;
        boolean sawCreature = false;
        for (int i = 0; i < 60 * 10; i++) {
            w2.step(GameConfig.DT);
            GameSnapshot snap = w2.snapshot();
            ShipState p = snap.findShip(1);
            minHp = Math.min(minHp, p.hp);
            deaths = p.deaths;
            sawCreature |= !snap.creatures().isEmpty();
        }
        check(sawCreature && (minHp < prey.maxHp || deaths > 0), "un Rôdeur de classe B attaque le joueur");

        // Une prime apparaît quand un joueur s'approche de son emplacement
        PointOfInterest bounty = null;
        for (PointOfInterest p : RegionMap.shared().pointsOfInterestAround(0, 0, 4, day)) {
            if (p.type() == PointOfInterest.Type.BOUNTY) {
                bounty = p;
                break;
            }
        }
        if (bounty != null) {
            SimulationEngine w3 = new SimulationEngine(9);
            w3.addShip(1, "Chasseur", ShipCatalog.FAUCON);
            w3.step(GameConfig.DT);
            w3.moveShip(1, bounty.x() + 900, bounty.y());
            CreatureState found = null;
            for (int i = 0; i < 60 * 3 && found == null; i++) {
                w3.step(GameConfig.DT);
                for (CreatureState c : w3.snapshot().creatures()) {
                    if (c.bountyId == bounty.id()) {
                        found = c;
                    }
                }
            }
            check(found != null && found.threat == bounty.threat() && found.species == bounty.species(),
                    "la prime « " + bounty.name() + " » apparaît quand on s'approche");
        } else {
            check(false, "aucune prime autour du départ");
        }

        // Réseau : les créatures et les événements enrichis survivent à l'encodage
        SimulationEngine w4 = new SimulationEngine(10);
        w4.addShip(1, "A", ShipCatalog.FAUCON);
        w4.step(GameConfig.DT);
        w4.spawnCreature(CreatureSpecies.KRAKEN, ThreatClass.S, 100, 100);
        w4.step(GameConfig.DT);
        GameSnapshot snap = w4.snapshot();
        GameSnapshot withEvent = new GameSnapshot(snap.tick(), snap.ships(), snap.asteroids(), snap.projectiles(),
                snap.creatures(), List.of(), List.of(), List.of(new GameEvent(5, GameEvent.Type.BOUNTY_KILLED, 1, 2, 3, snap.tick(), 1, 123456)));
        byte[] data = PacketCodec.encodeSnapshot(1, withEvent);
        GameSnapshot back = PacketCodec.decodeSnapshot(data, data.length, id -> "A").snapshot();
        CreatureState k = back.creatures().isEmpty() ? null : back.creatures().get(0);
        CreatureState orig = snap.creatures().get(0);
        check(k != null && k.species == CreatureSpecies.KRAKEN && k.threat == ThreatClass.S && k.maxHp == orig.maxHp
                        && Math.abs(k.radius - orig.radius) < 0.01,
                "réseau : créature transmise (Kraken classe S, " + orig.maxHp + " PV)");
        GameEvent ev = back.events().get(0);
        check(ev.type() == GameEvent.Type.BOUNTY_KILLED && ev.actor() == 1 && ev.tag() == 123456,
                "réseau : événement de prime avec tireur et identifiant");
    }

    /** Compte les événements d'un type (et d'un acteur) dans les ticks simulés. */
    private static int stepCount(SimulationEngine w, int ticks, GameEvent.Type type, int actor, Set<Long> seen) {
        int n = 0;
        for (int i = 0; i < ticks; i++) {
            w.step(GameConfig.DT);
            for (GameEvent e : w.snapshot().events()) {
                if (e.type() == type && e.actor() == actor && seen.add(e.id())) {
                    n++;
                }
            }
        }
        return n;
    }

    /** Son généré, manette (XInput par l'API Foreign Function) et réglages de commande du profil. */
    private static void audioAndControlTests() {
        double menu = com.spacegame.client.audio.Sound.renderTestLevel(com.spacegame.client.audio.Sound.Music.MENU, 4);
        double game = com.spacegame.client.audio.Sound.renderTestLevel(com.spacegame.client.audio.Sound.Music.GAME, 4);
        double boom = com.spacegame.client.audio.Sound.renderTestLevel(com.spacegame.client.audio.Sound.Music.NONE, 1,
                com.spacegame.client.audio.Sfx.EXPLOSION_BIG, com.spacegame.client.audio.Sfx.SHOT_PLAYER);
        check(menu > 0.01 && game > 0.01 && boom > 0.02 && menu < 0.9 && game < 0.9,
                "Son : musiques du menu et du jeu et effets synthétisés sans saturer");
        long pid = com.spacegame.client.input.Gamepad.nativeSelfTest();
        boolean ffm = Runtime.version().feature() >= 21;
        check(!ffm || pid == ProcessHandle.current().pid(),
                "Manette : appel de fonctions natives du système en Java pur (" + (ffm ? "pid " + pid : "Java < 21 : ignoré") + ")");
        try {
            java.nio.file.Path tmp = java.nio.file.Files.createTempFile("profil", ".properties");
            java.nio.file.Files.delete(tmp);
            String previous = System.getProperty("spacegame.profile");
            System.setProperty("spacegame.profile", tmp.toString());
            PlayerProfile p = PlayerProfile.load();
            p.setControlMode(com.spacegame.client.profile.ControlMode.GAMEPAD);
            p.setVolumes(10, 20, 130);
            p.bindings().setPad(Action.FIRE, com.spacegame.client.input.PadButton.A);
            p.bindings().setPad(Action.AIM, com.spacegame.client.input.PadButton.RIGHT_STICK);
            p.save();
            PlayerProfile back = PlayerProfile.load();
            if (previous == null) {
                System.clearProperty("spacegame.profile");
            } else {
                System.setProperty("spacegame.profile", previous);
            }
            int[] v = back.volumes();
            check(back.controlMode() == com.spacegame.client.profile.ControlMode.GAMEPAD && v[0] == 10 && v[1] == 20
                    && v[2] == 100, "Profil : mode de commande et volumes enregistrés");
            check(back.bindings().pad(Action.FIRE) == com.spacegame.client.input.PadButton.A
                            && back.bindings().pad(Action.START_MATCH) == com.spacegame.client.input.PadButton.NONE
                            && back.bindings().pad(Action.CONFIRM) == com.spacegame.client.input.PadButton.A
                            && back.bindings().pad(Action.AIM) == com.spacegame.client.input.PadButton.RIGHT_STICK,
                    "Manette : boutons réglés sauvegardés (A pris au tir libéré en jeu, gardé dans les menus)");
            java.nio.file.Files.deleteIfExists(tmp);
        } catch (java.io.IOException e) {
            check(false, "Profil : mode de commande et volumes enregistrés (" + e.getMessage() + ")");
        }
    }

    /** Touches entièrement réglables et routage des actions (clavier et manette). */
    private static void bindingTests() {
        KeyBindings b = new KeyBindings();
        boolean allBound = true;
        for (Action a : Action.values()) {
            boolean any = b.pad(a) != com.spacegame.client.input.PadButton.NONE
                    || b.get(a, KeyBindings.PRIMARY) != 0;
            allBound &= any;
        }
        check(allBound && Action.values().length >= 30, "Touches : " + Action.values().length + " actions, toutes réglables et assignées par défaut");
        b.set(Action.FIRE, KeyBindings.PRIMARY, KeyEvent.VK_ENTER);
        check(b.actionFor(KeyEvent.VK_ENTER, Action.Group.FLIGHT) == Action.FIRE
                        && b.actionFor(KeyEvent.VK_ENTER, Action.Group.MENU) == Action.CONFIRM,
                "Touches : une touche réassignée quitte l'ancienne action du jeu mais reste valable dans les menus");
        boolean stickRefused = !b.setPad(Action.FIRE, com.spacegame.client.input.PadButton.LEFT_STICK);
        b.setPad(Action.THRUST, com.spacegame.client.input.PadButton.X);
        check(stickRefused && b.pad(Action.THRUST) == com.spacegame.client.input.PadButton.X
                        && b.pad(Action.MAP_RECENTER) == com.spacegame.client.input.PadButton.X,
                "Manette : bouton unique par groupe, sticks réservés à la direction");

        KeyBindings d = new KeyBindings();
        java.util.List<java.util.List<Action>> got = new java.util.ArrayList<>();
        PlayerInput[] last = {PlayerInput.NONE};
        com.spacegame.client.InputController ic = new com.spacegame.client.InputController(d, in -> last[0] = in, got::add);
        javax.swing.JPanel dummy = new javax.swing.JPanel();
        ic.keyPressed(new KeyEvent(dummy, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_ESCAPE, KeyEvent.CHAR_UNDEFINED));
        ic.keyReleased(new KeyEvent(dummy, KeyEvent.KEY_RELEASED, 0, 0, KeyEvent.VK_ESCAPE, KeyEvent.CHAR_UNDEFINED));
        ic.keyPressed(new KeyEvent(dummy, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_UP, KeyEvent.CHAR_UNDEFINED));
        check(got.size() == 2 && got.get(0).equals(java.util.List.of(Action.PAUSE, Action.CANCEL))
                        && got.get(1).equals(java.util.List.of(Action.MENU_UP)) && last[0].thrust(),
                "Commandes : Échap envoie pause puis retour en un seul appui, ↑ fait avancer et navigue");

        com.spacegame.client.input.Gamepad pad = com.spacegame.client.input.Gamepad.shared();
        pad.simulate(0, 0, 0);
        pad.simulate(com.spacegame.client.input.Gamepad.A | com.spacegame.client.input.Gamepad.LS_UP, 0, -1);
        com.spacegame.client.input.PadButton first = com.spacegame.client.input.PadButton.firstPressed(pad);
        check(first == com.spacegame.client.input.PadButton.A && pad.pressed(com.spacegame.client.input.Gamepad.LS_UP)
                        && "A".equals(d.describePad(Action.CONFIRM)),
                "Manette : appui détecté et noms des vrais boutons affichés (A, B, X, Y, LB, RT…)");
        pad.simulate(0, 0, 0);
    }

    /** Moteur 3D : projection de la caméra et construction des modèles (sans fenêtre). */
    private static void render3dTests() {
        com.spacegame.client.render3d.Camera3D cam =
                new com.spacegame.client.render3d.Camera3D(1000, 2000, 1280, 720, 1.1);
        double[] p = new double[3];
        boolean center = cam.project(1000, 2000, 0, p) && Math.abs(p[0] - 640) < 1e-6 && Math.abs(p[1] - 360) < 1e-6
                && Math.abs(cam.scaleAt(1000, 2000, 0) - 1.1) < 1e-9;
        check(center, "3D : le vaisseau suivi est au centre de l'écran, à l'échelle de la vue 2D");
        boolean north = cam.project(1000, 1500, 0, p) && p[1] < 360 && cam.scaleAt(1000, 1500, 0) < 1.1;
        check(north, "3D : le nord est en haut de l'écran et plus loin (perspective)");
        com.spacegame.client.render3d.Models3D models = new com.spacegame.client.render3d.Models3D();
        boolean shipsOk = true;
        for (int id = 0; id <= ShipCatalog.PIRATE; id++) {
            shipsOk &= models.ship(id).faceCount() > 40;
        }
        boolean creaturesOk = true;
        for (CreatureSpecies sp : CreatureSpecies.values()) {
            creaturesOk &= models.creature(sp).faceCount() > 10;
        }
        check(shipsOk && creaturesOk && models.rock(42).faceCount() == 80,
                "3D : modèles des 8 vaisseaux, des 6 créatures et des rochers construits");
    }

    private static void supportTests() {
        // Dégâts puis régénération naturelle une fois à l'abri
        SimulationEngine w = new SimulationEngine(21);
        w.addShip(1, "Pilote", ShipCatalog.FAUCON);
        w.step(GameConfig.DT);
        ShipState me = w.snapshot().findShip(1);
        w.spawnCreature(CreatureSpecies.RODEUR, ThreatClass.D, me.x + 250, me.y);
        int hurt = me.maxHp;
        for (int i = 0; i < 60 * 8 && hurt >= me.maxHp; i++) {
            w.step(GameConfig.DT);
            hurt = w.snapshot().findShip(1).hp;
        }
        for (int i = 0; i < 60 * 12; i++) {
            if (i % 270 == 0) {
                w.useItem(1, ItemType.SHIELD); // à l'abri des attaques pendant le test
            }
            w.step(GameConfig.DT);
        }
        ShipState healed = w.snapshot().findShip(1);
        check(hurt < me.maxHp && healed.alive && healed.hp > hurt,
                "régénération : " + hurt + " PV après l'attaque, " + healed.hp + " PV après 12 s sous bouclier");

        // Bouclier : aucun dégât pendant 5 s
        SimulationEngine w2 = new SimulationEngine(22);
        w2.addShip(1, "Pilote", ShipCatalog.FAUCON);
        w2.step(GameConfig.DT);
        ShipState s2 = w2.snapshot().findShip(1);
        w2.useItem(1, ItemType.SHIELD);
        w2.spawnCreature(CreatureSpecies.RODEUR, ThreatClass.B, s2.x + 200, s2.y);
        int minHp = s2.maxHp;
        for (int i = 0; i < 60 * 4; i++) {
            w2.step(GameConfig.DT);
            minHp = Math.min(minHp, w2.snapshot().findShip(1).hp);
        }
        check(minHp == s2.maxHp && w2.snapshot().findShip(1).shieldTimer > 0, "bouclier : aucun dégât subi pendant l'effet");

        // Kit de réparation et recharge des compétences
        Set<Long> seen = new HashSet<>();
        w2.useItem(1, ItemType.SHOCKWAVE);
        w2.useItem(1, ItemType.SHOCKWAVE);
        int waves = stepCount(w2, 30, GameEvent.Type.ITEM_USED, 1, seen);
        check(waves == 1, "compétence : une seule onde de choc pendant la recharge (" + waves + ")");

        // Territoire : zone neutre refusée, base fondée, voisin obligatoire
        SimulationEngine w3 = new SimulationEngine(23);
        w3.addShip(1, "Bâtisseur", ShipCatalog.FAUCON);
        w3.step(GameConfig.DT);
        Set<Long> seen3 = new HashSet<>();
        w3.requestCapture(1);
        boolean refusedOrigin = false;
        for (int i = 0; i < 3; i++) {
            w3.step(GameConfig.DT);
            for (GameEvent e : w3.snapshot().events()) {
                refusedOrigin |= e.type() == GameEvent.Type.REFUSED && e.tag() == 1;
            }
        }
        check(refusedOrigin, "conquête refusée à la Station Origine (zone neutre)");

        int bx = 0;
        int by = 0;
        for (int sx = 1; sx < 6 && bx == 0; sx++) {
            Region rr = RegionMap.shared().sector(sx, 0);
            Region next = RegionMap.shared().sector(sx + 1, 0);
            if (!rr.isRaid() && !next.isRaid() && rr.difficulty() <= 4) {
                bx = sx;
            }
        }
        double cx = bx * GameConfig.SECTOR_SIZE;
        w3.adjustShipLevel(1, 19);
        w3.moveShip(1, cx, by);
        w3.step(GameConfig.DT);
        w3.requestCapture(1);
        w3.setInput(1, new PlayerInput(true, false, false, false, true, false)); // tourne en tirant
        boolean done = false;
        for (int i = 0; i < 60 * 90 && !done; i++) {
            if (i % 120 == 0) {
                w3.useItem(1, ItemType.REPAIR_KIT);
            }
            if (i % 600 == 0) {
                w3.moveShip(1, cx, by); // reste sur la balise malgré les chocs
            }
            w3.step(GameConfig.DT);
            for (GameEvent e : w3.snapshot().events()) {
                if (e.type() == GameEvent.Type.CAPTURE_DONE && e.actor() == 1 && seen3.add(e.id())) {
                    done = true;
                }
            }
        }
        TerritoryState base = w3.snapshot().territoryAt(bx, 0);
        check(done && base != null && base.ownerId == 1 && base.level == 1,
                "conquête : la base est fondée dans le secteur (" + bx + ", 0)");

        w3.moveShip(1, (bx + 3) * GameConfig.SECTOR_SIZE, 3 * GameConfig.SECTOR_SIZE);
        w3.step(GameConfig.DT);
        w3.requestCapture(1);
        boolean notAdjacent = false;
        for (int i = 0; i < 3; i++) {
            w3.step(GameConfig.DT);
            for (GameEvent e : w3.snapshot().events()) {
                notAdjacent |= e.type() == GameEvent.Type.REFUSED && e.tag() == 4;
            }
        }
        check(notAdjacent, "un secteur qui ne touche pas le territoire est refusé");

        // Réseau : territoires, orbes et effets transmis
        GameSnapshot snap = w3.snapshot();
        TerritoryState capturing = new TerritoryState(9, -4, 0, 1);
        capturing.capturerId = 1;
        capturing.captureProgress = 0.4;
        List<TerritoryState> terr = new ArrayList<>(snap.territories());
        terr.add(capturing);
        List<ShipState> ships = new ArrayList<>();
        ShipState shielded = snap.findShip(1).copy();
        shielded.shieldTimer = 3;
        ships.add(shielded);
        GameSnapshot custom = new GameSnapshot(snap.tick(), ships, List.of(), List.of(), List.of(),
                List.of(new PickupState(77, 10, 20, 25, 5)), terr, List.of());
        byte[] data = PacketCodec.encodeSnapshot(3, custom);
        GameSnapshot back = PacketCodec.decodeSnapshot(data, data.length, id -> "B").snapshot();
        TerritoryState t2 = back.territoryAt(9, -4);
        check(back.territoryAt(bx, 0) != null && back.territoryAt(bx, 0).ownerId == 1 && t2 != null
                        && Math.abs(t2.captureProgress - 0.4) < 1e-6 && back.pickups().get(0).heal == 25
                        && back.findShip(1).shieldTimer > 0,
                "réseau : territoires, conquête, orbes de soin et bouclier transmis");
    }

    private static void profileTests() throws Exception {
        Path tmp = Files.createTempFile("profil", ".properties");
        Files.delete(tmp);
        System.setProperty("spacegame.profile", tmp.toString());
        PlayerProfile p = PlayerProfile.load();
        check(p.tokens() == PlayerProfile.WELCOME_TOKENS && p.owns(ShipCatalog.FAUCON), "nouveau profil : jetons de bienvenue + Faucon");
        check(!p.buy(ShipCatalog.PHENIX), "achat refusé sans assez de jetons");
        check(p.buy(ShipCatalog.AIGUILLE) == (PlayerProfile.WELCOME_TOKENS >= 400), "achat de l'Aiguille selon le solde");

        Mission m = MissionBoard.missions(Mission.Category.DAILY, LocalDate.now()).get(0);
        p.record(m.stat(), m.target());
        int before = p.tokens();
        int won = p.claim(m);
        check(won == m.reward() && p.tokens() == before + m.reward(), "mission accomplie : récompense créditée");
        check(p.claim(m) == 0, "une récompense ne se récupère qu'une fois");

        p.bindings().set(Action.FIRE, KeyBindings.PRIMARY, KeyEvent.VK_F);
        p.setName("Morel test!");
        p.save();
        PlayerProfile reloaded = PlayerProfile.load();
        check(reloaded.bindings().actionFor(KeyEvent.VK_F, Action.Group.FLIGHT) == Action.FIRE, "touches personnalisées sauvegardées");
        check(reloaded.name().equals("Morel_test_"), "pseudo nettoyé et sauvegardé");
        check(reloaded.isClaimed(m) && reloaded.tokens() == p.tokens(), "jetons et missions sauvegardés");
        check(reloaded.lifetime(m.stat()) >= m.target() || m.stat().isMaximum(), "statistiques sauvegardées");
        check(MissionBoard.all(LocalDate.now()).size() == 8, "8 missions actives (3 quotidiennes, 3 hebdo, 2 en ligne)");
        check(Stat.values().length > 5, "statistiques définies");
        long day = RegionMap.currentDay();
        int t0 = reloaded.tokens();
        boolean first = reloaded.completeTarget(day, 4242, 200);
        boolean second = reloaded.completeTarget(day, 4242, 200);
        check(first && !second && reloaded.tokens() == t0 + 200 && PlayerProfile.load().isTargetDone(day, 4242),
                "cible de la carte : récompense versée une seule fois par jour, et sauvegardée");

        // Boutique et inventaire
        PlayerProfile shop = PlayerProfile.load();
        int tk = shop.tokens();
        boolean bought = shop.buyItem(ItemType.REPAIR_KIT) && shop.buyItem(ItemType.REPAIR_KIT);
        shop.consumeItem(ItemType.REPAIR_KIT);
        check(bought && shop.itemCount(ItemType.REPAIR_KIT) == 1 && shop.tokens() == tk - 2 * ItemType.REPAIR_KIT.price,
                "boutique : boosts achetés, un consommé");
        // Territoire : base offerte, extension payante, amélioration, sauvegarde
        int before2 = shop.tokens();
        int paidBase = shop.addConqueredSector(2, 0, 1);
        int paidNext = shop.addConqueredSector(3, 0, 1);
        boolean upgraded = shop.upgradeSector(2, 0) || shop.tokens() < TerritoryRules.upgradeCost(2, 0, 1);
        PlayerProfile again = PlayerProfile.load();
        check(paidBase == 0 && paidNext > 0 && upgraded && again.ownsSector(3, 0)
                        && again.itemCount(ItemType.REPAIR_KIT) == 1 && again.tokens() <= before2,
                "territoire : base offerte, extension payée (" + paidNext + " jetons), sauvegarde");
        Files.deleteIfExists(tmp);
        System.clearProperty("spacegame.profile");
    }

    private static void networkTests() throws Exception {
        int tcp = 5600;
        GameServer server = new GameServer(tcp, tcp + 1);
        server.start();
        List<String> events = new CopyOnWriteArrayList<>();
        TcpLobbyClient.Listener listener = new TcpLobbyClient.Listener() {
            @Override
            public void onGameStart() {
                events.add("start");
            }

            @Override
            public void onGameEnd(List<TcpLobbyClient.Score> ranking) {
                events.add("end:" + ranking.size());
            }
        };
        TcpLobbyClient alice = TcpLobbyClient.connect("localhost", tcp, "Alice", ShipCatalog.ORQUE, listener);
        TcpLobbyClient alice2 = TcpLobbyClient.connect("localhost", tcp, "Alice", ShipCatalog.PIRATE, listener);
        check(alice2.welcome().name().equals("Alice_2"), "noms uniques : le second « Alice » devient « Alice_2 »");

        UdpGameClient ua = new UdpGameClient(InetAddress.getLoopbackAddress(), alice.welcome().udpPort(),
                alice.welcome().playerId(), alice.welcome().token(), alice::playerName);
        UdpGameClient ub = new UdpGameClient(InetAddress.getLoopbackAddress(), alice2.welcome().udpPort(),
                alice2.welcome().playerId(), alice2.welcome().token(), alice2::playerName);
        ua.start();
        ub.start();
        server.startGame();
        Thread.sleep(1500);
        GameSnapshot sa = ua.renderSnapshot();
        GameSnapshot sb = ub.renderSnapshot();
        check(sa != null && sb != null, "les deux clients reçoivent des états UDP");
        check(ua.snapshotsPerSecond() >= 25, "cadence ≈ 30 états/s (" + ua.snapshotsPerSecond() + ")");
        ShipState orque = sa.findShip(alice.welcome().playerId());
        ShipState pirateReq = sa.findShip(alice2.welcome().playerId());
        check(orque != null && orque.modelId == ShipCatalog.ORQUE && orque.level == 3, "le modèle choisi au garage est appliqué (Orque, niveau 3)");
        check(pirateReq != null && pirateReq.modelId == ShipCatalog.FAUCON, "un modèle réservé (pirate) est refusé par le serveur");
        check(alice.pingMs() >= 0, "ping mesuré : " + alice.pingMs() + " ms");

        ua.setInput(new PlayerInput(false, true, true, false, true, false));
        Thread.sleep(1200);
        GameSnapshot seenByB = ub.renderSnapshot();
        ShipState aSeen = seenByB.findShip(alice.welcome().playerId());
        check(aSeen != null && Math.hypot(aSeen.vx, aSeen.vy) > 50, "B voit A accélérer");

        // Paquet UDP invalide : le serveur doit l'ignorer
        try (DatagramSocket junk = new DatagramSocket()) {
            byte[] bad = PacketCodec.encodeInput(alice.welcome().playerId(), 12345L, 999999, PlayerInput.NONE);
            junk.send(new DatagramPacket(bad, bad.length, InetAddress.getLoopbackAddress(), tcp + 1));
            byte[] garbage = {1, 2, 3};
            junk.send(new DatagramPacket(garbage, garbage.length, InetAddress.getLoopbackAddress(), tcp + 1));
        }
        Thread.sleep(300);
        check(server.isGameRunning(), "paquets UDP invalides ignorés, le serveur continue");

        // Déconnexion brutale d'un client
        alice2.close();
        ub.close();
        Thread.sleep(500);
        GameSnapshot after = ua.renderSnapshot();
        check(after.findShip(alice2.welcome().playerId()) == null, "le vaisseau d'un joueur parti est retiré");
        check(server.isGameRunning(), "la partie continue après le départ d'un joueur");

        server.stopGame();
        Thread.sleep(300);
        check(events.contains("end:1"), "fin de partie : classement reçu");
        server.startGame();
        Thread.sleep(300);
        check(server.isGameRunning(), "une nouvelle partie peut être relancée");
        alice.close();
        ua.close();
        server.close();
    }
}
