# Catalogue de drones

> Les modèles de drones qu'une flotte peut utiliser, et comment en ajouter un sans recompiler.
> English version: [`drone-catalog.md`](drone-catalog.md).

## Ce que c'est

Le **catalogue de drones** liste les modèles de drones disponibles, chacun avec sa **fiche
technique** : vitesses, virage, altitude de travail, autonomie, réserve d'énergie, temps de mise à
l'eau et de récupération, capteur de recherche, capteurs de navigation et modem acoustique. Il
liste aussi les **porte-drones**, chacun avec sa **fiche de porte-drones** : combien de drones il
transporte, et combien il en lance et en récupère en même temps
([ADR-0011](adr/0011-model-assumptions-and-scale.fr.md),
[ADR-0014](adr/0014-drop-dive-ascent-and-recovery.fr.md), [glossaire](produit/glossaire.fr.md)).

Une **configuration de flotte** choisit des modèles dans le catalogue, par leur nom, avec un
nombre pour chacun. Un essaim peut mélanger plusieurs modèles, par exemple 6 drones avec un sonar
latéral et 4 drones plus rapides.

```
drone-catalog.json ───────lu par──> JsonDroneCatalogRepository (adaptateur)
                                              │
                                              ▼
                                  DroneCatalog (domaine)
                                  nom du modèle -> DroneSpecification
                                              │  modèle inconnu => refus clair
                                              ▼
SWARM_FLEET="demo-side-scan-drone:6,demo-hovering-drone:4" ──> FleetConfiguration
                                                               [ DroneGroup(fiche, 6),
                                                                 DroneGroup(fiche, 4) ]
```

Le domaine ne connaît que l'interface `DroneCatalogRepository` (un *port*). Aujourd'hui on lit un
fichier JSON ; à l'étape 3, quand l'opérateur modifiera le catalogue depuis le poste de contrôle,
un adaptateur base de données pourra prendre sa place sans changer le domaine ni le moteur.

## Le catalogue du serveur

