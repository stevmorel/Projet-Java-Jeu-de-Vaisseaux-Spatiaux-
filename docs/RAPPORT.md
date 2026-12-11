# Rapport de projet — Odyssée Stellaire

*Projet Java n°7 : jeu de vaisseaux spatiaux multijoueur en réseau*

11 décembre 2026

## Résumé

Odyssée Stellaire est un jeu d'arcade spatial multijoueur écrit à 100 % en Java SE, sans moteur ni bibliothèque externe. Le joueur pilote un vaisseau dans un espace continu, détruit des rochers, combat des pirates et des créatures, et conquiert des secteurs, seul ou en réseau à plusieurs.

Le projet respecte le cahier des charges du projet Java n°7 : une simulation à pas fixe de 60 ticks/s, un serveur autoritaire, TCP pour le lobby et UDP pour les commandes et les états du monde. Il a été mené en huit jalons. La version finale compte 89 classes et environ 17 500 lignes de code, et elle est validée par 69 vérifications automatiques.

Au-delà du minimum demandé, le jeu propose un menu moderne, un garage de 7 vaisseaux, des missions, une boutique, un système de territoire, un rendu 3D écrit en Java pur, du son et de la musique synthétisés, et trois modes de commande (clavier, clavier + souris, manette). Toutes les touches sont réglables.

**Sommaire**

1. Introduction et cahier des charges
2. Démarche et jalons
3. Architecture logicielle
4. Simulation et physique
5. Réseau et synchronisation
6. Rendu 2D et moteur 3D
7. Gameplay
8. Interface, son et commandes
9. Tests et validation
10. Résultats, limites et perspectives
11. Conclusion
12. Annexes

## 1. Introduction et cahier des charges

### 1.1 Contexte

Le projet n°7 demande de réaliser un jeu d'arcade spatial en 2D, jouable en solo puis à plusieurs en réseau. L'objectif pédagogique est double : maîtriser une boucle de jeu temps réel et concevoir une architecture client-serveur fiable, uniquement avec la bibliothèque standard de Java.

### 1.2 Exigences du sujet

| Domaine | Exigence |
| --- | --- |
| Technologie | 100 % Java : Java 2D (Swing) ou JavaFX, aucun moteur externe |
| Repère | Coordonnées (x, y) et angle en radians |
| Mouvement | Rotation gauche/droite, propulsion vectorielle avec traînée et inertie |
| Tir | Projectiles lancés dans l'axe du vaisseau, avec un temps de recharge |
| Téléportation | Saut instantané, avec recharge et vérification qu'on n'arrive pas sur un rocher |
| Rochers | Défilement, éclatement à l'impact, collisions circulaires |
| Architecture | Packages séparés : model, simulation, network, client |
| Simulation | Pas de temps fixe (60 ticks/s), utilisable sans fenêtre |
| Réseau | Serveur autoritaire ; TCP pour la connexion et les messages critiques ; UDP pour les commandes et les états, avec numéros de séquence |
| Robustesse | Départ d'un joueur sans casser la boucle ; fermeture propre des sockets et des threads |

Le sujet impose aussi un ordre : solo en local, puis simulation sans fenêtre, puis multijoueur à au moins deux clients, puis finitions et démonstration multi-fenêtres. Le code doit être complet et compilable, sans parties laissées à faire.

### 1.3 Objectifs fixés en plus

Une fois le socle validé, le projet a visé l'expérience d'un jeu moderne : des menus soignés, une progression (jetons, vaisseaux, missions), un monde plus vivant (créatures, territoires), puis la 3D, le son et la prise en charge complète de la manette. Chaque ajout devait rester en Java pur et ne pas toucher au principe du serveur autoritaire.

## 2. Démarche et jalons

Le travail a avancé par jalons courts. Chacun se termine par une version qui compile, passe les vérifications automatiques et se lance dans Eclipse. Les quatre premiers suivent l'ordre imposé par le sujet ; les suivants enrichissent le jeu sans toucher à ce socle.

