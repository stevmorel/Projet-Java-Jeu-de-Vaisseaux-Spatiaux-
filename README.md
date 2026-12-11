# Odyssée Stellaire — Jeu de vaisseaux spatiaux (Projet Java n°7)

📄 **[Rapport du projet](docs/RAPPORT.md)** · 🖼️ **[Captures des tests (version finale)](docs/CAPTURES.md)**

![Menu principal](docs/captures/01-menu-principal-navigation-manette.png)

| | |
|---|---|
| ![Créatures en 3D](docs/captures/10-creatures-3d.png) | ![Garage](docs/captures/02-garage.png) |
| ![Carte du monde](docs/captures/17-carte-du-monde.png) | ![Touches réglables](docs/captures/06-options-touches-reglables.png) |
| ![Multijoueur](docs/captures/31-multijoueur-en-jeu.png) | ![Conquête](docs/captures/22-conquete-secteur.png) |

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
* **Tout se fait à la manette** : dans les menus, la croix ou le stick gauche déplacent une sélection dorée de bouton
  en bouton, A valide, B revient en arrière, le stick droit fait défiler, gauche/droite règlent les curseurs, et un
  **clavier virtuel** s'ouvre pour écrire un pseudo ou une adresse (`client/input/MenuNavigator`,
  `VirtualKeyboard`). En jeu, la pause, la carte (stick gauche : déplacer, A : point de passage, Y : l'effacer,
  RB/LB : zoom), l'écran de fin et le lancement de partie se pilotent aussi à la manette. Les aides à l'écran
  affichent les vrais boutons de la manette (A, B, X, Y, LB, RT, croix…) en mode Manette.
* La manette est lue dans `xinput1_4.dll` de Windows avec l'API **Foreign Function & Memory** de Java SE
  (`java.lang.foreign`, Java 22+), appelée par réflexion (`client/input/Gamepad`) : aucune bibliothèque externe, et
  le projet compile toujours en Java 17 (sans manette). Java peut afficher un avertissement « restricted method » ;
  il disparaît avec l'option de la JVM `--enable-native-access=ALL-UNNAMED`.

## Commandes : aucune touche fixe

Les 32 actions (pilotage, objets, carte, pause, menus…) se règlent dans **Options** : deux touches du clavier et un
bouton de manette par action. Clic (ou A) sur une case puis appui sur la touche ou le bouton voulu ; clic droit pour
vider une case ; « Touches par défaut » pour tout remettre. Une touche reprise à une autre action du même groupe lui
est retirée (le jeu et les menus sont deux groupes séparés : Entrée peut valider dans un menu et tirer en jeu).

| Action (défaut) | Clavier | Manette |
|---|---|---|
| Diriger | — | stick gauche (ou droit) |
| Tourner | ← → ou Q / D | — |
| Propulsion / frein | ↑ ou Z / ↓ ou S | RT / LT |
| Tir | Espace ou Ctrl | RB |
| Téléportation | T ou Maj | B |
| Objets 1 à 6 | 1 à 6 | croix ↑ → ↓ ←, LB, Y |
| Conquérir le secteur | B | R3 |
| Carte du monde | Tab | View |
| Radar | M | — |
| Vue 3D / 2D | V | L3 |
| Pause | Échap ou P | Menu |
| Lancer / finir la partie (hôte) | Entrée / F10 | A / — |
| Menus : choisir, valider, retour | flèches, Entrée, Échap | croix ou stick, A, B |
| Carte : recentrer, effacer, zoom | C, Suppr, PgHaut/PgBas | X, Y, RB/LB |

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
      client/input/    Gamepad (manette XInput via java.lang.foreign), PadButton, MenuNavigator (menus à la
                       manette et au clavier), VirtualKeyboard (saisie de texte à la manette)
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

69 vérifications : touches réglables (clavier et manette), son (musiques, effets), manette (appel natif), mode de commande, rendu 3D (caméra, modèles), monde continu, régions, téléportation sûre, combat entre joueurs, créatures (classes, combat,
primes, zones de raid, encodage réseau), soins, objets, conquête de territoire, profil / missions / jetons / cibles du jour,
réseau (noms uniques, modèle de vaisseau, ping, cadence, paquets invalides, départ d'un joueur, fin et relance).