Le serveur a **un seul catalogue**, `swarm-server/src/main/resources/drone-catalog.json`, pour la
démo en direct et pour le scoring (#204). Un nom de modèle désigne un seul drone : les drones de la
démo en direct ont leurs propres noms, qui commencent par `demo-`.

| Modèle | Valeurs | Utilisé par |
|---|---|---|
| `side-scan-drone` | ADR-0011 et ADR-0014 : une torpille, 1,5 m/s, sonar latéral 50 m de chaque côté, 16 h, plongée 1,0 m/s, remontée 1,5 m/s | les simulations d'un scoring (profil `scoring`, #177), puis l'optimiseur |
| `hovering-drone` | #196 : un petit drone à 4 propulseurs qui tourne sur place, 1,0 m/s, sonar frontal imageur 120 m, 6 h, 1 000 m | idem |
| `demo-side-scan-drone` | la démo en direct : 5 m/s, une portée de sonar latéral de 10 m (sans nadir, une chance de détection de 1) | la démo en direct par défaut. Depuis #179, un drone de la démo doit passer à côté de l'épave, à moins de 10 m en hauteur, pour la voir |
| `demo-hovering-drone` | la démo en direct : 5 m/s, une portée de sonar frontal imageur de 10 m | la démo en direct, quand `SWARM_FLEET` le nomme |
| `swarm-carrier` (porte-drones) | 20 drones, 1 poste de mise à l'eau, 1 poste de récupération | un scoring |
| `large-swarm-carrier` (porte-drones) | 40 drones, 2 postes de mise à l'eau, 2 postes de récupération | un plan d'évaluation qui compare deux navires (#239) |

Pourquoi ne pas réduire les vrais modèles pour la démo ? La démo montre 20 drones dans une zone de
recherche de 100 x 50 m. Un vrai drone à 1,5 m/s avec un sonar de 50 m verrait toute la zone d'un
coup. Réduire les vitesses et les portées dans le profil de démo cacherait de la physique dans un
profil. Des modèles de démo avec leurs propres noms gardent le même moteur pour les deux, et disent
clairement que le drone de la démo n'est pas le drone noté. Ils sont marqués
`"demoOnly": true`, donc un scoring les refuse. Ramener la démo à l'échelle réelle
relève de l'[ADR-0011](adr/0011-model-assumptions-and-scale.fr.md).

## Choisir le catalogue et la flotte

| Variable | Propriété | Défaut |
|---|---|---|
| `SWARM_DRONE_CATALOG` | `swarm.drone-catalog` | `classpath:drone-catalog.json` |
| `SWARM_FLEET` | `swarm.fleet` | vide : `SWARM_AGENT_COUNT` drones du modèle `demo-side-scan-drone` |

- La démo en direct et le scoring lisent le catalogue donné par `SWARM_DRONE_CATALOG` : le
  changer pour l'un le change pour l'autre. L'ancienne clé `SWARM_SCORING_DRONE_CATALOG` arrête un
  scoring avec un message qui nomme la nouvelle.
- `classpath:nom.json` lit un fichier dans le jar. Toute autre valeur est un **chemin de
  fichier** : copier un catalogue, ajouter un modèle, et y faire pointer `SWARM_DRONE_CATALOG`.
  Sans recompiler. Sans `SWARM_FLEET`, la démo en direct a besoin du modèle
  `demo-side-scan-drone` dans ce catalogue ; un scoring a besoin du porte-drones qu'il nomme.
- Un scoring refuse un modèle marqué `"demoOnly": true`, et le nomme : le score d'un drone de
  démo ne dirait rien d'un vrai drone. La démo en direct peut utiliser tous les modèles.
- `SWARM_FLEET` s'écrit `modèle:nombre,modèle:nombre`, par exemple
  `demo-side-scan-drone:6,demo-hovering-drone:4`.
- Un modèle absent du catalogue arrête le démarrage avec un message clair :
  `Unknown drone model 'x'. Known models: side-scan-drone, hovering-drone, demo-side-scan-drone,
  demo-hovering-drone`.
- Une valeur fausse dans le catalogue arrête aussi le démarrage, et le message nomme le fichier,
  le modèle et le champ, par exemple
  `drone-catalog.json: drone 'fast-drone': missing number 'movement.cruiseSpeedMetersPerSecond'`.

```bash
SWARM_DRONE_CATALOG=C:/gakkel/my-drones.json SWARM_FLEET=side-scan-drone:6,fast-drone:4 \
  mvn -pl swarm-server exec:java -Dexec.mainClass="fr.gakkel.swarmsimulator.swarmserver.server.SwarmServer"
```

## Format du fichier

Les unités sont dans le nom des champs. Chaque valeur est vérifiée à la lecture du catalogue :
pas de vitesse négative ou nulle, une probabilité entre 0 et 1, un nadir plus petit que la portée
du sonar...

```json
{
  "drones": [
    {
      "model": "side-scan-drone",
      "role": "detection-drone",
      "movement": {
        "cruiseSpeedMetersPerSecond": 1.5,
        "maxTurnRateDegreesPerSecond": 10,
        "diveSpeedMetersPerSecond": 1.0,
        "ascentSpeedMetersPerSecond": 1.5,
        "workingAltitudeMeters": 15,
        "maxDepthMeters": 6000
      },
      "enduranceHours": 16,
      "energyReservePercent": 15,
      "launchTimeSeconds": 120,
      "recoveryTimeSeconds": 1200,
      "searchSensor": {
        "type": "side-scan-sonar",
        "rangePerSideMeters": 50,
        "nadirHalfWidthMeters": 15,
        "detectionProbability": 0.9,
        "fullProbabilityUntilMeters": 35,
        "falseContactsPerSquareKilometer": 0.5
      },
      "navigationSensors": {
        "altimeterMaxRangeMeters": 200,
        "forwardSonar": { "rangeMeters": 100, "fieldOfViewDegrees": 120 }
      },
      "acousticModem": {
        "rangeMeters": 1000,
        "messagePeriodSeconds": 10,
        "messageLossRate": 0.15
      }
    }
  ],
  "droneCarriers": [
    {
      "model": "swarm-carrier",
      "capacity": 20,
      "launchStations": 1,
      "recoveryStations": 1
    }
  ]
}
```

| Champ | Sens |
|---|---|
| `model` | Le nom du modèle, unique dans le catalogue |
| `role` | Seulement `detection-drone` pour l'instant (les porte-drones ont leur propre liste ; drones spécialisés : #35) |
| `demoOnly` | Facultatif, `false` s'il est absent. `true` pour un modèle fait pour la seule démo en direct : un scoring le refuse (#204) |
| `movement.cruiseSpeedMetersPerSecond` | Vitesse pendant la recherche, aussi la vitesse max du drone |
| `movement.maxTurnRateDegreesPerSecond` | Vitesse de virage max : elle dépend du modèle (une torpille tourne lentement, un drone à 4 propulseurs presque sur place) |
| `movement.diveSpeedMetersPerSecond` | Vitesse de plongée, de la surface jusqu'à l'altitude de travail |
| `movement.ascentSpeedMetersPerSecond` | Vitesse de remontée jusqu'à la surface |
| `movement.workingAltitudeMeters` | Hauteur au-dessus du fond où le capteur de recherche marche |
| `movement.maxDepthMeters` | La profondeur max du drone |
| `enduranceHours` | L'autonomie du drone, jusqu'à batterie vide |
| `energyReservePercent` | Part de l'autonomie gardée pour la sécurité : le drone doit arriver en surface avec elle (de 0 à moins de 100) |
| `launchTimeSeconds` | Le temps que met le porte-drones pour mettre ce drone à l'eau |
| `recoveryTimeSeconds` | Le temps que met le porte-drones pour reprendre ce drone à bord, une fois en surface |
| `searchSensor.type` | `side-scan-sonar` (les champs ci-dessous) ou `forward-imaging-sonar` (voir [Sonar frontal imageur](#sonar-frontal-imageur)) |
| `searchSensor.rangePerSideMeters` | Portée d'un côté du sonar |
| `searchSensor.nadirHalfWidthMeters` | La moitié de la largeur du trou sous le drone (0 : pas de trou) |
| `searchSensor.detectionProbability` | Chance de détection du bord du nadir jusqu'à `fullProbabilityUntilMeters` |
| `searchSensor.fullProbabilityUntilMeters` | Au-delà, la chance baisse en ligne droite jusqu'à 0 à la portée |
| `searchSensor.falseContactsPerSquareKilometer` | Faux contacts par km² de fond balayé |
| `navigationSensors.altimeterMaxRangeMeters` | Plus grande distance au fond que l'altimètre mesure |
| `navigationSensors.forwardSonar` | Cône d'évitement des obstacles : portée et largeur |
| `acousticModem` | Portée, temps entre deux messages de position, part des messages perdus. Boids entend les drones dans cette portée (#245) |

### Sonar frontal imageur

Un sonar frontal imageur donne une image acoustique d'un éventail de fond devant le drone, sans
trou sous le drone. Il convient à un petit drone qui tourne sur place : le drone peut le faire
balayer tout autour de lui. Son `searchSensor` a ces champs :

```json
"searchSensor": {
  "type": "forward-imaging-sonar",
  "rangeMeters": 120,
  "fieldOfViewDegrees": 130,
  "detectionProbability": 0.9,
  "fullProbabilityUntilMeters": 60,
  "falseContactsPerSquareKilometer": 0.5
}
```

| Champ | Sens |
|---|---|
| `searchSensor.rangeMeters` | Jusqu'où le sonar voit devant le drone |
| `searchSensor.fieldOfViewDegrees` | La largeur de l'éventail (360 au plus) |
| `searchSensor.detectionProbability` | Chance de détection du drone jusqu'à `fullProbabilityUntilMeters` |
| `searchSensor.fullProbabilityUntilMeters` | Au-delà, la chance baisse en ligne droite jusqu'à 0 à la portée |
| `searchSensor.falseContactsPerSquareKilometer` | Faux contacts par km² de fond balayé |

Il n'y a pas de champ « peut se déplacer de côté » : le moteur ne fait avancer un drone que dans
l'axe de son cap, donc une vitesse de virage élevée suffit pour tourner sur place. L'idée est
gardée pour plus tard (#120).

### Porte-drones

La liste `droneCarriers` est facultative : un catalogue pour la seule démo en direct n'en a pas
besoin. Un plan d'évaluation nomme le porte-drones de chaque flotte dans
`fleets[].groups[].droneCarrier` (#239), et il est refusé si une flotte a plus de drones que son
porte-drones n'en contient.

| Champ | Sens |
|---|---|
| `model` | Le nom du porte-drones, unique dans le catalogue |
| `capacity` | Combien de drones il transporte (un nombre entier) |
| `launchStations` | Combien de drones il peut lancer en même temps : rampes, tubes, grues |
| `recoveryStations` | Combien de drones il peut récupérer en même temps ; indépendant des postes de lancement |

Les temps de mise à l'eau et de récupération appartiennent au drone, pas au porte-drones : un
petit drone se manipule plus vite qu'une torpille de deux tonnes soulevée par une grue.

### D'où viennent les valeurs du catalogue de scoring

| Valeur | Source |
|---|---|
| Plongée 1,0 m/s, remontée 1,5 m/s | Autosub6000, mesurées et spécifiées (McPhail, NOC 2008 ; JC044 2010) |
| Mise à l'eau 120 s | ALARS, une rampe automatique de mise à l'eau et de récupération : la seule durée publiée trouvée |
| Récupération 20 min | **Hypothèse** : aucune durée publiée ; la récupération est plus longue que la mise à l'eau (approche, accrochage, hissage) |
| Réserve d'énergie 15 % | **Hypothèse** de l'issue #178 |
| Porte-drones : 20 drones, 1 poste de lancement, 1 poste de récupération | **Hypothèse** pour l'étape 2 |
| Grand porte-drones : 40 drones, 2 postes de lancement, 2 postes de récupération | **Hypothèse** de l'issue #239, pour comparer deux navires ; pas de source |

Les valeurs ci-dessus sont celles de la torpille `side-scan-drone`. Le petit drone à 4
propulseurs `hovering-drone` (#196) s'inspire du **Girona 1000** (CIRS, Université de Gérone),
un drone manœuvrant (il peut tenir sa position, voir le glossaire), avec 4 propulseurs dans sa version de base (2 verticaux,
2 horizontaux). Les valeurs absentes de sa fiche viennent du **Girona 500**, le même drone prévu
pour 500 m, et sont marquées comme hypothèses.

| Valeur | Source |
|---|---|
| 4 propulseurs, profondeur max 1 000 m, autonomie 6 h (fiche : « plus de 6 h ») | Girona 1000, [fiche CIRS](https://cirs.udg.edu/infrastructure/robots/girona-1000-auv/) |
| Vitesse de croisière 1,0 m/s | **Hypothèse** reprise du Girona 500 : 0 à 2 nœuds ([Ocean Science Technology](https://www.oceansciencetechnology.com/company/iqua-robotics/girona-500/) ; Ribas et al., IEEE/ASME Transactions on Mechatronics, 2012) |
| Virage 30 °/s | **Hypothèse** : non publié ; un drone manœuvrant tourne sur place avec ses deux propulseurs horizontaux |
| Plongée et remontée 0,5 m/s | **Hypothèse** : non publiées pour le Girona 500 ni pour le 1000 |
| Altitude de travail 10 m | **Hypothèse** : assez près du fond pour un sonar imageur qui regarde devant et vers le bas |
| Mise à l'eau 60 s, récupération 5 min | **Hypothèse** : environ 140 kg, levé par une petite grue, bien plus vite qu'une torpille de deux tonnes |
| Sonar frontal imageur : 130°, jusqu'à 120 m | Oculus M750d (Blueprint Subsea), [fiche Blueye](https://www.blueyerobotics.com/specsheet/BPS-OCU-M750D/pdf) |
| Détection 0,9 jusqu'à 60 m, 0,5 faux contact par km² | **Hypothèse**, comme pour le sonar latéral |
| Capteurs de navigation, modem acoustique, réserve d'énergie 15 % | **Hypothèse** : les mêmes que `side-scan-drone` |

### Torpille ou petit drone à 4 propulseurs : une première comparaison

Même graine (42), 10 drones lancés par `swarm-carrier`, 300 simulations chacun, temps limite 12 h.

| Mission | Flotte | Épave détectée | Temps moyen de détection | Durée moyenne de la mission |
|---|---|---|---|---|
| 2 × 2 km, fond à 500 m, point de dépôt (1000, 1000), épave (1500, 1500) | `side-scan-drone:10` | 100 % | 1,2 h | 4,6 h |
| | `hovering-drone:10` | 100 % | 0,8 h | 1,9 h |
| 7 × 7 km, fond à 900 m, point de dépôt (3500, 3500), épave (6000, 6000) | `side-scan-drone:10` | 70,0 % | 4,1 h | 8,9 h |
| | `hovering-drone:10` | 44,7 % | 2,3 h | 4,9 h |

Sur une petite zone de recherche, les petits drones trouvent l'épave plus vite et la mission est
plus courte (récupération plus rapide). Sur une grande, les torpilles couvrent plus de fond :
elles vont plus vite et tiennent 16 h au lieu de 6 h.

Depuis #179, le moteur utilise la vraie forme de chaque capteur. Le sonar latéral voit deux
bandes de 35 m (de 15 à 50 m de chaque côté) et rien dans le trou du nadir. Le sonar frontal
imageur voit un éventail de 130° devant le drone, jusqu'à 120 m, et rien derrière. Une épave plus
bas que la portée du capteur sous le drone n'est pas vue. Chaque capteur donne à l'épave une chance
par regard, tirée de sa courbe de détection : une chance quand le faisceau du sonar latéral passe
sur l'épave, et une chance tant que l'épave reste à portée de l'éventail (la meilleure chance que
le drone a eue avec l'épave dans l'éventail). Le tirage vient de la graine du scénario. Une épave peut maintenant être manquée, comme
en mer. Pourquoi une chance par passage et pas par ping : [détection au sonar](05-sensor-detection.fr.md).

Voir l'[ADR-0014](adr/0014-drop-dive-ascent-and-recovery.fr.md).

## Ce que le moteur lit aujourd'hui

La démo en direct utilise la vitesse de croisière (la vitesse max de chaque drone) et le capteur
de recherche : sa forme, le trou du nadir, l'ouverture et la courbe de détection (#179). Un
scoring utilise aussi les vitesses de plongée et de remontée, la vitesse de virage max,
l'altitude de travail, la profondeur max, l'autonomie et sa réserve d'énergie, les temps de mise à
l'eau et de récupération, et la capacité et les postes du porte-drones (ADR-0014). Les autres valeurs sont
prêtes pour les issues suivantes : suivi du fond, faux contacts (#189), voisins par le modem
acoustique, sonar frontal (ADR-0011).