| Jalon | Contenu principal | Vérifications |
| --- | --- | --- |
| 1. Solo 2D | Vaisseau (rotation, propulsion, tir, téléportation sûre), rochers qui défilent et éclatent, classe MainSolo | — |
| 2. Simulation sans fenêtre et réseau | Même moteur exécuté par le serveur, lobby TCP, commandes et états en UDP | — |
| 3. Multijoueur complet | Plusieurs clients synchronisés, tirs et éclatements partagés, départs gérés | — |
| 4. Finitions et menu | Menu « Odyssée Stellaire », garage de 7 vaisseaux, missions, profil, monde continu avec régions de difficulté 1 à 10, pirates pilotés par une IA | — |
| 4b. Monde vivant | 6 espèces de créatures, classes de menace E à S et Ω, radar rond, carte du monde, zones de raid | 48 |
| 5. Progression | Régénération et orbes de soin, boutique (6 objets), territoire à conquérir et à améliorer | 57 |
| 6. 3D | Moteur 3D en Java pur, caméra inclinée, modèles des vaisseaux, rochers et créatures | 60 |
| 7. Son et commandes | Effets et musique synthétisés, effets visuels, modes clavier, clavier + souris et manette | 63 |
| 8. Manette partout | Navigation des menus à la manette, clavier virtuel, toutes les touches réglables | 69 |

Le code est déposé dans un dépôt GitHub privé, avec un commit par jalon à partir du jalon 5. Avant chaque installation, une sauvegarde de l'état précédent est faite sur le poste de développement.

## 3. Architecture logicielle

Le code est découpé en quatre couches qui ne dépendent que des couches plus basses : model, puis simulation, puis network, puis client. Le moteur de jeu ignore donc tout de l'affichage et du réseau, ce qui permet au même code de tourner en solo dans la fenêtre et sur un serveur sans écran.

![Architecture client-serveur · 4 packages](architecture.png)

En solo, la même simulation tourne dans le programme du joueur ; en multijoueur, elle ne tourne que sur le serveur, et le client se contente d'envoyer ses commandes et d'afficher les états reçus.

| Package | Fichiers | Lignes | Rôle | Classes principales |
| --- | --- | --- | --- | --- |
| model | 17 | 919 | Données du jeu, simples et sérialisables | Vec2, ShipState, AsteroidState, ProjectileState, PlayerInput, GameSnapshot, CreatureState, TerritoryState |
| simulation | 9 | 2 323 | Règles du jeu à pas fixe | FixedTimestepLoop, SimulationEngine, CollisionSystem, CreatureSystem, TerritorySystem, BotPilot, RegionMap, GameConfig |
| network | 8 | 1 638 | Serveur et clients TCP + UDP | GameServer, TcpLobbyServer, TcpLobbyClient, UdpGameServer, UdpGameClient, PacketCodec |
| client | 50 | 12 274 | Fenêtre, menus, rendu, son, commandes, profil | GameApp, GamePanel, InputController, SoloSession, NetworkSession, sous-packages ui, hud, render, render3d, audio, input, profile |

### 3.1 Une interface commune pour le solo et le réseau

Le panneau de jeu ne parle qu'à une interface GameSession. SoloSession exécute le moteur dans le même programme ; NetworkSession envoie les commandes au serveur et reçoit les états. Le rendu, le HUD et le son sont ainsi identiques dans les deux modes.

### 3.2 Les threads

- **Simulation** : un thread dédié fait avancer le monde à 60 ticks/s.
- **Affichage** : le thread Swing dessine l'image la plus récente, jusqu'à 60 fois par seconde.
- **Réseau** : un thread par connexion TCP et un thread de réception UDP, côté serveur comme côté client.
- **Son** : un thread de mixage remplit la carte son par blocs de 512 échantillons.

Les threads n'échangent que des objets immuables (les GameSnapshot) ou passent par des méthodes synchronisées, ce qui évite les erreurs de concurrence.

## 4. Simulation et physique

