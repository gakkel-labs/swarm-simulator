# Gakkel : simulateur d'essaim

> Un système de mission pour drones, qui commence par la recherche d'une épave.
> Ce dépôt contient le backend de simulation (Java) et la vue 3D (Unity).

[![CI](https://github.com/gakkel-labs/swarm-simulator/actions/workflows/ci.yml/badge.svg)](https://github.com/gakkel-labs/swarm-simulator/actions)
[![License: PolyForm Noncommercial 1.0.0](https://img.shields.io/badge/License-PolyForm%20Noncommercial%201.0.0-blue.svg)](LICENSE)
[![Java](https://img.shields.io/badge/Java-21-orange.svg)](https://openjdk.org/projects/jdk/21/)

> English version: [`README.md`](README.md)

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

L'étape 1 (une belle scène Unity) est terminée. Aujourd'hui le dépôt contient **seulement la partie essaim** :

- Un **backend Java** simule un essaim de 20 drones en 3D. Les drones se déplacent en
  groupe (règles Boids de Reynolds), évitent des obstacles, restent dans la zone de
  recherche et fuient un prédateur qui les chasse.
- Une **vue Unity** se connecte au backend et affiche l'essaim en direct, au-dessus d'un
  vrai fond marin (bathymétrie de la dorsale de Gakkel). La **vue détaillée** montre des
  modèles 3D (drones, un requin pour le prédateur, une épave, des cheminées hydrothermales) ;
  la **vue simple** (touche V) montre des formes simples. Trois caméras : vue d'ensemble,
  suivi d'un drone, caméra libre.
- Dans la vue, un **clic gauche place une cible** (l'« épave »). Le premier drone qui
  passe à moins de 10 m la détecte : le drone clignote et l'écran affiche quel drone l'a
  trouvée et au bout de combien de secondes.

Ce qui **n'existe pas** encore :

- Pas de porte-drones ni de drones spécialisés (les types sont réservés dans le code et
  le protocole, mais n'ont aucun comportement).
- Les drones ne cherchent pas exprès : ils volent en groupe, et la détection arrive
  quand l'un d'eux passe près de la cible.
- Pas de préparation de mission ni de poste de contrôle : l'optimiseur n'est qu'une ligne de commande.

## Le cœur de l'essaim : Boids

Le projet est parti de l'algorithme **Boids**, inventé par Craig Reynolds en 1986 pour
animer des vols d'oiseaux. Il n'y a **pas de chef** : chaque drone regarde seulement ses
voisins proches et suit trois règles simples.

- **Séparation :** ne pas trop s'approcher de ses voisins.
- **Alignement :** aller dans la même direction que ses voisins.
- **Cohésion :** rester près du groupe.

De ces règles locales naît un comportement de groupe. C'est bien adapté à un essaim de
drones : pas de cerveau central, donc perdre un drone n'arrête pas les autres, et
l'essaim reste groupé sans communication lourde. Gakkel ajoute quelques règles :
éviter les obstacles, rester dans la zone de recherche, fuir un prédateur, et un peu
d'errance aléatoire (désactivée par défaut).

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
mvn -pl swarm-server -am package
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
- [ADR-0022](docs/adr/0022-mission-file-and-evaluation-plan.fr.md) : **Séparer la mission, le plan
  d'évaluation et les réglages du serveur** : la mission dans un fichier JSON vérifié en entier
  avant toute simulation, les flottes à essayer dans un plan d'évaluation (#239), une seule source
  pour chaque valeur (proposée).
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

### Configuration

Tous les paramètres sont lus **une seule fois au démarrage**, dans cet ordre :
**variable d'environnement → `application.properties` → valeur par défaut**.

```bash
# exemples
SWARM_PORT=50052 mvn -pl swarm-server exec:java -Dexec.mainClass="…server.SwarmServer"
SWARM_SEED=12345 SWARM_AGENT_COUNT=40 mvn -pl swarm-server exec:java -Dexec.mainClass="…"
```

| Variable | Propriété | Défaut | Rôle |
|----------|-----------|--------|------|
| `SWARM_PORT` | `swarm.port` | `50051` | Port d'écoute gRPC |
| `SWARM_AGENT_COUNT` | `swarm.agent-count` | `20` | Nombre de drones `demo-side-scan-drone` dans l'essaim, si `SWARM_FLEET` n'est pas donné |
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

### Noter une configuration de flotte (scoring)

Une **simulation**, c'est un passage du moteur, avec une graine. Un **scoring** lance plusieurs
simulations d'une même configuration de flotte sur une même mission, côte à côte et sans
affichage. Chaque simulation joue un **scénario** : l'épave à un autre endroit à chaque fois, ou
pas d'épave. Les scénarios viennent de la mission et de la graine : toutes les flottes sont notées
sur les mêmes. Chaque simulation a un **profil** : `demo` pour la démo en direct
(pas de 1/30 s, temps réel, Unity) et `scoring` (pas de 1 s, aussi vite que possible). Le moteur
et ses règles sont les mêmes dans les deux cas
([ADR-0011](docs/adr/0011-model-assumptions-and-scale.fr.md)).

```bash
SWARM_MISSION_FILE=examples/mission.json SWARM_EVALUATION_PLAN_FILE=examples/scoring-plan.json mvn -pl swarm-server exec:java -Dexec.mainClass="fr.gakkel.swarmsimulator.swarmserver.scoring.ScoringCommand"
```

**Le fichier de mission.** La mission (le problème à résoudre) est dans un fichier JSON, à part de
ce qu'on essaie (le plan d'évaluation, plus bas) et des réglages du serveur
([ADR-0022](docs/adr/0022-mission-file-and-evaluation-plan.fr.md)). Le même fichier sert au
scoring et à l'optimiseur. Copie [`examples/mission.json`](examples/mission.json) et change ses
valeurs :

```json
{
  "searchArea": { "widthMeters": 7000, "lengthMeters": 7000 },
  "seabedDepthMeters": 1000,
  "dropPoint": { "eastMeters": 3500, "northMeters": 3500 },
  "limitTimeHours": 12,
  "lossRisk": "none",
  "coverageThresholdPercent": 95,
  "stopCoveragePercent": 99,
  "noWreckSharePercent": 20
}
```

| Champ | Défaut | Sens |
|-------|--------|------|
| `searchArea.widthMeters` | **obligatoire** | Taille de la zone de recherche vers l'Est (m), au-dessus de 0 |
| `searchArea.lengthMeters` | **obligatoire** | Taille de la zone de recherche vers le Nord (m), au-dessus de 0 ; 10 000 km² au plus en tout |
| `seabedDepthMeters` | **obligatoire** | Profondeur du fond plat (m), au-dessus de 0 |
| `dropPoint.eastMeters`, `dropPoint.northMeters` | **obligatoire** | Où le porte-drones dépose l'essaim, en mètres depuis le coin sud-ouest, dans la zone de recherche |
| `limitTimeHours` | **obligatoire** | Durée maximale de toute la mission, du premier lancement à la dernière récupération (h), de 1 s à un an |
| `lossRisk` | `none` | Le risque de perdre un drone : `none`, `low`, `medium`, `high` ou `extreme` ([ADR-0012](docs/adr/0012-loss-risk-replaces-the-predator.fr.md)) |
| `coverageThresholdPercent` | `95` | Part de la zone de recherche à couvrir avant de dire que l'épave n'y est pas (au-dessus de 0, jusqu'à 100 ; au-dessus de 99, régler aussi la couverture d'arrêt) |
| `stopCoveragePercent` | `99` | Couverture où la recherche s'arrête, du seuil de couverture jusqu'à 100 |
| `noWreckSharePercent` | `20` | Part des scénarios sans épave dans la zone de recherche, de 0 à moins de 100 : à quel point tu doutes qu'elle y soit |

Les champs obligatoires n'ont **pas de valeur par défaut** : un score calculé sur des valeurs que
personne n'a choisies serait trompeur. Un champ facultatif absent prend sa valeur par défaut,
écrite dans les logs. Tout le fichier est vérifié **avant la moindre simulation** : s'il est faux,
rien ne tourne, la commande s'arrête avec le code de sortie 2 et liste **toutes** les erreurs
d'un coup, chacune avec le champ, la valeur fausse et ce qui est attendu :

```
Nothing was simulated: examples/mission.json has 2 errors:
  - coverageThresholdPercent: 950 is not valid, expected a percentage above 0 and up to 100
  - limitTimeHour: is not a field of the mission file, did you mean limitTimeHours?
```

Un champ inconnu (une faute de frappe) est refusé aussi. Les anciennes clés de mission
(`SWARM_SCORING_SEARCH_AREA_WIDTH`, `swarm.scoring.limit-time-hours`…) sont refusées, avec le champ
qui les remplace.

**Le plan d'évaluation.** Ce qu'on essaie et comment on le note sont dans un deuxième fichier JSON,
donné avec `SWARM_EVALUATION_PLAN_FILE`
([ADR-0022](docs/adr/0022-mission-file-and-evaluation-plan.fr.md)). Le scoring et l'optimiseur
lisent le même genre de fichier. Un scoring demande un plan d'**une seule** configuration de
flotte : un porte-drones, une flotte, une version d'un mode de recherche. L'optimiseur essaie toutes
les configurations du plan. Exemple pour un scoring,
[`examples/scoring-plan.json`](examples/scoring-plan.json) :

```json
{
  "fleets": [
    { "groups": [ { "droneCarrier": "swarm-carrier", "drones": { "side-scan-drone": 10 } } ] }
  ],
  "searchPatterns": {
    "boids": [ { "name": "default" } ]
  },
  "simulationCount": 300,
  "seed": 42
}
```

| Champ | Défaut | Sens |
|-------|--------|------|
| `fleets` | **obligatoire** | Les flottes à essayer. Chaque flotte est écrite en entier, avec ses `groups` |
| `fleets[].groups` | **obligatoire** | Les groupes de la flotte : aujourd'hui **un seul** groupe, un porte-drones et ses drones. Une flotte de plusieurs porte-drones, ou de drones mis à l'eau depuis le navire, gardera ce format (#243) |
| `fleets[].groups[].droneCarrier` | **obligatoire** | Le porte-drones, par son nom dans le catalogue de drones, par exemple `swarm-carrier` |
| `fleets[].groups[].drones` | **obligatoire** | Pour chaque modèle de drone, le nombre de drones, par exemple `{ "side-scan-drone": 8, "hovering-drone": 2 }`. Le porte-drones doit tous les emporter |
| `searchPatterns` | **obligatoire** | Les modes de recherche à essayer, chacun avec la liste de ses versions (tableau suivant). Seuls les modes écrits sont essayés |
| `simulationCount` | `300` | Nombre de simulations de chaque configuration, une par scénario ; plus il y en a, plus la marge d'erreur est étroite |
| `seed` | `42` | La graine des scénarios : la même graine redonne les mêmes scénarios |
| `successThresholdPercent` | `80` | Pour l'optimiseur : la plus petite probabilité de réussite acceptée, les flottes en dessous ne sont pas proposées |
| `safeDistanceMeters` | `10` | Pour le comportement de l'essaim : deux drones de détection plus proches que cette distance font une quasi-collision. La même pour toutes les flottes du plan, pour comparer leurs essaims à égalité. 10 m est notre propre choix : quelques longueurs de drone, bien moins que la fauchée qui écarte deux drones Boids (100 m pour le drone à sonar latéral). Nous n'avons trouvé aucun chiffre public pour les drones sous-marins |
| `forcedLosses` | voir plus bas | Pour le test de résilience seulement : `minDrones`, `maxDrones`, `profiles`, `scenarioCount` ([Test de résilience](#test-de-résilience-drones-perdus-exprès), [ADR-0027](docs/adr/0027-fleet-resilience-with-forced-losses.fr.md)) |

Chaque mode de recherche est une liste de **versions**, et chaque version est essayée telle quelle,
sans croisement : trois versions de Boids donnent trois configurations par flotte. Une version peut
avoir un `name`, affiché dans les résultats. Un réglage absent garde sa valeur par défaut.

| Mode | Champs d'une version | Sens |
|------|----------------------|------|
| `boids` | `separationWeight`, `alignmentWeight`, `cohesionWeight`, `wanderWeight`, `boundaryRepulsionWeight`, `obstacleAvoidanceWeight` (poids, au moins 0) ; `boundaryRepulsionRadiusMeters`, `obstacleAvoidanceRadiusMeters` (m, au-dessus de 0) | Boids ; un champ absent garde le Boids complet du code (séparation 3, alignement 1,5, cohésion 1,5), et non les poids de la démo dans `application.properties` ([ADR-0024](docs/adr/0024-graded-separation-and-three-boids-settings.fr.md)). Les rayons de séparation, d'alignement et de cohésion n'y sont pas : ils viennent du catalogue de drones ([règles de Boids](docs/01-boids-rules.fr.md)) |
| `lawnmower` | `lineSpacingMeters`, `lineDirection` | La tondeuse, en lignes parallèles ([ADR-0017](docs/adr/0017-lawnmower-lines-in-pairs.fr.md)) : `[35, 85]` donne des paires (35 m dans une paire, 85 m entre deux paires), `[46]` des lignes régulières ; sans ce champ, les écarts qui vont aux sonars de chaque flotte. `lineDirection` : `"southNorth"` ou `"westEast"` ; sans ce champ, la direction où le drone le plus chargé a le moins de chemin ([ADR-0025](docs/adr/0025-lawnmower-line-direction.fr.md)) |
| `lawnmowerSpread` | `lineSpacingMeters`, `lineDirection` | Les mêmes lignes, en bandes qui s'écartent quand un drone manque ([ADR-0019](docs/adr/0019-spread-lawnmower-and-drone-messages.fr.md)). `lineDirection` comme pour `lawnmower`, avec le même choix par défaut ([ADR-0026](docs/adr/0026-spread-lawnmower-line-direction.fr.md)) |
| `antColony` | `markHalfLifeHours` | Colonie de fourmis : chaque drone évite les endroits qu'il croit déjà fouillés ([ADR-0020](docs/adr/0020-ant-colony-one-map-per-drone.fr.md)). Les marques « fouillé » baissent de moitié en ce nombre d'heures ; sans ce champ, elles ne s'effacent pas (une épave ne bouge pas) |
| `antColonyBoids` | les champs de `boids`, `markWeight` (défaut `2`, au moins 0), `markHalfLifeHours` | Colonie de fourmis + Boids : les drones volent en Boids et les marques les poussent vers les endroits pas encore fouillés ([ADR-0021](docs/adr/0021-ant-colony-boids-marks-as-a-force.fr.md)) ; `markWeight` à `0` donne Boids seul |

Le plan est vérifié en entier avec le fichier de mission, **avant la moindre simulation** : les
erreurs des deux fichiers sont listées ensemble, avec le code de sortie 2. Les porte-drones et les
modèles de drones sont cherchés dans le catalogue dans la même liste. Un modèle de la démo
(`demo-…`), une flotte trop grande pour son porte-drones, une flotte ou une version écrite deux
fois sont refusés :

```
Nothing was simulated: examples/evaluation-plan.json has 2 errors:
  - fleets[1].groups[0]: has 25 drones, but swarm-carrier carries 20
  - searchPatterns.boids[0].cohesionWeigth: is not a field of the evaluation plan file, did you mean cohesionWeight?
```

Un plan de plusieurs configurations donné au scoring est refusé, avec chaque liste à raccourcir.
Les anciennes clés du scoring et de l'optimiseur (`SWARM_SCORING_FLEET`,
`swarm.optimizer.drone-counts`…) sont refusées, avec le champ du plan qui les remplace. La graine
(`SWARM_SEED`), les poids Boids (`SWARM_BOIDS_*`) et le risque de perte (`SWARM_LOSS_RISK_LEVEL`)
restent des réglages de la démo en direct : une évaluation ne les lit pas, et le dit dans un
avertissement.

Dans chaque simulation, le porte-drones met les drones à l'eau un par un au point de dépôt ; ils
plongent, cherchent, puis remontent à temps pour garder leur réserve d'énergie et être récupérés
avant le temps limite ([ADR-0014](docs/adr/0014-drop-dive-ascent-and-recovery.fr.md)). Une
simulation s'arrête quand l'épave est détectée, quand la couverture d'arrêt est atteinte
([ADR-0015](docs/adr/0015-coverage-and-end-of-the-search.fr.md)) ou quand tous les drones sont
revenus. Elle donne l'heure de détection, la couverture, les drones mis à l'eau et leurs heures
dans l'eau, et la fin de mission estimée, après la dernière récupération. Une flotte qui
ne tient pas dans le temps limite est signalée « impossible ».

La commande finit par le **score**, la probabilité de réussite de la mission. Pour la mission
ci-dessus :

```
mission success probability 34.3 % (103/300 scenarios, margin of error: 29.2 to 39.9 %)
| wreck found 103/240 | no wreck: coverage threshold reached 0/60, mean coverage 52.1 %
| estimated time 12.0 h (mean 7.9 h) | drones lost 0.00 | drones launched 10.0 | 80.8 h in the water
```

- Un scénario est réussi quand l'épave est détectée, ou quand il n'y en a pas et que la couverture
  atteint son seuil. Le dernier drone doit être récupéré avant le temps limite.
- Les deux valeurs après le score sont sa marge d'erreur : 300 scénarios ne donnent pas une
  probabilité exacte. La vraie se trouve entre les deux, 95 fois sur 100.
- Le temps estimé est celui sous lequel 9 réussites sur 10 se terminent. C'est le vrai retour de la
  flotte. Quand les drones cherchent au-delà du seuil de couverture, la ligne dit aussi combien
  d'heures de plus ils y ont passé, et jusqu'à quelle couverture.

Sur sa propre ligne, après le score, vient le **comportement de l'essaim** (#195). Il dit
*pourquoi* une flotte obtient son score, et ne change jamais ce score :

```
Swarm behaviour - 300 simulations | closest neighbour 90.7 m
| near-collisions 0.1 per simulation, 0.00 per drone-hour | spread 106.3 m | overlap 57.2 %
```

- **Plus proche voisin** (*closest neighbour*) : la distance moyenne entre chaque drone de
  détection et son plus proche voisin.
- **Quasi-collisions** (*near-collisions*) : combien de fois deux drones de détection sont passés
  sous la distance de sécurité (`safeDistanceMeters`). Une paire compte une fois quand elle entre
  sous cette distance, pas à chaque instant où elle reste proche. Ramené à l'heure-drone, on peut
  comparer des essaims de tailles différentes.
- **Dispersion** (*spread*) : l'éloignement des drones autour du centre de l'essaim (un
  écart-type, la même valeur que la dispersion de cohésion de la démo en direct).
- **Recouvrement** (*overlap*) : la part du fond fouillé qui l'a été plus d'une fois, sur la
  grille de la couverture. Une cellule compte à nouveau quand un autre drone la balaie, ou quand
  le même drone y revient après plus d'une minute d'absence. Une cellule qui sort un instant du
  faisceau, quand le cap oscille, reste un seul passage.

Seuls comptent les drones qui cherchent : ni les drones perdus, ni ceux qui descendent, remontent
ou attendent en surface. Les drones sont mesurés toutes les 2 s de temps simulé, pour que le
scoring reste rapide, et plus souvent quand la distance de sécurité est courte ou les drones
rapides : deux drones qui se croisent de face ne peuvent pas passer sous la distance de sécurité
entre deux mesures. Les valeurs sont calculées pour tous les modes de recherche : la tondeuse et
les fourmis seules servent de référence pour juger les versions de Boids. Dans l'exemple, les
drones Boids forment un banc serré : environ 90 m entre deux drones, la fauchée qui les écarte
(#245), si bien que plus de la moitié du fond fouillé l'est deux fois. Avant #245 ils ne se
retrouvaient jamais (1,25 km entre deux drones, 26 % de recouvrement) et la flotte obtenait
34,3 % au lieu de 18,3 % : les poids qui fouillent mieux sont laissés à l'optimiseur.

### Trouver la meilleure flotte (optimiseur)

L'**optimiseur** essaie beaucoup de configurations de flotte sur la même mission et en propose
trois ([ADR-0018](docs/adr/0018-fleet-optimizer-first-version.fr.md)). Il lit le même fichier de
mission et un plan d'évaluation (voir plus haut) : il essaie chaque flotte, sur son porte-drones,
avec chaque version de chaque mode de recherche. L'exemple
[`examples/evaluation-plan.json`](examples/evaluation-plan.json) compare deux porte-drones
(`swarm-carrier`, 20 drones, et `large-swarm-carrier`, 40 drones), deux flottes chacun, deux
versions de Boids et deux tondeuses : 4 flottes × 4 versions = 16 configurations.
Seuls les écarts écrits sont essayés : une tondeuse sans `lineSpacingMeters` prend les écarts qui
vont aux sonars de chaque flotte, rien d'autre. Pour essayer aussi les lignes régulières qui voient
le fond deux fois (35 m pour le sonar latéral, #227), écris-les dans une autre version, comme
« seen twice » dans l'exemple.

```bash
SWARM_MISSION_FILE=examples/mission.json SWARM_EVALUATION_PLAN_FILE=examples/evaluation-plan.json mvn -pl swarm-server exec:java -Dexec.mainClass="fr.gakkel.swarmsimulator.swarmserver.scoring.OptimizerCommand"
```

Avant la première simulation, la commande écrit le nombre de configurations et de simulations
(`16 fleet configurations x 300 simulations = 4800 simulations`). Au-delà de 30 000 simulations,
elle ajoute un avertissement : le calcul sera long. Elle démarre quand même ; l'opérateur peut
l'arrêter et raccourcir son plan.

Toutes les flottes sont notées sur les mêmes scénarios, et la commande écrit une ligne par
flotte, suivie de la ligne du comportement de son essaim (voir plus haut) : c'est là que deux
versions de Boids montrent en quoi leurs essaims diffèrent. Dans un terminal, une barre
de progression en dessous compte les simulations de toutes les flottes et montre la flotte en cours.
Parmi les flottes qui atteignent le seuil, elle propose **la plus sûre** (meilleure probabilité de
réussite), **la plus rapide** (temps estimé le plus court) et **la plus économe** (le moins
d'heures de drones dans l'eau). À égalité, celle qui perd le moins de drones. La plus rapide et la
plus économe sont comparées à la plus sûre, scénario par scénario, pour dire si l'écart est réel
ou peut venir de la chance. Si aucune flotte n'atteint le seuil, la commande le dit et montre la
plus sûre des flottes essayées. Pour la mission ci-dessus (20 flottes, 300 scénarios chacune,
environ 2 minutes sur 12 cœurs) :

```
Safest fleet - 20 x side-scan-drone on swarm-carrier, Boids "default" - mission success probability 94.7 % ... estimated time 12.0 h ... 81.9 h in the water
Fastest fleet - 20 x hovering-drone on swarm-carrier, lawnmower, lines every 109 m - mission success probability 90.0 % ... estimated time 5.2 h ...
  | against the safest fleet: better on 14 scenarios, worse on 28: a real difference
Most economical fleet - 10 x hovering-drone on swarm-carrier, lawnmower, lines every 109 m - mission success probability 86.7 % ... 35.8 h in the water
```

À propos de la graine : la même graine donne les mêmes positions de départ et les mêmes
tirages aléatoires. Mais la simulation tourne encore sur l'horloge réelle (par exemple
le délai de réapparition après le prédateur), donc deux exécutions peuvent diverger avec
le temps. Une horloge de simulation avec un moteur `step(dt)` est prévue avant
l'optimiseur (étape 2).

### Vérification rapide (plan smoke)

Le plan d'évaluation complet prend plusieurs minutes. Pour vérifier en quelques secondes qu'un
changement n'a rien cassé, lancez le **plan smoke** : une petite flotte (5 drones à sonar latéral
sur `swarm-carrier`), chaque mode de recherche une fois avec ses réglages par défaut, 5 simulations
chacun, sur une mission de 2 × 2 km
([`examples/smoke-mission.json`](examples/smoke-mission.json),
[`examples/smoke-plan.json`](examples/smoke-plan.json)) : 25 simulations.

```bash
SWARM_MISSION_FILE=examples/smoke-mission.json SWARM_EVALUATION_PLAN_FILE=examples/smoke-plan.json mvn -pl swarm-server exec:java -Dexec.mainClass="fr.gakkel.swarmsimulator.swarmserver.scoring.OptimizerCommand"
```

Rien n'est cassé quand la commande écrit `5 fleet configurations x 5 simulations = 25
simulations`, puis une ligne par mode de recherche, et se termine sans erreur. Ses chiffres ne
sont pas un résultat : 5 simulations sont trop peu pour noter une flotte, et
l'alerte « aucune flotte n'atteint le seuil de réussite » est normale ici. La même vérification
tourne dans `mvn verify` (`SmokePlanTest`) : chaque mode de recherche doit faire ses 5 simulations
et couvrir une partie du fond.

### Test de résilience (drones perdus exprès)

Comment une configuration de flotte tient-elle quand elle perd des drones (#234,
[ADR-0027](docs/adr/0027-fleet-resilience-with-forced-losses.fr.md)) ? La commande
`ResilienceCommand` lit les mêmes fichiers de mission et de plan que l'optimiseur et teste chaque
configuration du plan. Chaque scénario tourne une fois **sans perte**, puis une fois par **cas de
perte**, avec la même seed : son **jumeau**. Les pertes tombent dans le temps de mission du run
sans perte, et le risque de perte de la mission est mis à « aucun » pendant le test.

La partie `forcedLosses` du plan règle le test (tous les champs sont facultatifs) :

| Champ           | Par défaut   | Sens                                                                     |
|-----------------|--------------|--------------------------------------------------------------------------|
| `minDrones`     | 1            | le moins de drones perdus                                                |
| `maxDrones`     | 3            | le plus de drones perdus ; une flotte qui ne garderait aucun drone saute le cas |
| `profiles`      | `["spread"]` | quand : `start`, `middle`, `end` (un tiers de la mission) ou `spread` (une perte par tranche) |
| `scenarioCount` | 100          | les scénarios du test                                                    |

```bash
SWARM_MISSION_FILE=examples/resilience-mission.json SWARM_EVALUATION_PLAN_FILE=examples/resilience-plan.json mvn -pl swarm-server exec:java -Dexec.mainClass="fr.gakkel.swarmsimulator.swarmserver.scoring.ResilienceCommand"
```

Pour chaque cas, le rapport donne la probabilité de réussite avec sa marge d'erreur, les **succès
cassés** (scénarios qui réussissent sans perte et échouent avec), la couverture moyenne, la
**baisse par drone perdu** (en points de réussite) et une carte de la zone de recherche qui montre
où la couverture a été perdue (le nord en haut).

### Organisation du dépôt

| Chemin           | Rôle                                                          |
|------------------|---------------------------------------------------------------|
| `contracts/`     | Fichiers `.proto` + stubs Java générés (package `gakkel.swarm.v1`) |
| `swarm-server/`  | Serveur gRPC, modèle métier, boucle de simulation Boids, tests unitaires |
| `tests/`         | Module des tests d'intégration de bout en bout (vide pour l'instant) |
| `unity-client/`  | Projet Unity 6 (6000.4.6f1) / URP : vue 3D                   |
| `docs/`          | Produit, architecture, ADR, notes détaillées, dette technique |

### Stack

- **Backend** : Java 21, Maven 3.9+, grpc-java, protobuf, SLF4J + Logback.
- **Vue** : Unity 6 (6000.4.6f1, URP), client gRPC C#.
- **Tests** : JUnit 5, Mockito, AssertJ (environ 200 tests unitaires et 3 tests de bout en bout dans `tests/`, lancés par la CI
  à chaque push).

### Tests

```bash
# tests unitaires
mvn -pl swarm-server test

# build complet (compilation + tests, tous les modules)
mvn verify
```

### Pour aller plus loin

- [`docs/produit/project-write-up.fr.md`](docs/produit/project-write-up.fr.md) : une page sur l'étape 2 : le problème, les choix, les premiers chiffres.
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
