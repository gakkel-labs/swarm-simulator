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
drone-catalog.json ───────read by──> JsonDroneCatalogRepository (adapter)
                                              │
                                              ▼
                                  DroneCatalog (domain)
                                  model name -> DroneSpecification
                                              │  unknown model => clear refusal
                                              ▼
SWARM_FLEET="demo-side-scan-drone:6,demo-hovering-drone:4" ──> FleetConfiguration
                                                               [ DroneGroup(specification, 6),
                                                                 DroneGroup(specification, 4) ]
```

The domain only knows the `DroneCatalogRepository` interface (a *port*). Today a JSON file is
read; at Step 3, when the operator edits the catalog from the control station, a database adapter
can take its place without changing the domain or the engine.

## The catalog of the server

The server has **one catalog**, `swarm-server/src/main/resources/drone-catalog.json`, for the
live demo and for the scoring (#204). One model name means one drone: the drones of the live demo
have names of their own, which start with `demo-`.

| Model | Values | Used by |
|---|---|---|
| `side-scan-drone` | ADR-0011 and ADR-0014: a torpedo, 1.5 m/s, side-scan sonar 50 m per side, 16 h, dive 1.0 m/s, ascent 1.5 m/s | the simulations of a scoring (profile `scoring`, #177), then the optimizer |
| `hovering-drone` | #196: a small drone with 4 thrusters that turns on the spot, 1.0 m/s, forward imaging sonar 120 m, 6 h, 1,000 m | the same |
| `demo-side-scan-drone` | the live demo: 5 m/s, a side-scan sonar range of 10 m (no nadir, a detection chance of 1) | the live demo by default. Since #179 a demo drone must pass beside the wreck, within 10 m in height, to see it |
| `demo-hovering-drone` | the live demo: 5 m/s, a forward imaging sonar range of 10 m | the live demo, when `SWARM_FLEET` names it |
| `swarm-carrier` (drone carrier) | 20 drones, 1 launch station, 1 recovery station | a scoring |
| `large-swarm-carrier` (drone carrier) | 40 drones, 2 launch stations, 2 recovery stations | an evaluation plan that compares two ships (#239) |

Why not scale the real models down for the demo? The live demo shows 20 drones in a search area of
100 x 50 m. A real drone at 1.5 m/s with a 50 m sonar would see the whole area at once. Scaling
speeds and ranges inside the demo profile would hide physics in a profile; demo models with their
own names keep the engine the same for both, and say plainly that the demo drone is not the
scored drone. They are marked `"demoOnly": true`, so a scoring refuses them. Matching the demo
to the real scale belongs to [ADR-0011](adr/0011-model-assumptions-and-scale.md).

## Choosing the catalog and the fleet

| Variable | Property | Default |
|---|---|---|
| `SWARM_DRONE_CATALOG` | `swarm.drone-catalog` | `classpath:drone-catalog.json` |
| `SWARM_FLEET` | `swarm.fleet` | unset: `SWARM_AGENT_COUNT` drones of the model `demo-side-scan-drone` |

- The live demo and the scoring read the catalog set by `SWARM_DRONE_CATALOG`: changing it for
  one changes it for the other. The old key `SWARM_SCORING_DRONE_CATALOG` stops a scoring with a
  message that names the new one.
- `classpath:name.json` reads a file inside the jar. Any other value is a **file path**: copy a
  catalog, add a model, and point `SWARM_DRONE_CATALOG` to it. No rebuild. Without
  `SWARM_FLEET`, the live demo needs the model `demo-side-scan-drone` in that catalog; a scoring
  needs the drone carrier it names.
- A scoring refuses a model marked `"demoOnly": true`, and names it: the score of a demo drone
  would say nothing about a real drone. The live demo can use every model.
- `SWARM_FLEET` is `model:count,model:count`, for example
  `demo-side-scan-drone:6,demo-hovering-drone:4`.
- A model missing from the catalog stops the start with a clear message:
  `Unknown drone model 'x'. Known models: side-scan-drone, hovering-drone, demo-side-scan-drone,
  demo-hovering-drone`.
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
| `demoOnly` | Optional, `false` when absent. `true` for a model made for the live demo only: a scoring refuses it (#204) |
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
| `searchSensor.type` | `side-scan-sonar` (the fields below) or `forward-imaging-sonar` (see [Forward imaging sonar](#forward-imaging-sonar)) |
| `searchSensor.rangePerSideMeters` | Range of one side of the sonar |
| `searchSensor.nadirHalfWidthMeters` | Half the width of the gap under the drone (0: no gap) |
| `searchSensor.detectionProbability` | Chance of detection from the nadir edge to `fullProbabilityUntilMeters` |
| `searchSensor.fullProbabilityUntilMeters` | After this distance, the chance drops in a straight line to 0 at the range |
| `searchSensor.falseContactsPerSquareKilometer` | False contacts per km² of seabed swept |
| `navigationSensors.altimeterMaxRangeMeters` | Largest distance to the seabed the altimeter measures |
| `navigationSensors.forwardSonar` | Obstacle avoidance cone: range and width |
| `acousticModem` | Range, time between two position messages, share of messages lost. Boids hears the drones within the range (#245) |

### Forward imaging sonar

A forward imaging sonar gives an acoustic image of a fan of seabed in front of the drone, with no
gap under it. It suits a small drone that turns on the spot: the drone can sweep it all around
itself. Its `searchSensor` has these fields:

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

| Field | Meaning |
|---|---|
| `searchSensor.rangeMeters` | How far in front of the drone the sonar sees |
| `searchSensor.fieldOfViewDegrees` | How wide the fan is (at most 360) |
| `searchSensor.detectionProbability` | Chance of detection from the drone to `fullProbabilityUntilMeters` |
| `searchSensor.fullProbabilityUntilMeters` | After this distance, the chance drops in a straight line to 0 at the range |
| `searchSensor.falseContactsPerSquareKilometer` | False contacts per km² of seabed swept |

There is no "can move sideways" field: the engine only moves a drone along its heading, so a high
turn rate is enough to turn on the spot. The idea is kept for later (#120).

### Drone carriers

The list `droneCarriers` is optional: a catalog for the live demo alone needs none. A scoring
evaluation plan names the drone carrier of each fleet in `fleets[].groups[].droneCarrier` (#239),
and is refused if a fleet has more drones than its drone carrier holds.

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
| Larger drone carrier: 40 drones, 2 launch stations, 2 recovery stations | **Hypothesis** of issue #239, to compare two ships; no source |

The values above are those of the torpedo `side-scan-drone`. The small 4-thruster
`hovering-drone` (#196) is based on the **Girona 1000** (CIRS, University of Girona), a hovering
drone with 4 thrusters in its basic layout (2 vertical, 2 horizontal). The values its sheet does
not give come from the **Girona 500**, the same drone rated to 500 m, and are marked as
hypotheses.

| Value | Source |
|---|---|
| 4 thrusters, max depth 1,000 m, endurance 6 h (sheet: "more than 6 h") | Girona 1000, [CIRS sheet](https://cirs.udg.edu/infrastructure/robots/girona-1000-auv/) |
| Cruise speed 1.0 m/s | **Hypothesis** from the Girona 500: 0 to 2 knots ([Ocean Science Technology](https://www.oceansciencetechnology.com/company/iqua-robotics/girona-500/); Ribas et al., IEEE/ASME Transactions on Mechatronics, 2012) |
| Turn rate 30 °/s | **Hypothesis**: not published; a hovering drone turns on the spot with its two horizontal thrusters |
| Dive and ascent 0.5 m/s | **Hypothesis**: not published for the Girona 500 or 1000 |
| Working altitude 10 m | **Hypothesis**: close enough to the seabed for an imaging sonar that looks forward and down |
| Launch 60 s, recovery 5 min | **Hypothesis**: about 140 kg, lifted by a small crane, much quicker than a two-tonne torpedo |
| Forward imaging sonar: 130°, up to 120 m | Oculus M750d (Blueprint Subsea), [Blueye sheet](https://www.blueyerobotics.com/specsheet/BPS-OCU-M750D/pdf) |
| Detection 0.9 up to 60 m, 0.5 false contacts per km² | **Hypothesis**, like the side-scan sonar |
| Navigation sensors, acoustic modem, energy reserve 15 % | **Hypothesis**: the same as `side-scan-drone` |

### Torpedo or small 4-thruster drone: a first comparison

Same seed (42), 10 drones launched by `swarm-carrier`, 300 simulations each, limit time 12 h.

| Mission | Fleet | Wreck detected | Mean detection time | Mean mission time |
|---|---|---|---|---|
| 2 × 2 km, seabed 500 m, drop point (1000, 1000), wreck (1500, 1500) | `side-scan-drone:10` | 100 % | 1.2 h | 4.6 h |
| | `hovering-drone:10` | 100 % | 0.8 h | 1.9 h |
| 7 × 7 km, seabed 900 m, drop point (3500, 3500), wreck (6000, 6000) | `side-scan-drone:10` | 70.0 % | 4.1 h | 8.9 h |
| | `hovering-drone:10` | 44.7 % | 2.3 h | 4.9 h |

On a small search area, the small drones find the wreck sooner and the mission is shorter (quicker
recovery). On a large one, the torpedoes cover more ground: they are faster and last 16 h instead
of 6 h.

Since #179 the engine uses the real shape of each sensor. The side-scan sonar sees two bands of
35 m (from 15 to 50 m on each side) and nothing in the nadir gap. The forward imaging sonar sees a
130° fan in front of the drone, up to 120 m, and nothing behind it. A wreck further below the drone
than the sensor range is not seen. Each sensor gives the wreck one chance per look, from its
detection curve: one chance when the side-scan beam passes over the wreck, and one chance while the
wreck stays within the range of the fan (the best chance the drone had with the wreck in its fan). The chance is drawn from the scenario seed.
A missed wreck can now happen, as at sea. Why one chance per pass and not per ping:
[sonar detection](05-sensor-detection.md).

See [ADR-0014](adr/0014-drop-dive-ascent-and-recovery.md).

## What the engine reads today

The live demo uses the cruise speed (the speed limit of each drone) and the search sensor: its
shape, nadir gap, field of view and detection curve (#179). A scoring also uses the dive and
ascent speeds, the max turn rate, the working altitude, the max depth, the endurance and its
energy reserve, the launch and recovery times, and the capacity and stations of the drone carrier
(ADR-0014).
The other values are ready for the next issues: seabed following, false contacts (#189),
acoustic neighbors, forward sonar (ADR-0011).