### 4.1 Boucle à pas de temps fixe

FixedTimestepLoop fait avancer le monde par pas constants de dt = 1/60 s, quelle que soit la vitesse de la machine. Le temps réellement écoulé s'ajoute à un accumulateur, puis on exécute autant de pas que nécessaire :

```latex
\text{tant que } a \ge dt : \quad \text{step}(dt), \quad a \leftarrow a - dt
```

L'accumulateur est plafonné à 0,25 s pour qu'un gel de la machine ne déclenche pas une avalanche de pas. Le résultat est déterministe : deux machines qui reçoivent les mêmes commandes calculent le même monde.

### 4.2 Mouvement du vaisseau

Le vaisseau est décrit par sa position (x, y), sa vitesse (vx, vy) et son angle en radians. À chaque pas :

- la rotation modifie l'angle à vitesse constante ;
- la propulsion ajoute une accélération dans l'axe du vaisseau ;
- une traînée ralentit le vaisseau (coefficient 0,55 par seconde, 2,8 en plus quand on freine), ce qui donne une inertie naturelle.

```latex
v_x \leftarrow v_x + \cos\theta \cdot T \cdot dt, \quad v_y \leftarrow v_y + \sin\theta \cdot T \cdot dt, \quad \vec v \leftarrow \vec v \, e^{-k \, dt}
```

L'amortissement exponentiel e^(-k·dt) donne le même ralentissement quel que soit dt, puis la vitesse est plafonnée au maximum du vaisseau.

Chaque vaisseau du garage a ses propres valeurs de poussée, de vitesse de rotation, de cadence de tir et de points de vie.

### 4.3 Tir et téléportation

Un tir crée un projectile à la pointe du vaisseau, dans son axe, avec la vitesse du vaisseau en plus. Il vit 1,1 s et un temps de recharge limite la cadence.

La téléportation déplace le vaisseau vers un point tiré au hasard dans un anneau de 280 à 560 unités autour de lui. Avant de l'y poser, le moteur vérifie qu'aucun rocher n'est à moins de 60 unités (en plus des deux rayons) et qu'aucun autre vaisseau n'est à moins de 100 unités. Il essaie jusqu'à 60 points ; si aucun n'est sûr, le saut est annulé et la recharge n'est pas consommée. La même recherche sert à faire réapparaître un vaisseau détruit.

### 4.4 Rochers et collisions

Le monde est infini : les rochers apparaissent entre 820 et 1 250 unités autour de chaque joueur et disparaissent au-delà de 2 400 unités. Leur nombre, leur taille (rayon 18 à 46) et leur vitesse (60 à 150 unités/s) dépendent de la difficulté de la région.

Toutes les collisions sont circulaires, sans racine carrée :

```latex
(x_1 - x_2)^2 + (y_1 - y_2)^2 \le (r_1 + r_2)^2
```

Un rocher touché par un tir ou un vaisseau éclate : au-dessus d'un rayon de 26, il se brise en deux morceaux plus petits et plus rapides. Le choc inflige au vaisseau des dégâts proportionnels à la taille du rocher, suivis de 0,6 s d'invulnérabilité.

### 4.5 Adversaires

Des pirates pilotés par BotPilot patrouillent, poursuivent le joueur à moins de 1 100 unités et tirent à moins de 620. Les créatures, gérées par CreatureSystem, ont chacune leur comportement selon leur espèce (section 7). Tout est calculé par la simulation, donc par le serveur en multijoueur.

## 5. Réseau et synchronisation

### 5.1 Serveur autoritaire

Le serveur (GameServer) exécute seul la simulation, sans fenêtre. Les clients n'envoient que l'état de leurs commandes (tourner, avancer, freiner, tirer, se téléporter) et affichent le monde que le serveur leur renvoie. Un client ne peut donc ni tricher sur sa position ni désynchroniser la partie. L'hôte d'une partie lance le serveur dans son propre programme et s'y connecte comme les autres. Une partie accepte jusqu'à 8 joueurs.

