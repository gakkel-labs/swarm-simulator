# Scoring et optimiseur

> English version: [`scoring.md`](scoring.md)

Comment noter une configuration de flotte, trouver la meilleure, vérifier vite que rien n'est
cassé, et tester ce qui se passe quand des drones sont perdus. Les commandes se lancent depuis la
racine du dépôt, après `mvn install -DskipTests` (voir [Essayer](../README.fr.md#essayer)).

## Noter une configuration de flotte (scoring)

Une **simulation**, c'est un passage du moteur, avec une graine. Un **scoring** lance plusieurs
simulations d'une même configuration de flotte sur une même mission, côte à côte et sans
affichage. Chaque simulation joue un **scénario** : l'épave à un autre endroit à chaque fois, ou
pas d'épave. Les scénarios viennent de la mission et de la graine : toutes les flottes sont notées
sur les mêmes. Chaque simulation a un **profil** : `demo` pour la démo en direct
(pas de 1/30 s, temps réel, Unity) et `scoring` (pas de 1 s, aussi vite que possible). Le moteur
et ses règles sont les mêmes dans les deux cas
([ADR-0011](adr/0011-model-assumptions-and-scale.fr.md)).

```bash
SWARM_MISSION_FILE=examples/mission.json SWARM_EVALUATION_PLAN_FILE=examples/scoring-plan.json mvn -pl swarm-server exec:java -Dexec.mainClass="fr.gakkel.swarmsimulator.swarmserver.scoring.ScoringCommand"
```

**Le fichier de mission.** La mission (le problème à résoudre) est dans un fichier JSON, à part de
ce qu'on essaie (le plan d'évaluation, plus bas) et des réglages du serveur
([ADR-0022](adr/0022-mission-file-and-evaluation-plan.fr.md)). Le même fichier sert au
scoring et à l'optimiseur. Copie [`examples/mission.json`](../examples/mission.json) et change ses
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
| `lossRisk` | `none` | Le risque de perdre un drone : `none`, `low`, `medium`, `high` ou `extreme` ([ADR-0012](adr/0012-loss-risk-replaces-the-predator.fr.md)) |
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
([ADR-0022](adr/0022-mission-file-and-evaluation-plan.fr.md)). Le scoring et l'optimiseur
lisent le même genre de fichier. Un scoring demande un plan d'**une seule** configuration de
flotte : un porte-drones, une flotte, une version d'un mode de recherche. L'optimiseur essaie toutes
les configurations du plan. Exemple pour un scoring,
[`examples/scoring-plan.json`](../examples/scoring-plan.json) :

```json
{
  "fleets": [
    { "groups": [ { "droneCarrier": "swarm-carrier", "drones": { "side-scan-drone": 10 } } ] }
  ],
  "searchPatterns": {
    "boids": [ { "name": "complet" } ]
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
| `forcedLosses` | voir plus bas | Pour le test de résilience seulement : `minDrones`, `maxDrones`, `profiles`, `scenarioCount` ([Test de résilience](#test-de-résilience-drones-perdus-exprès), [ADR-0027](adr/0027-fleet-resilience-with-forced-losses.fr.md)) |

Chaque mode de recherche est une liste de **versions**, et chaque version est essayée telle quelle,
sans croisement : trois versions de Boids donnent trois configurations par flotte. Une version peut
avoir un `name`, affiché dans les résultats. Un réglage absent garde sa valeur par défaut.

| Mode | Champs d'une version | Sens |
|------|----------------------|------|
| `boids` | `separationWeight`, `alignmentWeight`, `cohesionWeight`, `wanderWeight`, `boundaryRepulsionWeight`, `obstacleAvoidanceWeight` (poids, au moins 0) ; `boundaryRepulsionRadiusMeters`, `obstacleAvoidanceRadiusMeters` (m, au-dessus de 0) | Boids ; un champ absent garde le Boids complet du code (séparation 3, alignement 1,5, cohésion 1,5), et non les poids de la démo dans `application.properties` ([ADR-0024](adr/0024-graded-separation-and-three-boids-settings.fr.md)). Les rayons de séparation, d'alignement et de cohésion n'y sont pas : ils viennent du catalogue de drones ([règles de Boids](01-boids-rules.fr.md)) |
| `lawnmower` | `lineSpacingMeters`, `lineDirection` | La tondeuse, en lignes parallèles ([ADR-0017](adr/0017-lawnmower-lines-in-pairs.fr.md)) : `[35, 85]` donne des paires (35 m dans une paire, 85 m entre deux paires), `[46]` des lignes régulières ; sans ce champ, les écarts qui vont aux sonars de chaque flotte. `lineDirection` : `"southNorth"` ou `"westEast"` ; sans ce champ, la direction où le drone le plus chargé a le moins de chemin ([ADR-0025](adr/0025-lawnmower-line-direction.fr.md)) |
| `lawnmowerSpread` | `lineSpacingMeters`, `lineDirection` | Les mêmes lignes, en bandes qui s'écartent quand un drone manque ([ADR-0019](adr/0019-spread-lawnmower-and-drone-messages.fr.md)). `lineDirection` comme pour `lawnmower`, avec le même choix par défaut ([ADR-0026](adr/0026-spread-lawnmower-line-direction.fr.md)) |
| `antColony` | `markHalfLifeHours` | Colonie de fourmis : chaque drone évite les endroits qu'il croit déjà fouillés ([ADR-0020](adr/0020-ant-colony-one-map-per-drone.fr.md)). Les marques « fouillé » baissent de moitié en ce nombre d'heures ; sans ce champ, elles ne s'effacent pas (une épave ne bouge pas) |
| `antColonyBoids` | les champs de `boids`, `markWeight` (défaut `2`, au moins 0), `markHalfLifeHours` | Colonie de fourmis + Boids : les drones volent en Boids et les marques les poussent vers les endroits pas encore fouillés ([ADR-0021](adr/0021-ant-colony-boids-marks-as-a-force.fr.md)) ; `markWeight` à `0` donne Boids seul |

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
avant le temps limite ([ADR-0014](adr/0014-drop-dive-ascent-and-recovery.fr.md)). Une
simulation s'arrête quand l'épave est détectée, quand la couverture d'arrêt est atteinte
([ADR-0015](adr/0015-coverage-and-end-of-the-search.fr.md)) ou quand tous les drones sont
revenus. Elle donne l'heure de détection, la couverture, les drones mis à l'eau et leurs heures
dans l'eau, et la fin de mission estimée, après la dernière récupération. Une flotte qui
ne tient pas dans le temps limite est signalée « impossible ».

La commande finit par le **score**, la probabilité de réussite de la mission. Pour la mission
ci-dessus :

```
mission success probability 16.7 % (50/300 scenarios, margin of error: 12.9 to 21.3 %)
| wreck found 50/240 | no wreck: coverage threshold reached 0/60, mean coverage 21.0 %
| estimated time 12.0 h (mean 8.2 h) | drones lost 0.00 | drones launched 10.0 | 91.3 h in the water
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
Swarm behaviour - 300 simulations | closest neighbour 59.7 m
| near-collisions 0.2 per simulation, 0.00 per drone-hour | spread 73.5 m | overlap 73.2 %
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
drones du Boids complet forment un banc serré : environ 60 m entre deux drones, moins que leur
fauchée de 100 m, si bien que près des trois quarts du fond fouillé l'est plus d'une fois. C'est ce
qui explique le score bas. La version « dispersion » de Boids (sans cohésion) écarte les drones et
cherche mieux ([ADR-0024](adr/0024-graded-separation-and-three-boids-settings.fr.md)).

## Trouver la meilleure flotte (optimiseur)

L'**optimiseur** essaie beaucoup de configurations de flotte sur la même mission et en propose
trois ([ADR-0018](adr/0018-fleet-optimizer-first-version.fr.md)). Il lit le même fichier de
mission et un plan d'évaluation (voir plus haut) : il essaie chaque flotte, sur son porte-drones,
avec chaque version de chaque mode de recherche. L'exemple
[`examples/evaluation-plan.json`](../examples/evaluation-plan.json) compare deux porte-drones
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
plus sûre des flottes essayées. Pour la mission ci-dessus (environ 13 minutes sur 12 cœurs) :

```
Safest fleet - 30 x side-scan-drone on large-swarm-carrier, lawnmower, lines every 35 m "seen twice" - mission success probability 93.0 % ... estimated time 12.0 h ... 160.7 h in the water
Fastest fleet - 30 x side-scan-drone on large-swarm-carrier, lawnmower, lines in pairs 35 / 85 m "fitted to the sonars" - mission success probability 81.7 % ... estimated time 11.7 h ... 135.1 h in the water
  | against the safest fleet: better on 9 scenarios, worse on 43: a real difference
Most economical fleet - (the same as the fastest)
```

Ici, une même flotte est la plus rapide et la plus économe. Seules les flottes de 30 et 40 drones en
tondeuse atteignent le seuil de 80 % : sur 7 × 7 km, 20 drones n'ont pas le temps de couvrir toute
la zone de recherche en 12 h.

À propos de la graine : la même graine donne le même résultat, au bit près. Le moteur suit une
horloge de simulation, jamais l'horloge de l'ordinateur, et un test automatique garde cette règle
([ADR-0010](adr/0010-sorted-drone-list.fr.md)).

## Vérification rapide (plan smoke)

Le plan d'évaluation complet prend plusieurs minutes. Pour vérifier en quelques secondes qu'un
changement n'a rien cassé, lancez le **plan smoke** : une petite flotte (5 drones à sonar latéral
sur `swarm-carrier`), chaque mode de recherche une fois avec ses réglages par défaut, 5 simulations
chacun, sur une mission de 2 × 2 km
([`examples/smoke-mission.json`](../examples/smoke-mission.json),
[`examples/smoke-plan.json`](../examples/smoke-plan.json)) : 25 simulations.

