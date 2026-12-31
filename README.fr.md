# Gakkel : simulateur d'essaim

> Un système de mission pour drones, qui commence par la recherche d'une épave.
> Ce dépôt contient le backend de simulation (Java) et la vue 3D (Unity).

[![CI](https://github.com/gakkel-labs/swarm-simulator/actions/workflows/ci.yml/badge.svg)](https://github.com/gakkel-labs/swarm-simulator/actions)
[![License: PolyForm Noncommercial 1.0.0](https://img.shields.io/badge/License-PolyForm%20Noncommercial%201.0.0-blue.svg)](LICENSE)
[![Java](https://img.shields.io/badge/Java-21-orange.svg)](https://openjdk.org/projects/jdk/21/)

> English version: [`README.md`](README.md)

![La vue Unity : l'essaim de drones au-dessus du fond marin](docs/images/unity-swarm.jpg)

---

## L'idée

Un avion a disparu en mer. Quelque part dans une zone de 50 à 100 km², son épave
repose sur le fond. **L'opérateur** travaille au centre d'opérations d'un navire de
recherche. Il coordonne plusieurs flottes de drones pour la retrouver, et il ne doit
pas la rater.

Gakkel est le système qui aide l'opérateur à préparer et à suivre ce type de mission.
La recherche d'épave est la mission de référence, mais Gakkel vise toute mission de
drones : inspection, cartographie des fonds (bathymétrie), guerre des mines,
exploration scientifique (prélèvements, pose d'instruments, mesures de l'eau).

Une flotte travaille en quatre temps :

1. **Déposer :** un **porte-drones** dépose un **essaim de drones de détection** dans la zone de recherche.
2. **Détecter :** l'essaim fouille la zone de recherche et trouve les contacts (première détection).
   Le porte-drones parle avec l'essaim et relaie les informations au centre d'opérations.
3. **Confirmer :** le porte-drones déploie ensuite des **drones spécialisés** pour vérifier
   un contact sur place. L'opérateur en donne l'ordre, ou laisse Gakkel le faire automatiquement.
4. **Intervenir :** un drone spécialisé traite le contact confirmé, par exemple il récupère
   la boîte noire ou neutralise une mine.

Plus d'infos sur l'opérateur : [`docs/produit/persona-operateur.fr.md`](docs/produit/persona-operateur.fr.md).

---

## Ce qui marche aujourd'hui

L'étape 1 (une belle scène Unity) est terminée, et l'étape 2 (trouver la meilleure configuration de
flotte) presque : il reste sa démo. Le même moteur Java sert à deux choses.

**Trouver la meilleure flotte, avant la mission.** À partir d'un fichier de mission (zone de
recherche, profondeur, point de dépôt, temps limite), le backend simule des centaines de missions
pour chaque configuration de flotte :

- Un **porte-drones** dépose les drones de détection un par un. Ils plongent, cherchent avec leur
  sonar et remontent avant le temps limite.
- **Cinq schémas de recherche** sont comparés : Boids, la tondeuse (des lignes parallèles), la
  tondeuse auto-répartie (les drones se partagent les lignes par de courts messages), la colonie de
  fourmis, et la colonie de fourmis + Boids.
- Le **score** est la probabilité de succès de la mission, sur 300 scénarios communs à toutes les
  flottes. La même graine donne le même résultat.
- L'**optimiseur** essaie toutes les flottes d'un plan et en propose trois : la plus sûre, la plus
  rapide et la plus économe.
- Un **test de résilience** perd des drones exprès, pour voir comment une flotte tient le coup.

Sur une zone de recherche de 4 × 4 km, à 1 000 m de fond, avec un temps limite de 12 h :

| Flotte | Probabilité de succès | Temps estimé |
|---|---|---|
| Méthode habituelle : 10 drones à sonar latéral, tondeuse | 93,7 % | 12,0 h |
| **La plus sûre** : 10 drones à sonar latéral, tondeuse auto-répartie | 96,7 % | 12,0 h |
| **La plus rapide** : 20 drones manœuvrants, tondeuse | 90,7 % | 5,2 h |
| **La plus économe** : 10 drones manœuvrants, tondeuse | 86,7 % | 6,0 h |

Ce sont des conditions idéales : un fond plat et aucun obstacle. Ce que ces chiffres montrent, et
leurs limites : [le bilan de l'étape 2](docs/produit/project-write-up.fr.md).

**Regarder l'essaim en direct, dans Unity.** Le backend simule 20 drones qui se déplacent en groupe
(Boids), évitent des obstacles et fuient un prédateur. La vue 3D les montre au-dessus d'un vrai
fond marin (bathymétrie de la dorsale de Gakkel) :

- La **vue détaillée** montre des modèles 3D (drones, un requin pour le prédateur, une épave, des
  cheminées hydrothermales) ; la **vue simple** (touche V) montre des formes simples. Trois
  caméras : vue d'ensemble, suivi d'un drone, caméra libre.
- Un **clic gauche place une cible** (l'« épave »). Le premier drone qui passe à moins de 10 m la
  détecte : le drone clignote et l'écran affiche quel drone l'a trouvée et au bout de combien de
  secondes.

Ce qui **n'existe pas** encore :

- Pas de drones spécialisés : les étapes Confirmer et Intervenir ne sont pas simulées.
- Unity ne rejoue pas une mission notée : la vue montre seulement la démo Boids en direct (étape 4).
- Pas de poste de contrôle : la mission est un fichier JSON et l'optimiseur une ligne de commande
  (étape 3).
- Pas de conditions réelles dans le score : vrai fond marin, courant, erreurs de navigation, faux
  contacts (étape 3.5).

## Le cœur de l'essaim : Boids

Le projet est parti de l'algorithme **Boids**, inventé par Craig Reynolds en 1986 pour
animer des vols d'oiseaux. Il n'y a **pas de chef** : chaque drone regarde seulement ses
voisins proches et suit trois règles simples.

- **Séparation :** ne pas trop s'approcher de ses voisins.
- **Alignement :** aller dans la même direction que ses voisins.
- **Cohésion :** rester près du groupe.

De ces règles locales naît un comportement de groupe. C'est bien adapté à un essaim de
drones : pas de cerveau central, donc perdre un drone n'arrête pas les autres. Gakkel ajoute quelques règles :
éviter les obstacles, rester dans la zone de recherche, fuir un prédateur, et un peu
d'errance aléatoire (désactivée par défaut).

Les simulations montrent aussi sa limite. Un essaim qui reste groupé cherche mal : avec les mêmes
10 drones à sonar latéral, Boids trouve l'épave bien moins souvent que la tondeuse, car les drones
fouillent les mêmes endroits. La tondeuse auto-répartie garde l'idée de départ de Boids, pas de chef
et des décisions locales, et s'en sert pour se partager la zone de recherche au lieu de rester
groupés.

Détails, schémas et formules : [`docs/01-boids-rules.fr.md`](docs/01-boids-rules.fr.md).

## Où va le projet

Les prochaines étapes sont suivies dans les jalons (milestones) GitHub :
[Step 1 : Belle scène Unity](https://github.com/gakkel-labs/swarm-simulator/milestone/5),
[Step 2 : Trouver la meilleure configuration de flotte](https://github.com/gakkel-labs/swarm-simulator/milestone/6),
[Step 3 : Saisir la mission sur le web](https://github.com/gakkel-labs/swarm-simulator/milestone/8),
[Step 3.5 : Conditions réelles](https://github.com/gakkel-labs/swarm-simulator/milestone/14),
[Step 3.6 : Flotte complète](https://github.com/gakkel-labs/swarm-simulator/milestone/15),
[Step 4 : Rejouer la meilleure configuration dans Unity](https://github.com/gakkel-labs/swarm-simulator/milestone/7),
[Step 5 : Modifier les recommandations et relancer](https://github.com/gakkel-labs/swarm-simulator/milestone/9),
[Step 6 : Suivre la mission](https://github.com/gakkel-labs/swarm-simulator/milestone/10).

Le poste de contrôle de l'opérateur (application web) a son propre dépôt :
[mission-console](https://github.com/gakkel-labs/mission-console). Les rôles sont :
le **poste de contrôle** définit la mission, le **backend Java** lance les simulations et
propose la meilleure configuration de flotte, et **Unity** ne fait qu'afficher : la vue 3D
permettra de suivre une mission en temps réel et de la rejouer ensuite, en voyant les
déplacements des drones. La simulation est une aide, pas une obligation : l'opérateur
peut aussi créer une mission seul, de bout en bout, en choisissant lui-même la
configuration de flotte. Plus tard, l'opérateur pourra aussi créer une **campagne** :
une suite de plusieurs missions, préparées ensemble (voir le
[glossaire](docs/produit/glossaire.fr.md)).

---

## Essayer

### Prérequis

| Outil        | Version              | Notes                                          |
|--------------|----------------------|------------------------------------------------|
| JDK          | 21 (Temurin OK)      | `java -version` doit afficher 21               |
| Maven        | 3.9+                 | `mvn -v`                                       |
| Unity Hub    | avec l'éditeur 6000.4.6f1 (Unity 6) | modèle URP                      |
| Port libre   | `50051` (gRPC)       | Modifiable avec `SWARM_PORT` (voir [Configuration](#configuration)) |

### 1. Lancer le backend

```bash
mvn install -DskipTests
mvn -pl swarm-server exec:java -Dexec.mainClass="fr.gakkel.swarmsimulator.swarmserver.server.SwarmServer"
```

Vous devez voir :

```
SwarmServer on :50051 — sim 30Hz — stream 20Hz
```

### 2. Ouvrir la vue Unity

1. Dans **Unity Hub**, *Add project from disk* → choisir `unity-client/`.
2. Ouvrir le projet avec **Unity 6 (6000.4.6f1)**.
3. Charger la scène `Assets/Scenes/SampleScene.unity`.
4. Appuyer sur **Play**.

### 3. Résultat attendu

- Des drones apparaissent au-dessus du fond marin et se déplacent en groupe.
- Un prédateur (un requin, ou une sphère rouge en vue simple) les chasse ; les drones proches s'enfuient.
- Clic gauche dans la scène pour placer la cible. Quand un drone passe près d'elle,
  le drone clignote et l'écran affiche « Found by … in …s ».
- Touches : **V** vue détaillée / simple, **B** rochers du fond, **F** caméra de suivi,
  **N** drone suivant, **Tab** caméra libre. Liste complète : [intégration Unity §9](docs/03-unity-integration.fr.md#9-caméras-et-commandes).

Si rien n'apparaît, la cause la plus fréquente est un port gRPC déjà utilisé : arrêter
la JVM précédente ou lancer le backend sur un autre port avec `SWARM_PORT=50052 …`.

---

## Détails techniques

### Architecture

Deux processus indépendants communiquent en gRPC. Le backend est la seule autorité sur
l'état de la simulation ; Unity ne fait que l'afficher.

```mermaid
flowchart LR
    subgraph Backend["Backend Java (swarm-server)"]
        SIM[SimulationLoop<br/>tick 30 Hz]
        WORLD[(World<br/>drones, obstacles,<br/>prédateur, cible)]
        BCAST[SwarmObserverImpl<br/>diffusion 20 Hz]
        CTRL[SimulationControlImpl<br/>RPC PlaceTarget]
        SIM -->|écrit| WORLD
        WORLD -->|lit| BCAST
        CTRL -->|modifie| WORLD
    end

    subgraph Unity["Vue Unity"]
        RECV[WorldStateReceiver<br/>Task en arrière-plan]
        DISP[MainThreadDispatcher<br/>ConcurrentQueue]
        VIZ[SwarmVisualizer<br/>+ Target/PredatorRenderer]
        RECV -->|Enqueue| DISP
        DISP -->|coroutine par frame| VIZ
    end

    BCAST ==>|flux WorldState 20 Hz| RECV
    VIZ -.->|PlaceTarget unaire| CTRL
```

Pour aller plus loin : [`docs/architecture.fr.md`](docs/architecture.fr.md) (repères,
threads, catalogue des messages).

### Pourquoi ces choix : ADR

- [ADR-0001](docs/adr/0001-grpc-streaming.fr.md) : **gRPC server-streaming** pour
  pousser le WorldState à 20 Hz (plutôt que du polling ou des WebSockets).
- [ADR-0002](docs/adr/0002-no-spring-boot-for-mvp.fr.md) : **Pas de Spring Boot** pour
  le MVP ; `main()` + `ScheduledExecutorService` + `ServerBuilder` suffisent.
- [ADR-0003](docs/adr/0003-minimal-3d-assets.fr.md) : **Assets 3D minimalistes**
  (capsules grises, primitives) pour la première version.
- [ADR-0004](docs/adr/0004-target-placement-operator-triggered.fr.md) : **Cible placée
  par l'opérateur** (clic), branchable plus tard sur une automatisation.
- [ADR-0005](docs/adr/0005-mission-console-replaces-fleet-dashboard.fr.md) :
  **mission-console** remplace l'ancien projet fleet-dashboard.
- [ADR-0006](docs/adr/0006-detailed-and-simple-view.fr.md), **Vue détaillée et vue simple** :
  modèles 3D pour une démo, formes simples pour l'opérateur (touche V).
- [ADR-0007](docs/adr/0007-coordinate-frames.fr.md), **Repères** : le backend garde ses
  propres axes, le réseau est en NED, Unity convertit de son côté.
- [ADR-0008](docs/adr/0008-shared-world-concurrency.fr.md) : **Partager le World sans verrou**
  entre le thread de simulation et le thread de diffusion.
- [ADR-0009](docs/adr/0009-storage-and-offline-operation.fr.md) : **Une seule base PostgreSQL tenue
  par le backend**, et une installation qui marche hors ligne sur un poste à bord (proposée).
- [ADR-0010](docs/adr/0010-sorted-drone-list.fr.md) : **Garder les drones triés par id** pour que
  la même graine donne le même résultat, et ne pas optimiser pour l'instant (proposée).
- [ADR-0011](docs/adr/0011-model-assumptions-and-scale.fr.md), **Une échelle réaliste pour le score** :
  zone de recherche de 7 x 7 km, fiche technique du drone, sonar latéral, voisins par modem
  acoustique ; la démo Unity garde un petit monde (proposée).
- [ADR-0012](docs/adr/0012-loss-risk-replaces-the-predator.fr.md) : **Un risque de perte au lieu
  du prédateur** : l'opérateur choisit un niveau (aucun à extrême), les drones perdus ne
  reviennent pas ; le prédateur reste pour la démo en direct seulement (proposée).
- [ADR-0013](docs/adr/0013-simulation-events-and-end-of-a-run.fr.md) : **Des événements et une fin
  pour chaque run** : le moteur renvoie ce qui s'est passé (cible détectée, drone perdu...) au lieu
  de l'écrire dans les logs ; une simulation de scoring pose son épave au départ et s'arrête à la détection, au
  temps limite ou quand il n'y a plus de drone ; prédateur et réapparition sont des options de
  démo (proposée).
- [ADR-0014](docs/adr/0014-drop-dive-ascent-and-recovery.fr.md) : **Dépôt, plongée, remontée et
  récupération** : un porte-drones dans la flotte, un point de dépôt et un temps limite dans la
  mission ; seules les heures de lancement et les heures limites d'arrivée en surface sont
  calculées d'avance, le reste est simulé ; remplace en partie les ADR-0011 et ADR-0013 (proposée).
- [ADR-0015](docs/adr/0015-coverage-and-end-of-the-search.fr.md) : **Couverture et fin de la
  recherche** : le fond couvert se compte sur une grille, avec la règle de détection ; le seuil de
  couverture dit si une mission sans épave est réussie, et la recherche continue
  jusqu'à la couverture d'arrêt, tant qu'il reste du temps (proposée).
- [ADR-0016](docs/adr/0016-what-the-engine-knows-and-what-a-drone-knows.fr.md) : **Séparer ce que sait
  le moteur de ce que sait un drone** : le moteur joue la mer et le sonar, le logiciel embarqué de
  chaque drone décide, et il ne sait jamais où est l'épave (proposée).
- [ADR-0017](docs/adr/0017-lawnmower-lines-in-pairs.fr.md) : **Placer les lignes de la tondeuse par
  paires** : à 35 m puis 85 m pour le sonar latéral, pour que chaque ligne voie le trou de l'autre ;
  remplace la section 6 de l'ADR-0011 (proposée).
- [ADR-0018](docs/adr/0018-fleet-optimizer-first-version.fr.md) : **Essayer toutes les flottes
  tirées du catalogue, et en proposer trois** : la plus sûre, la plus rapide et la plus économe,
  comparées scénario par scénario (proposée).
- [ADR-0019](docs/adr/0019-spread-lawnmower-and-drone-messages.fr.md) : **Répartir les bandes de la
  tondeuse grâce à de courts messages entre drones** : chaque drone annonce le milieu de sa bande
  et s'écarte de ses voisins encore là ; un drone silencieux est oublié après 30 min (proposée).
- [ADR-0020](docs/adr/0020-ant-colony-one-map-per-drone.fr.md) : **Colonie de fourmis avec une
  carte par drone** : chaque drone marque ce qu'il croit fouillé, d'après sa propre trace et les
  branches que les autres annoncent (proposée).
- [ADR-0021](docs/adr/0021-ant-colony-boids-marks-as-a-force.fr.md) : **Colonie de fourmis +
  Boids** : les marques sont une force de plus, à côté des règles Boids (proposée).
- [ADR-0022](docs/adr/0022-mission-file-and-evaluation-plan.fr.md) : **Séparer la mission, le plan
  d'évaluation et les réglages du serveur** : la mission dans un fichier JSON vérifié en entier
  avant toute simulation, les flottes à essayer dans un plan d'évaluation (#239), une seule source
  pour chaque valeur (proposée).
- [ADR-0023](docs/adr/0023-boids-radii-from-the-modem-and-the-sonar.fr.md) : **Des rayons Boids
  tirés du matériel** : le modem acoustique pour l'alignement et la cohésion, le capteur de
  recherche pour la séparation (proposée).
- [ADR-0024](docs/adr/0024-graded-separation-and-three-boids-settings.fr.md) : **Une séparation qui
  grandit quand le voisin se rapproche**, et trois réglages Boids : complet, dispersion, démo en
  direct (proposée).
- [ADR-0025](docs/adr/0025-lawnmower-line-direction.fr.md) : **Choisir la direction des lignes de
  la tondeuse d'après le drone le plus chargé** : sud-nord ou ouest-est, celle où le drone qui a le
  plus de lignes a le moins de chemin ; sud-nord à égalité (proposée).
- [ADR-0026](docs/adr/0026-spread-lawnmower-line-direction.fr.md) : **Donner la même direction
  des lignes à la tondeuse auto-répartie** : ses bandes sont découpées en travers des lignes, dans
  le repère des lignes de l'ADR-0025 (proposée).
- [ADR-0027](docs/adr/0027-fleet-resilience-with-forced-losses.fr.md) : **Mesurer la résilience
  d'une flotte avec des pertes forcées** : des drones perdus exprès, comparés au run jumeau sans
  perte (proposée).
- [ADR-0028](docs/adr/0028-one-random-generator-per-drone.fr.md) : **Donner à chaque drone ses
  propres générateurs aléatoires** : perdre un drone ne change pas les tirages des autres
  (proposée).
- [ADR-0029](docs/adr/0029-recover-drones-on-their-planned-station.fr.md) : **Récupérer chaque drone
  au poste que le plan lui réserve** : une flotte qui tient est toujours récupérée avant le temps
  limite (proposée).

### Configuration

Tous les paramètres sont lus **une seule fois au démarrage**, dans cet ordre :
**variable d'environnement → `application.properties` → valeur par défaut**.

```bash
# exemples
SWARM_PORT=50052 mvn -pl swarm-server exec:java -Dexec.mainClass="…server.SwarmServer"
SWARM_SEED=12345 SWARM_DRONE_COUNT=40 mvn -pl swarm-server exec:java -Dexec.mainClass="…"
```

| Variable | Propriété | Défaut | Rôle |
|----------|-----------|--------|------|
| `SWARM_PORT` | `swarm.port` | `50051` | Port d'écoute gRPC |
| `SWARM_DRONE_COUNT` | `swarm.drone-count` | `20` | Nombre de drones `demo-side-scan-drone` dans l'essaim, si `SWARM_FLEET` n'est pas donné |
| `SWARM_FLEET` | `swarm.fleet` | (vide) | Modèles de drones et leur nombre, par exemple `demo-side-scan-drone:6,demo-hovering-drone:4` |
| `SWARM_DRONE_CATALOG` | `swarm.drone-catalog` | `classpath:drone-catalog.json` | Le [catalogue de drones](docs/drone-catalog.fr.md), le même pour la démo en direct et le scoring : un chemin de fichier, ou `classpath:` pour un fichier du jar |
| `SWARM_DEMO_SEARCH_AREA_WIDTH` | `swarm.demo.search-area.width` | `100` | Démo en direct : taille de la zone de recherche vers l'Est (m) |
| `SWARM_DEMO_SEARCH_AREA_LENGTH` | `swarm.demo.search-area.length` | `50` | Démo en direct : taille de la zone de recherche vers le Nord (m) |
| `SWARM_DEMO_SEABED_DEPTH` | `swarm.demo.seabed.depth` | `100` | Démo en direct : profondeur du fond plat (m) |
| `SWARM_SEED` | `swarm.seed` | `42` | Graine aléatoire (`random` en tire une et l'écrit dans les logs) |
| `SWARM_PREDATOR_SPEED` | `swarm.predator.speed` | `3.0` | Vitesse du prédateur (m/s), plus lent que les drones |
| `SWARM_PREDATOR_EAT_RADIUS` | `swarm.predator.eat-radius` | `1.5` | Distance à laquelle le prédateur attrape un drone (m) |
| `SWARM_PREDATOR_ENABLED` | `swarm.predator.enabled` | `true` | Affiche le prédateur de la démo en direct (`false` pour le cacher) |
| `SWARM_LOSS_RISK_LEVEL` | `swarm.loss-risk.level` | `none` | [Risque de perte](docs/loss-risk-research.fr.md) : `none`, `low`, `medium`, `high`, `extreme` (0 %, 0,2 %, 2 %, 5 %, 15 % pour 24 h de plongée). Un drone perdu ne revient pas. Démo en direct seulement : un scoring lit `lossRisk` dans le fichier de mission |
| `SWARM_BOIDS_*` | `swarm.boids.*` | (par règle) | Poids et rayons des règles Boids |
| `SWARM_DIAG_*` | `swarm.diag.*` | (par seuil) | Seuils des diagnostics |

La liste complète, avec les valeurs par défaut, est commentée dans
[`swarm-server/src/main/resources/application.properties`](swarm-server/src/main/resources/application.properties).

Les anciennes clés `SWARM_WORLD_*` / `swarm.world.*` ont été renommées : si l'une d'elles est
encore là, le serveur refuse de démarrer et donne le nouveau nom. Une clé `swarm.*` ou une
variable `SWARM_*` inconnue donne un avertissement au démarrage de la démo, du scoring et de
l'optimiseur, avec la clé connue la plus proche quand cela ressemble à une faute de frappe.

### Scoring et optimiseur

Le scoring note une configuration de flotte ; l'optimiseur note toutes les configurations d'un plan
et en propose trois. Les deux lisent un fichier de mission et un plan d'évaluation, en JSON :

```bash
SWARM_MISSION_FILE=examples/mission.json SWARM_EVALUATION_PLAN_FILE=examples/evaluation-plan.json mvn -pl swarm-server exec:java -Dexec.mainClass="fr.gakkel.swarmsimulator.swarmserver.scoring.OptimizerCommand"
```

Les champs des deux fichiers, la lecture d'un score, la vérification rapide et le test de
résilience : [`docs/scoring.fr.md`](docs/scoring.fr.md).

### Organisation du dépôt

| Chemin           | Rôle                                                          |
|------------------|---------------------------------------------------------------|
| `contracts/`     | Fichiers `.proto` + stubs Java générés (package `gakkel.swarm.v1`) |
| `swarm-server/`  | Serveur gRPC, modèle métier, moteur de simulation, scoring et optimiseur, tests unitaires |
| `tests/`         | Tests de bout en bout : le vrai serveur et un vrai client gRPC |
| `unity-client/`  | Projet Unity 6 (6000.4.6f1) / URP : vue 3D                   |
| `docs/`          | Produit, architecture, ADR, notes détaillées, dette technique |

### Stack

- **Backend** : Java 21, Maven 3.9+, grpc-java, protobuf, SLF4J + Logback.
- **Vue** : Unity 6 (6000.4.6f1, URP), client gRPC C#.
- **Tests** : JUnit 5, Mockito, AssertJ (environ 1 300 tests unitaires et 3 tests de bout en bout dans `tests/`, lancés par la CI
  à chaque push).

### Tests

```bash
# tests unitaires
mvn -pl swarm-server test

# build complet (compilation + tests, tous les modules)
mvn verify
```

### Pour aller plus loin

- [`docs/produit/project-write-up.fr.md`](docs/produit/project-write-up.fr.md) : une page sur l'étape 2 : le problème, les choix, les chiffres.
- [`docs/scoring.fr.md`](docs/scoring.fr.md) : noter une flotte, trouver la meilleure, tester sa résilience.
- [`docs/produit/persona-operateur.fr.md`](docs/produit/persona-operateur.fr.md) : le persona de l'opérateur.
- [`docs/produit/glossaire.fr.md`](docs/produit/glossaire.fr.md) : le glossaire (les mots du projet).
- [`docs/architecture.fr.md`](docs/architecture.fr.md) : flux backend ↔ Unity, threads,
  changement de repère.
- [`docs/01-boids-rules.fr.md`](docs/01-boids-rules.fr.md) : les règles Boids.
- [`docs/02-grpc-contract.fr.md`](docs/02-grpc-contract.fr.md) : référence du protocole.
- [`docs/03-unity-integration.fr.md`](docs/03-unity-integration.fr.md) : pont gRPC
  thread-safe dans Unity, caméras et touches.
- [`docs/04-seabed-bathymetry.fr.md`](docs/04-seabed-bathymetry.fr.md) : le vrai fond marin et ses données.
- [`docs/tech-debt/`](docs/tech-debt/) : instantanés de dette technique.
- [`CONTRIBUTING.fr.md`](CONTRIBUTING.fr.md) : comment contribuer.

---

## Crédits

- Craig W. Reynolds : *Flocks, Herds, and Schools: A Distributed Behavioral Model* (1987).
- Bathymétrie du fond marin : IBCAO 5.2 (Jakobsson et al., 2024, [doi:10.1038/s41597-024-04278-w](https://doi.org/10.1038/s41597-024-04278-w)),
  incluse dans GEBCO Compilation Group (2026) GEBCO 2026 Grid
  (doi : [10.5285/4f68d5c7-45eb-f999e063-7086abc036fa](https://doi.org/10.5285/4f68d5c7-45eb-f999e063-7086abc036fa)),
  domaine public. Pas pour la navigation. Détails : [`docs/04-seabed-bathymetry.fr.md`](docs/04-seabed-bathymetry.fr.md).

## Licence

[PolyForm Noncommercial 1.0.0](https://polyformproject.org/licenses/noncommercial/1.0.0) : voir [`LICENSE`](LICENSE).
Copyright (c) 2026 Bourse Alexandre.

Vous pouvez utiliser, copier et modifier ce projet pour tout usage **non commercial**
(usage personnel, étude, recherche, enseignement, évaluation). Tout usage commercial
nécessite l'autorisation écrite préalable de l'auteur.

Les versions publiées avant ce changement restent disponibles sous licence MIT.