### 5.2 Deux protocoles, deux usages

| Canal | Port par défaut | Usage | Format |
| --- | --- | --- | --- |
| TCP | 5000 | Connexion, attribution d'un identifiant, début et fin de partie, ping, départs, objets et conquêtes | Une ligne de texte par message (JOIN, WELCOME, PLAYER, GAME\_START, GAME\_END, LEAVE…) |
| UDP | 5001 | Commandes du client toutes les 33 ms ; états du monde à 30 Hz | Paquets binaires compacts (PacketCodec), commande de 18 octets |

TCP garantit que les messages critiques arrivent, dans l'ordre. UDP est plus rapide et ne bloque jamais : un paquet perdu est simplement remplacé par le suivant, 33 ms plus tard.

### 5.3 Déroulement d'une connexion

1. Le client ouvre une connexion TCP et envoie JOIN avec son pseudo et son vaisseau.
2. Le serveur rend le pseudo unique (Alice, Alice\_2…) et répond WELCOME avec un identifiant, un jeton secret et le port UDP.
3. Le client envoie ses commandes en UDP, signées par l'identifiant et le jeton ; le serveur ignore tout paquet mal signé.
4. Le serveur diffuse l'état du monde à chaque client un tick sur deux, soit 30 fois par seconde.
5. À la fin, LEAVE, une fermeture du socket ou 8 s de silence retirent le joueur, sans arrêter la boucle des autres.

### 5.4 Ordre des paquets et fluidité

Chaque paquet UDP porte un numéro de séquence croissant. Le récepteur ignore tout paquet dont le numéro n'est pas plus grand que le dernier reçu : un état en retard ou en double ne fait jamais reculer l'affichage.

Pour garder un affichage à 60 images par seconde avec seulement 30 états par seconde, le client extrapole les positions entre deux états à partir des vitesses reçues. Les événements ponctuels (explosions, téléportations) sont répétés pendant 6 ticks dans les paquets suivants, pour survivre à une perte.

### 5.5 Zone d'intérêt

Le monde étant infini, le serveur n'envoie à chaque joueur que les objets situés à moins de 1 700 unités de son vaisseau. La taille des paquets reste ainsi stable, quel que soit le nombre de joueurs dispersés sur la carte.

### 5.6 Arrêt propre

À l'arrêt, le serveur prévient les clients (SERVER\_CLOSING), ferme les sockets puis attend la fin de ses threads. Côté client, quitter une partie ferme les deux connexions et rend la main au menu.

## 6. Rendu 2D et moteur 3D

### 6.1 Rendu 2D

L'affichage utilise Java 2D dans un JPanel Swing. Aucune image n'est chargée : les vaisseaux, les rochers et les créatures sont dessinés par programme avec des formes géométriques, des dégradés et de la transparence (ShipRenderer, CreatureRenderer). Le fond spatial (SpaceBackground) superpose plusieurs couches d'étoiles qui défilent à des vitesses différentes, ce qui donne une impression de profondeur. Une caméra suit le vaisseau du joueur et l'image s'adapte à la taille de la fenêtre.

### 6.2 Un moteur 3D écrit en Java pur

Le sujet interdit les moteurs externes. Le rendu 3D (package render3d) a donc été écrit entièrement avec Java 2D, en restant fidèle au cahier des charges : la physique ne change pas et se joue toujours sur le plan z = 0. Seul l'affichage change.

| Classe | Rôle |
| --- | --- |
| Camera3D | Caméra inclinée de 42° avec un champ de vision de 50° ; projette un point 3D sur l'écran et retrouve le point du plan sous la souris |
| Mesh, Shapes3D | Maillages de faces planes avec leur normale : extrusion, ellipsoïde, dôme, cylindre, rocher irrégulier |
| Models3D | Construit le modèle 3D de chaque vaisseau à partir de son dessin 2D, ainsi que les rochers et les créatures |
| MeshPainter | Trie les faces de la plus lointaine à la plus proche (algorithme du peintre) et les éclaire selon l'angle avec la lumière |
| Scene3D | Dessine le sol, les ombres, les flammes des réacteurs, les boucliers et l'inclinaison des vaisseaux en virage |

