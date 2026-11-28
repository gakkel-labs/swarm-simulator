# Drone catalog

> The drone models a fleet can use, and how to add one without a rebuild.
> Version française : [`drone-catalog.fr.md`](drone-catalog.fr.md).

## What it is

The **drone catalog** lists the drone models available, each with its **drone specification**:
speeds, turn rate, working altitude, endurance, energy reserve, launch and recovery times, search
sensor, navigation sensors and acoustic modem. It also lists the **drone carriers**, each with
its **drone carrier sheet**: how many drones it carries, and how many it launches and recovers at
the same time ([ADR-0011](adr/0011-model-assumptions-and-scale.md),
[ADR-0014](adr/0014-drop-dive-ascent-and-recovery.md), [glossary](produit/glossaire.md)).

A **fleet configuration** picks models from the catalog by name, with a count for each. A swarm
can mix several models, for example 6 drones with a side-scan sonar and 4 faster drones.

```
drone-catalog-demo.json ──read by──> JsonDroneCatalogRepository (adapter)
                                              │
                                              ▼
                                  DroneCatalog (domain)
                                  model name -> DroneSpecification
                                              │  unknown model => clear refusal
                                              ▼
SWARM_FLEET="side-scan-drone:6,fast-drone:4" ──> FleetConfiguration
                                                  [ DroneGroup(specification, 6),
                                                    DroneGroup(specification, 4) ]
```

The domain only knows the `DroneCatalogRepository` interface (a *port*). Today a JSON file is
read; at Step 3, when the operator edits the catalog from the control station, a database adapter
can take its place without changing the domain or the engine.

## The two catalogs of the server

| File | Values | Used by |
|---|---|---|
| `swarm-server/src/main/resources/drone-catalog-demo.json` | the live demo: 5 m/s, detection radius 10 m (no nadir) | the server by default, so the Unity demo looks the same as before |
| `swarm-server/src/main/resources/drone-catalog-scoring.json` | ADR-0011 and ADR-0014: 1.5 m/s, side-scan sonar 50 m per side, 16 h, dive 1.0 m/s, ascent 1.5 m/s, and the drone carrier `swarm-carrier` | the simulations of a scoring (profile `scoring`, #177), then the optimizer |

Both files use **the same model names**: a fleet configuration is written the same way in both
profiles.

## Choosing the catalog and the fleet

| Variable | Property | Default |
|---|---|---|
| `SWARM_DRONE_CATALOG` | `swarm.drone-catalog` | `classpath:drone-catalog-demo.json` |
| `SWARM_FLEET` | `swarm.fleet` | unset: `SWARM_AGENT_COUNT` drones of the first model of the catalog |

- `classpath:name.json` reads a file inside the jar. Any other value is a **file path**: copy a
  catalog, add a model, and point `SWARM_DRONE_CATALOG` to it. No rebuild.
- `SWARM_FLEET` is `model:count,model:count`, for example `side-scan-drone:6,fast-drone:4`.
- A model missing from the catalog stops the start with a clear message:
  `Unknown drone model 'x'. Known models: side-scan-drone`.
- A wrong value in the catalog also stops the start, and the message names the file, the model
  and the field, for example
  `drone-catalog.json: drone 'fast-drone': missing number 'movement.cruiseSpeedMetersPerSecond'`.

```bash
SWARM_DRONE_CATALOG=C:/gakkel/my-drones.json SWARM_FLEET=side-scan-drone:6,fast-drone:4 \
  mvn -pl swarm-server exec:java -Dexec.mainClass="fr.gakkel.swarmsimulator.swarmserver.server.SwarmServer"
```

## File format

Units are in the field names. Every value is checked when the catalog is read: no negative or
zero speed, a probability between 0 and 1, a nadir smaller than the sonar range...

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

| Field | Meaning |
|---|---|
| `model` | The name of the model, unique in the catalog |
| `role` | Only `detection-drone` for now (drone carriers have their own list; specialised drones: #35) |
| `movement.cruiseSpeedMetersPerSecond` | Speed while searching, also the top speed of the drone |
| `movement.maxTurnRateDegreesPerSecond` | How fast the drone can turn: it depends on the model (a torpedo turns slowly, a drone with 4 thrusters almost on the spot) |
| `movement.diveSpeedMetersPerSecond` | How fast the drone goes down from the surface to its working altitude |
| `movement.ascentSpeedMetersPerSecond` | How fast the drone comes back up to the surface |
| `movement.workingAltitudeMeters` | Height above the seabed where the search sensor works |
| `movement.maxDepthMeters` | The deepest the drone can go |
| `enduranceHours` | How long the drone can work before its battery is empty |
| `energyReservePercent` | Share of the endurance kept for safety: the drone must reach the surface with it (from 0 to less than 100) |
| `launchTimeSeconds` | How long the drone carrier takes to put this drone in the water |
| `recoveryTimeSeconds` | How long the drone carrier takes to take this drone back on board, once it is at the surface |
| `searchSensor.type` | Only `side-scan-sonar` for now |
| `searchSensor.rangePerSideMeters` | Range of one side of the sonar |
| `searchSensor.nadirHalfWidthMeters` | Half the width of the gap under the drone (0: no gap) |
| `searchSensor.detectionProbability` | Chance of detection from the nadir edge to `fullProbabilityUntilMeters` |
| `searchSensor.fullProbabilityUntilMeters` | After this distance, the chance drops in a straight line to 0 at the range |
| `searchSensor.falseContactsPerSquareKilometer` | False contacts per km² of seabed swept |
| `navigationSensors.altimeterMaxRangeMeters` | Largest distance to the seabed the altimeter measures |
| `navigationSensors.forwardSonar` | Obstacle avoidance cone: range and width |
| `acousticModem` | Range, time between two position messages, share of messages lost |

### Drone carriers

The list `droneCarriers` is optional: the catalog of the live demo has none. A scoring names its
drone carrier with `SWARM_SCORING_DRONE_CARRIER`, and stops if the fleet has more drones than the
drone carrier holds.

| Field | Meaning |
|---|---|
| `model` | The name of the drone carrier, unique in the catalog |
| `capacity` | How many drones it carries (a whole number) |
| `launchStations` | How many drones it can launch at the same time: ramps, tubes, cranes |
| `recoveryStations` | How many drones it can recover at the same time; independent of the launch stations |

The launch and recovery times belong to the drone, not to the drone carrier: a small drone is
quicker to handle than a two-tonne torpedo lifted by a crane.

### Where the values of the scoring catalog come from

| Value | Source |
|---|---|
| Dive 1.0 m/s, ascent 1.5 m/s | Autosub6000, measured and specified (McPhail, NOC 2008; JC044 2010) |
| Launch 120 s | ALARS, an automated launch and recovery ramp: the only published launch time found |
| Recovery 20 min | **Hypothesis**: no published recovery time; recovery takes longer than launch (approach, catch, lift) |
| Energy reserve 15 % | **Hypothesis** of issue #178 |
| Drone carrier: 20 drones, 1 launch station, 1 recovery station | **Hypothesis** for Step 2 |

See [ADR-0014](adr/0014-drop-dive-ascent-and-recovery.md).

## What the engine reads today

The live demo uses the cruise speed (the speed limit of each drone) and the range of the search
sensor (the detection radius, still a sphere). A scoring also uses the dive and ascent speeds,
the max turn rate, the working altitude, the max depth, the endurance and its energy reserve,
the launch and recovery times, and the capacity and stations of the drone carrier (ADR-0014).
The other values are ready for the next issues: seabed following, side-scan swath, acoustic
neighbors, forward sonar (ADR-0011).
