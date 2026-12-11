# Odyssée Stellaire — Jeu de vaisseaux spatiaux (Projet Java n°7, Jalons 1 à 4 + créatures)

100 % Java SE (Swing / Java 2D), aucune dépendance externe. Java 17 ou plus récent (testé avec Java 21).

## Lancer le jeu

**Dans Eclipse** : clic droit sur `src/main/java/com/spacegame/MainApp.java` → *Run As → Java Application*.

**En ligne de commande** (Linux / macOS) :

    mkdir -p out
    javac -encoding UTF-8 -d out $(find src/main/java -name "*.java")
    java -cp out com.spacegame.MainApp

Windows :

    mkdir out
    dir /s /b src\main\java\*.java > sources.txt
    javac -encoding UTF-8 -d out @sources.txt
    java -cp out com.spacegame.MainApp

## Points d'entrée

| Classe | Rôle |
|---|---|
| `MainApp` | **Le jeu complet** : écran d'accueil, solo, multijoueur, garage, missions, profil, options, aide |
| `MainSolo [vaisseau]` | Jalon 1 : partie solo directe, sans menu (0 = Faucon … 6 = Phénix) |
| `MainServer [portTcp] [portUdp] [--autostart]` | Jalon 2 : serveur dédié sans fenêtre (commandes `start`, `stop`, `players`, `quit`) |
| `MainClient [hôte] [nom] [vaisseau] [portTcp]` | Client réseau direct, sans menu |
| `MainDemo [n]` | Démo de soutenance : un serveur + n fenêtres (2 à 8) en une commande, partie lancée automatiquement |

## Écran d'accueil

* **Jouer en solo** — exploration et combat contre les rochers et les pirates.
* **Multijoueur** — *Héberger* (le serveur tourne dans le jeu, les adresses IP à donner aux amis sont affichées) ou
  *Rejoindre* (adresse + port). Salle d'attente, l'hôte lance avec **Entrée** et termine avec **F10**
  (classement affiché chez tout le monde).
* **Garage** — 7 vaisseaux, du Faucon (offert) au Phénix (6 000 jetons). Plus un vaisseau est cher, meilleures sont
  ses caractéristiques (PV, vitesse, accélération, maniabilité, cadence, nombre de canons, recharge de la
  téléportation). Le niveau du vaisseau fixe ses PV et sa réduction de dégâts (cahier des charges).
* **Missions** — 3 quotidiennes, 3 hebdomadaires et 2 en ligne, tirées selon la date ; une mission accomplie se
  récupère et rapporte des **jetons**. 300 jetons sont offerts à la création du profil.
* **Profil** — rang du pilote, statistiques cumulées, hangar.
* **Options** — pseudo, **touches personnalisables** (2 touches par action), plein écran, radar, FPS.
* **Comment jouer** — rappel des règles et des touches.

Le profil est enregistré dans `~/.spacegame/profil.properties` (dossier utilisateur).

## Le monde continu