La touche V (réglable) ou une case des Options fait passer de la vue 3D à la vue de dessus 2D en pleine partie. Les aperçus du menu et du garage utilisent les mêmes modèles, qui tournent sur eux-mêmes.

### 6.3 Performances

Mesuré sur un écran virtuel sans carte graphique, le jeu tourne à environ 45 images par seconde en 2D et 40 en 3D. Sur un vrai poste, le rendu accéléré de Java 2D donne en général davantage. La simulation reste à 60 ticks/s dans tous les cas, car elle tourne dans son propre thread.

## 7. Gameplay

### 7.1 Un monde continu

L'espace n'a pas de bords. Il est découpé en secteurs de 3 000 unités regroupés en régions et en galaxies. Chaque région a une difficulté de 1 à 10, calculée à partir d'une graine fixe : la carte est la même pour tous les joueurs et à chaque partie. La difficulté règle le nombre, la vitesse et la taille des rochers ainsi que la force des pirates. Le départ se fait à la Station Origine, zone de difficulté 1.

La carte du monde (touche Tab) affiche les régions, les nids de créatures, les zones de raid et les cibles du jour, et permet de poser un point de passage. Un radar rond montre les dangers proches.

### 7.2 Créatures et classes de menace

Six espèces originales peuplent les galaxies, chacune avec un comportement propre, calculé par le serveur.

| Espèce | Comportement |
| --- | --- |
| Essaim de lucioles | Se déplace en essaim |
| Rôdeur du vide | Charge le joueur |
| Méduse astrale | Émet des impulsions |
| Scarabée de fer | Crache des projectiles |
| Wyrm solaire | Souffle un jet de feu |
| Kraken nébulaire | Impulsions, très résistant |

Chaque créature reçoit une classe de menace qui multiplie ses points de vie, ses dégâts et sa taille : E (nuisance), D, C, B, A, S (catastrophe) et Ω (cataclysme, 12 fois les PV de base). Les noms et les classes sont des créations du projet. Chaque jour, des primes sur des créatures nommées et des reliques à ramasser sont proposées sur la carte. Dans les zones de raid (arène, ruines, ceinture), le score compte double.

### 7.3 Progression : jetons, garage et missions

Le joueur gagne des jetons en détruisant des rochers, des pirates et des créatures. Il en reçoit 300 au départ. Ils servent à acheter de nouveaux vaisseaux au garage : Faucon (offert), Aiguille, Orque, Spectre, Titan, Nova et Phénix, chacun avec ses caractéristiques. Huit missions actives (3 quotidiennes, 3 hebdomadaires, 2 en ligne) rapportent des jetons en plus. Les statistiques et le niveau du vaisseau sont sauvegardés dans un profil local.

### 7.4 Soins et boutique

Les PV se régénèrent après 6 s sans dégâts, et les pirates lâchent parfois des orbes de soin. La boutique vend six objets, utilisables en jeu depuis une barre de raccourcis.

| Objet | Effet | Prix (jetons) |
| --- | --- | --- |
| Kit de réparation | Rend 50 % des PV | 60 |
| Postcombustion | Vitesse et poussée x1,6 pendant 6 s | 90 |
| Bouclier | Aucun dégât pendant 5 s | 120 |
| Surcharge | Tirs x1,5 plus rapides et x1,6 plus forts pendant 8 s | 150 |
| Onde de choc | Compétence : explosion autour du vaisseau, recharge 25 s | 900 |
| Nanorobots | Compétence : régénère 6 % des PV par seconde pendant 10 s | 700 |

### 7.5 Territoire