```bash
SWARM_MISSION_FILE=examples/smoke-mission.json SWARM_EVALUATION_PLAN_FILE=examples/smoke-plan.json mvn -pl swarm-server exec:java -Dexec.mainClass="fr.gakkel.swarmsimulator.swarmserver.scoring.OptimizerCommand"
```

Rien n'est cassé quand la commande écrit `5 fleet configurations x 5 simulations = 25
simulations`, puis une ligne par mode de recherche, et se termine sans erreur. Ses chiffres ne
sont pas un résultat : 5 simulations sont trop peu pour noter une flotte, et
l'alerte « aucune flotte n'atteint le seuil de réussite » est normale ici. La même vérification
tourne dans `mvn verify` (`SmokePlanTest`) : chaque mode de recherche doit faire ses 5 simulations
et couvrir une partie du fond.

## Test de résilience (drones perdus exprès)

Comment une configuration de flotte tient-elle quand elle perd des drones (#234,
[ADR-0027](adr/0027-fleet-resilience-with-forced-losses.fr.md)) ? La commande
`ResilienceCommand` lit les mêmes fichiers de mission et de plan que l'optimiseur et teste chaque
configuration du plan. Chaque scénario tourne une fois **sans perte**, puis une fois par **cas de
perte**, avec la même graine : son **jumeau**. Les pertes tombent dans le temps de mission du run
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