Plus de « rebouclage » d'un bord à l'autre de l'écran : la caméra suit le vaisseau dans un espace sans limites,
découpé en **régions** de 3 000 px. Chaque région a un type (zone calme, champ d'astéroïdes, ceinture dense,
tempête de météores, territoire pirate) et une **difficulté de 1 à 10** qui règle la densité, la vitesse, la taille
et les dégâts des rochers ainsi que le nombre de pirates. Plus on s'éloigne du départ, plus c'est dur, avec des
zones plus calmes en chemin. Tous les 4 secteurs environ, on change de **galaxie** (Voie Lactée, Andromède,
Nébuleuse d'Orion…, chacune avec son décor). La carte est générée de façon déterministe : le serveur et tous les
clients voient la même.

## Créatures, classes de menace et zones de raid

* **Créatures extraterrestres** : chaque galaxie abrite 3 espèces parmi 6 (lucioles en essaim, rôdeur qui charge,
  méduse et kraken qui lâchent des anneaux d'énergie, scarabée cracheur d'acide, wyrm qui souffle du feu), toutes
  dessinées en Java 2D et animées. L'IA tourne sur le serveur (`CreatureSystem`), comme le reste de la simulation.
* **Classes de menace** : E (nuisance), D, C, B, A, S (catastrophe) et Ω « Cataclysme », réservée aux primes des
  régions extrêmes. La classe multiplie PV, dégâts, taille et points ; elle dépend de la difficulté de la région.
* **Carte (Tab)** : régions et difficulté, galaxies, zones de raid, **cibles du jour** (primes = créature nommée à
  abattre, reliques = objet à ramasser) avec leur récompense en jetons. Clic = point de passage suivi par le radar
  et une flèche jaune. Les cibles sont les mêmes pour tous et changent chaque jour (UTC) ; une récompense par jour.
* **Radar rond (M)** : nord en haut, régions colorées, pirates, créatures (couleur de leur classe), cibles proches,
  point de passage, arcs de PV et de téléportation.
* **Zones de raid** : peu ou pas de météorites, différemment selon la zone (arène : aucune ; ruines : quelques gros
  rochers lents pour se couvrir ; ceinture : petits rochers), escouades pirates, et victoires à **double score**.

## Soins, inventaire et territoire

* **PV** : régénération après 6 s sans dégâts, orbes de soin lâchés par les pirates et créatures, réparation
  permanente dans son territoire.
* **Boutique** (menu) : boosts consommables (kit de réparation, bouclier, surcharge, postcombustion) et compétences
  achetées une fois avec recharge (onde de choc, nanorobots). Inventaire en jeu : touches 1 à 6. Le serveur
  applique l'effet et vérifie la recharge ; l'inventaire est tenu par le profil du joueur.
* **Territoire** : touche B pour conquérir le secteur courant (balise à tenir pendant que des vagues de créatures
  défendent). Première base offerte, puis expansion de proche en proche (secteur voisin, payant). Écran
  Territoire : amélioration des secteurs (niveaux 1 à 5 : réparation, moins de rochers, drones de défense dès le
  niveau 3) et revenus en jetons, même hors ligne (stockage 24 h). En ligne, chaque joueur déclare ses territoires
  à la connexion et peut conquérir ceux des autres.

## Rendu 3D

Le monde est affiché en **3D** par un petit moteur écrit en Java pur (package `client/render3d`, sans bibliothèque) :
caméra perspective inclinée qui suit le vaisseau, modèles 3D construits par programme (vaisseaux extrudés à partir
des plans du garage, rochers à facettes propres à chaque graine, corps des créatures en volume), éclairage plat,
élimination des faces arrière et tri des faces par profondeur (algorithme du peintre), ombres portées sur un sol
quadrillé, colonnes de lumière pour les balises et points de passage. Les aperçus du menu et du garage montrent
aussi le vaisseau en 3D.

La **physique ne change pas** : la partie se joue sur le plan z = 0, en (x, y, angle), comme le demande le sujet
(rotation, poussée vectorielle, collisions circulaires) ; le serveur et le réseau sont identiques. Seule la façon de
montrer le monde change. La touche **V** (ou Options) rebascule sur la vue de dessus 2D d'origine.

## Son, effets visuels et modes de commande

* **Son** (package `client/audio`, `javax.sound.sampled`) : tous les sons sont **synthétisés par programme**, sans
  fichier audio : tirs laser, impacts, explosions, téléportation, soins, objets, conquête, alarme de PV bas, clics
  des menus, souffle du réacteur. La **musique** est générée en temps réel : ambiance calme dans les menus, thème de
  combat en jeu dont la batterie et la basse montent quand des ennemis approchent. Volumes général / musique / effets
  dans Options. Sans carte son, le jeu reste simplement silencieux.
* **Effets visuels** : tremblement de l'écran (explosions proches, dégâts), flashs lumineux des explosions et des
  tirs, bords de l'écran rouges quand on est touché et pulsation quand les PV sont bas.
* **Trois modes de commande** (Options) : **Clavier** ; **Clavier + souris** (le vaisseau vise le pointeur, clic
  gauche : tir, clic droit : avancer, molette : téléportation, clic molette : conquête) ; **Manette** Xbox ou
  compatible (stick gauche : diriger, RT/A : avancer, LT : freiner, RB/X : tir, B : téléportation, croix + LB + Y :
  objets, R3 : conquête, L3 : vue 3D, View : carte, Menu : pause, avec vibrations). Le clavier reste toujours actif,
  et toucher la manette bascule automatiquement en mode Manette.
* La manette est lue dans `xinput1_4.dll` de Windows avec l'API **Foreign Function & Memory** de Java SE
  (`java.lang.foreign`, Java 22+), appelée par réflexion (`client/input/Gamepad`) : aucune bibliothèque externe, et
  le projet compile toujours en Java 17 (sans manette). Java peut afficher un avertissement « restricted method » ;
  il disparaît avec l'option de la JVM `--enable-native-access=ALL-UNNAMED`.

## Commandes par défaut (modifiables dans Options)

| Action | Touches |
|---|---|
| Tourner | ← → ou Q / D |
| Propulsion | ↑ ou Z |
| Frein | ↓ ou S |
| Tir | Espace ou Ctrl |
| Téléportation | T ou Maj |
| Pause / menu | Échap |
| Carte du monde | Tab (molette : zoom, clic : point de passage, C : recentrer) |
| Radar | M |
| Vue 3D / vue de dessus 2D | V |
| Objets de l'inventaire | 1 à 6 |
| Conquérir le secteur | B |
| Niveau +1 / −1 (debug, solo) | PgHaut / PgBas |

## Architecture

    src/main/java/com/spacegame/
      MainApp, MainSolo, MainServer, MainClient, MainDemo   points d'entrée
      model/       Vec2, ShipState, AsteroidState, ProjectileState, PlayerInput, GameSnapshot, GameEvent,
                   ShipModel + ShipCatalog (vaisseaux du garage), Region, CreatureState, CreatureSpecies,
                   ThreatClass, PointOfInterest, ItemType, PickupState, TerritoryState
      simulation/  FixedTimestepLoop (60 Hz fixe), SimulationEngine (monde continu, rochers, pirates),
                   CollisionSystem (collisions circulaires, combat), BotPilot (pilote des pirates),
                   CreatureSystem (créatures, primes, reliques), TerritorySystem (conquêtes), RegionMap (régions, galaxies, cibles du jour),
                   GameConfig, DamageRules
      network/     TcpLobbyServer, TcpLobbyClient, UdpGameServer, UdpGameClient, GameServer (serveur headless),
                   PacketCodec (binaire compact), NetworkConfig, PlayerInfo
      client/      GameWindow, GamePanel (rendu + HUD), InputController, GameApp (navigation),
                   GameSession / SoloSession / NetworkSession
      client/render/   ShipRenderer (vaisseaux dessinés en Java 2D), CreatureRenderer, SpaceBackground (parallaxe)
      client/render3d/ Camera3D, Mesh, Shapes3D, Models3D, MeshPainter, Scene3D (moteur 3D en Java pur)
      client/audio/    Sound (mixage temps réel), SfxSynth (effets synthétisés), MusicSynth (musique générée), Sfx
      client/input/    Gamepad (manette XInput via java.lang.foreign)
      client/hud/      Radar (radar rond), WorldMap (carte Tab), Waypoint, Hotbar (inventaire)
      client/ui/       écrans du menu (MenuScreen, GarageScreen, MissionsScreen, OptionsScreen, ProfileScreen,
                       HelpScreen, MultiplayerScreen) et style commun (UiKit, Screen, ShipPreview)
      client/profile/  PlayerProfile, KeyBindings, Action, Mission, MissionBoard, Stat, StatsTracker
    src/test/java/com/spacegame/SelfTest.java   vérifications automatiques (programme, sans JUnit)

## Réseau

* **Serveur autoritaire** : il exécute la simulation (sans fenêtre), les clients n'envoient que leurs touches.
* **TCP** (lobby, messages critiques), une ligne texte par message : `JOIN nom modèle`, `PING t`, `LEAVE` /
  `WELCOME id jeton portUdp tickRate nomFinal`, `PONG t`, `PLAYER`, `JOINED`, `LEFT`, `GAME_START`,
  `GAME_END id:nom:score:victoires;…`, `ERROR`, `SERVER_CLOSING`. Noms rendus uniques (`Alice`, `Alice_2`).
  Ping mesuré chaque seconde. Un client muet pendant 8 s est déconnecté.
* **UDP** (haute fréquence) : touches client → serveur toutes les 33 ms (authentifiées par id + jeton) ; états du
  monde serveur → clients à 30 Hz, **filtrés par zone d'intérêt** autour de chaque joueur (rayon 1 700 px).
  Numéro de séquence sur chaque paquet : les paquets en retard ou dupliqués sont ignorés. Le client extrapole les
  positions entre deux états pour un affichage fluide à 60 FPS.
* Ports par défaut : TCP 5000, UDP 5001 (à autoriser dans le pare-feu pour jouer sur plusieurs postes).

## Vérifications automatiques

    javac -encoding UTF-8 -d out $(find src -name "*.java")
    java -cp out com.spacegame.SelfTest

63 vérifications : son (musiques, effets), manette (appel natif), mode de commande, rendu 3D (caméra, modèles), monde continu, régions, téléportation sûre, combat entre joueurs, créatures (classes, combat,
primes, zones de raid, encodage réseau), soins, objets, conquête de territoire, profil / missions / jetons / cibles du jour,
réseau (noms uniques, modèle de vaisseau, ping, cadence, paquets invalides, départ d'un joueur, fin et relance).