Le joueur peut conquérir des secteurs en posant une balise et en la défendant. La première base est offerte ; chaque secteur suivant doit toucher le territoire et coûte 100 + 40 × difficulté jetons. Un secteur s'améliore jusqu'au niveau 5. Il produit des jetons chaque heure, même hors ligne (dans la limite de 24 h), et donne des bonus à son propriétaire. En ligne, on peut prendre les secteurs des autres joueurs.

## 8. Interface, son et commandes

### 8.1 Menus et interface

Le jeu s'ouvre sur un menu principal inspiré des jeux récents : boutons lumineux, fond étoilé animé, aperçu 3D du vaisseau choisi et solde de jetons. Il mène aux écrans Solo, Multijoueur, Garage, Missions, Boutique, Territoire, Profil, Options et Comment jouer. Tous partagent un même style défini dans UiKit.

En partie, le HUD affiche les PV, le score, la vitesse, l'état de la téléportation, la région traversée et sa difficulté, la barre d'objets, le radar et, en ligne, le ping et le classement. Une ligne d'aide rappelle les commandes avec les touches réellement réglées.

### 8.2 Son et musique synthétisés

Le jeu ne contient aucun fichier audio. Tous les sons sont calculés par programme avec javax.sound.sampled : tirs, impacts, explosions, téléportation, soins, alarme de PV bas, clics des menus, souffle du réacteur. La musique est générée en temps réel : une ambiance calme dans les menus et un thème de combat en jeu, dont la batterie et la basse montent quand des ennemis approchent. Un thread de mixage produit un son stéréo 44,1 kHz ; trois curseurs règlent les volumes.

Des effets visuels accompagnent le son : tremblement de l'écran, flashs des explosions, bords rouges quand le vaisseau est touché.

### 8.3 Trois modes de commande

| Mode | Pilotage |
| --- | --- |
| Clavier | Touches pour tourner, avancer, freiner, tirer et se téléporter |
| Clavier + souris | Le vaisseau vise le pointeur ; clic gauche pour tirer, clic droit pour avancer, molette pour se téléporter |
| Manette | Stick pour diriger, gâchettes pour avancer et freiner, vibrations quand on est touché |

La manette (Xbox ou compatible) est lue sous Windows dans la bibliothèque système XInput. Pour rester en Java pur, l'appel passe par l'API Foreign Function & Memory de Java (java.lang.foreign), invoquée par réflexion : aucune bibliothèque externe, et le projet compile toujours en Java 17.

### 8.4 Aucune touche fixe

Les 32 actions du jeu se règlent dans les Options : deux touches de clavier et un bouton de manette chacune. Elles sont réparties en deux groupes, le pilotage et les menus. Une même touche peut donc servir à tirer en jeu et à valider dans un menu. Quand une touche est reprise par une autre action du même groupe, elle est retirée de l'ancienne. Les réglages sont sauvegardés dans le profil.

### 8.5 Tout le jeu à la manette

MenuNavigator permet de parcourir tous les menus sans souris. La croix ou le stick déplacent un cadre doré vers le bouton le plus proche dans la direction choisie, A valide, B revient en arrière et le stick droit fait défiler. Un clavier virtuel s'ouvre pour saisir un pseudo ou une adresse IP. En jeu, la pause, la carte, l'écran de fin et le lancement d'une partie se pilotent aussi à la manette. Les aides affichent alors les vrais noms des boutons (A, B, X, Y, LB, RT, croix).

## 9. Tests et validation

Les 69 vérifications automatiques de la version finale réussissent toutes. Elles sont regroupées dans un programme SelfTest, sans bibliothèque de test externe, qui se lance en une commande et s'exécute sans fenêtre :

```
javac -encoding UTF-8 -d out $(find src -name "*.java")
java -cp out com.spacegame.SelfTest
```

| Domaine | Vérifications | Exemples de ce qui est contrôlé |
| --- | --- | --- |
| Profil et progression | 14 | Jetons de départ, achats refusés sans solde, missions payées une seule fois, sauvegarde du profil |
| Réseau multijoueur | 12 | Deux vrais clients sur le réseau local, cadence de 30 états/s, paquets invalides ignorés, départ d'un joueur sans arrêt de la partie |
| Simulation et combat | 10 | Monde continu, éclatement des rochers, téléportation vers une zone dégagée, tirs entre joueurs |
| Son et commandes | 9 | Niveaux sonores sans saturation, appel natif en Java pur, 32 actions réglables, sauvegarde des boutons de manette |
| Régions et carte | 9 | Difficulté croissante, carte identique pour tous, cibles du jour |
| Soins, objets et territoire | 7 | Régénération, bouclier, recharge des compétences, règles de conquête |
| Créatures | 5 | Attaque d'un Rôdeur, apparition des primes, transmission réseau |
| Rendu 3D | 3 | Centrage et perspective de la caméra, construction de tous les modèles |

Le test réseau démarre un vrai serveur et deux clients dans le même programme. Il vérifie par exemple que le client B voit le vaisseau de A accélérer, ce qui valide toute la chaîne : commande UDP, simulation sur le serveur, état diffusé, décodage chez l'autre client.

### 9.1 Autres contrôles

- **Deux compilateurs** : le code compile sans erreur ni avertissement avec javac (avertissements activés) et avec le compilateur d'Eclipse (ecj).
- **Captures automatiques** : un robot Java pilote le jeu dans un écran virtuel pour vérifier visuellement les menus, la 3D, la carte, la navigation au clavier et le clavier virtuel.
- **Tests en conditions réelles** : chaque livraison est installée et essayée dans Eclipse sous Windows. La classe MainDemo lance en une commande un serveur et 2 à 8 fenêtres de joueurs reliées par le vrai réseau, pour la démonstration multi-fenêtres.

La manette n'a pu être testée que par simulation de ses boutons et par l'appel natif ; un essai avec une manette physique reste à faire.

## 10. Résultats, limites et perspectives

### 10.1 Résultats

Toutes les exigences du sujet sont remplies, dans l'ordre imposé.

| Exigence | Où elle est traitée |
| --- | --- |
| 100 % Java, sans moteur externe | Java 2D, javax.sound et java.lang.foreign uniquement (section 6, 8) |
| Rotation, propulsion avec traînée, tir avec recharge | SimulationEngine (section 4.2, 4.3) |
| Téléportation sûre | findSafePosition (section 4.3) |
| Rochers qui défilent et éclatent, collisions circulaires | SimulationEngine, CollisionSystem (section 4.4) |
| Quatre packages séparés | model, simulation, network, client (section 3) |
| Pas fixe à 60 ticks/s, sans fenêtre | FixedTimestepLoop, GameServer (section 4.1, 5.1) |
| Serveur autoritaire, TCP + UDP, numéros de séquence | network (section 5) |
| Déconnexions et fermeture propres | Section 5.3, 5.6 ; vérifié par les tests réseau |
| HUD et démonstration multi-fenêtres | GamePanel, MainDemo (section 8.1, 9.1) |

### 10.2 Limites

- **Manette sous Windows seulement** : XInput n'existe que sur Windows, et la lecture demande Java 22 ou plus. Ailleurs, le jeu se joue au clavier et à la souris.
- **Pas de compensation de latence** : le client affiche ce que le serveur envoie, extrapolé ; il ne prédit pas son propre vaisseau. Avec un ping élevé, les commandes paraissent légèrement en retard.
- **3D par algorithme du peintre** : le tri des faces suffit pour des objets séparés, mais deux objets qui s'interpénètrent peuvent montrer des défauts d'ordre d'affichage. Le rendu se fait sur le processeur.
- **Profil local** : jetons, vaisseaux et territoires sont gardés sur le poste du joueur, sans serveur central ; un joueur averti pourrait modifier son fichier.
- **Réseau local** : le jeu en ligne suppose que les joueurs atteignent directement l'hôte (même réseau ou ports ouverts).

### 10.3 Perspectives

1. Prédiction côté client avec réconciliation, pour un pilotage plus réactif en ligne.
2. Un serveur de comptes pour sauvegarder les profils et territoires en ligne.
3. Un Z-buffer logiciel ou JavaFX 3D pour un rendu 3D plus robuste.
4. Un mode équipe et des événements de serveur (boss Ω partagé par tous les joueurs).

## 11. Conclusion

Le projet aboutit à un jeu complet, jouable seul ou à plusieurs, qui respecte toutes les contraintes du sujet : Java pur, simulation à pas fixe, serveur autoritaire, TCP pour le contrôle et UDP pour le temps réel.

Le choix décisif a été de séparer strictement la simulation de l'affichage dès le premier jalon. Grâce à lui, le passage au serveur sans fenêtre n'a demandé aucune réécriture. Il a aussi permis d'ajouter ensuite la 3D, le son et la manette sans toucher aux règles du jeu. Les vérifications automatiques, passées de 48 à 69 au fil des jalons, ont sécurisé chaque ajout.

Sur le plan technique, le projet a permis de pratiquer la programmation concurrente, la conception d'un protocole réseau binaire, la géométrie 3D, la synthèse sonore et l'appel de fonctions natives depuis Java, avec la seule bibliothèque standard.

## 12. Annexes

### A. Lancer le projet

| Programme | Commande | Usage |
| --- | --- | --- |
| MainApp | java -cp out com.spacegame.MainApp | Jeu complet avec le menu |
| MainSolo | java -cp out com.spacegame.MainSolo | Partie solo directe (jalon 1) |
| MainServer | java -cp out com.spacegame.MainServer | Serveur sans fenêtre |
| MainClient | java -cp out com.spacegame.MainClient | Client qui rejoint un serveur |
| MainDemo | java -cp out com.spacegame.MainDemo 3 | Serveur + 3 fenêtres de joueurs |
| SelfTest | java -cp out com.spacegame.SelfTest | 69 vérifications automatiques |

Prérequis : Java 17 ou plus ; Java 22 ou plus et Windows pour la manette. Dans Eclipse, il suffit d'exécuter MainApp comme application Java. Pour la manette, l'option de JVM --enable-native-access=ALL-UNNAMED supprime l'avertissement de Java sur les accès natifs.

### B. Commandes par défaut

| Action | Clavier | Manette |
| --- | --- | --- |
| Diriger | — | Stick gauche |
| Tourner | ← → ou Q / D | — |
| Propulsion / frein | ↑ ou Z / ↓ ou S | RT / LT |
| Tir | Espace ou Ctrl | RB |
| Téléportation | T ou Maj | B |
| Objets 1 à 6 | 1 à 6 | Croix, LB, Y |
| Conquérir le secteur | B | R3 |
| Carte du monde | Tab | View |
| Vue 3D / 2D | V | L3 |
| Pause | Échap ou P | Menu |
| Menus : choisir, valider, retour | Flèches, Entrée, Échap | Croix ou stick, A, B |

Toutes ces commandes se modifient dans les Options.

### C. Protocole TCP

| Sens | Message | Rôle |
| --- | --- | --- |
| Client → serveur | JOIN nom modèle | Demande à rejoindre |
| Serveur → client | WELCOME id jeton portUdp tickRate nomFinal | Accepte et attribue l'identifiant |
| Serveur → tous | PLAYER, JOINED, LEFT | Liste des joueurs, arrivées, départs |
| Serveur → tous | GAME\_START, GAME\_END id:nom:score:victoires;… | Début et fin de partie, classement |
| Les deux | PING t / PONG t | Mesure du ping chaque seconde |
| Client → serveur | USE, CLAIM, LEAVE | Objet utilisé, conquête, départ |
| Serveur → client | TERRITORY, ERROR, SERVER\_CLOSING | Territoires, erreur, arrêt du serveur |

### D. Code source

Le code complet (89 classes, environ 17 500 lignes, plus 719 lignes de tests) est déposé dans le dépôt GitHub privé du projet, avec un README qui reprend l'architecture et les commandes.
