# Gakkel — swarm simulator

> A drone mission system, starting with the search for a sunken wreck.
> This repository holds the simulation backend (Java) and the 3D viewer (Unity).

[![CI](https://github.com/gakkel-labs/swarm-simulator/actions/workflows/ci.yml/badge.svg)](https://github.com/gakkel-labs/swarm-simulator/actions)
[![License: PolyForm Noncommercial 1.0.0](https://img.shields.io/badge/License-PolyForm%20Noncommercial%201.0.0-blue.svg)](LICENSE)
[![Java](https://img.shields.io/badge/Java-21-orange.svg)](https://openjdk.org/projects/jdk/21/)

> Version française : [`README.fr.md`](README.fr.md)

---

## The idea

An aircraft has disappeared at sea. Somewhere in an area of 50 to 100 km², its wreck
lies on the seabed. **The operator** works in the operations centre of a research
vessel. They coordinate several drone fleets to find it, and they must not miss it.

Gakkel is the system that helps the operator prepare and follow this kind of mission.
The wreck search is the reference mission, but Gakkel is meant for any drone mission:
inspection, seabed mapping (bathymetry), mine countermeasures, scientific exploration
(samples, instruments on the seabed, water measurements).

A fleet works in four steps:

1. **Drop:** a **drone carrier** drops a **swarm of detection drones** in the search area.
2. **Detect:** the swarm explores the search area and finds the contacts (first detection).
   The drone carrier talks to the swarm and relays the information to the operations centre.
3. **Confirm:** the drone carrier then deploys **specialised drones** to check a contact
   on site. The operator gives the order, or lets Gakkel do it automatically.
4. **Intervene:** a specialised drone takes care of the confirmed contact, for example
   recovers the black box or neutralises a mine.

More about the operator: [`docs/produit/persona-operateur.md`](docs/produit/persona-operateur.md).

---

## What works today

Step 1 (a nice Unity scene) is done. Today the repository contains **the swarm part only**:

- A **Java backend** simulates a swarm of 20 drones in 3D. The drones move as a group
  (Reynolds' Boids rules), avoid obstacles, stay inside the search area and flee a predator
  that hunts them.
- A **Unity viewer** connects to the backend and shows the swarm live, above a real seabed
  (bathymetry of the Gakkel Ridge). The **detailed view** shows 3D models (drones, a shark for
  the predator, a wreck, hydrothermal chimneys); the **simple view** (V key) shows plain shapes.
  Three cameras: overview, follow one drone, free.
- In the viewer, a **left-click places a target** (the "wreck"). The first drone that
  passes within 10 m of it detects it: the drone blinks and the screen shows which drone
  found it and after how many seconds.

What does **not** exist yet:

- No drone carrier and no specialised drones (the types are reserved in the code and the
  protocol, but have no behaviour).
- The drones do not search on purpose: they flock, and detection happens when one of
  them passes near the target.
- No mission planning and no control station: the optimizer is a command line only.

## The heart of the swarm: Boids

The project started from the **Boids** algorithm, invented by Craig Reynolds in 1986 to
animate flocks of birds. There is **no leader**: each drone only looks at its close
neighbours and follows three simple rules.

- **Separation:** don't get too close to your neighbours.
- **Alignment:** go in the same direction as your neighbours.
- **Cohesion:** stay close to the group.

From these local rules, a group behaviour emerges. This suits a drone swarm well: no
central brain, so losing one drone does not stop the others, and the swarm stays
together without heavy communication. Gakkel adds a few rules on top: avoid obstacles,
stay inside the search area, flee a predator, and a little random wandering (off by default).

Details, diagrams and formulas: [`docs/01-boids-rules.md`](docs/01-boids-rules.md).

## Where the project goes

The next steps are tracked as GitHub milestones:
[Step 1 — Beautiful Unity scene](https://github.com/gakkel-labs/swarm-simulator/milestone/5),
[Step 2 — Find the best fleet configuration](https://github.com/gakkel-labs/swarm-simulator/milestone/6),
[Step 3 — Enter the mission on the web](https://github.com/gakkel-labs/swarm-simulator/milestone/8),
[Step 3.5 — Real conditions](https://github.com/gakkel-labs/swarm-simulator/milestone/14),
[Step 3.6 — Full fleet](https://github.com/gakkel-labs/swarm-simulator/milestone/15),
[Step 4 — Play the best configuration in Unity](https://github.com/gakkel-labs/swarm-simulator/milestone/7),
[Step 5 — Edit the recommendations and rerun](https://github.com/gakkel-labs/swarm-simulator/milestone/9),
[Step 6 — Follow the mission](https://github.com/gakkel-labs/swarm-simulator/milestone/10).

The operator's control station (a web application) lives in its own repository:
[mission-console](https://github.com/gakkel-labs/mission-console). The roles are:
the **control station** defines the mission, the **Java backend** runs the simulations and
proposes the best fleet configuration, and **Unity** only displays: it will let you follow a
mission live and replay it afterwards, watching the drones move. The simulation is a help,
not a must: the operator can also create a mission alone, from start to end, choosing the
fleet configuration themselves. Later, the operator will also be able to create a
**campaign**: a sequence of several missions, prepared together (see the
[glossary](docs/produit/glossaire.md)).

---

## Try it

### Prerequisites

| Tool         | Version              | Notes                                          |
|--------------|----------------------|------------------------------------------------|
| JDK          | 21 (Temurin OK)      | `java -version` should report 21               |
| Maven        | 3.9+                 | `mvn -v`                                       |
| Unity Hub    | with Editor 6000.4.6f1 (Unity 6) | URP template                       |
| Free port    | `50051` (gRPC)       | Override with `SWARM_PORT` (see [Configuration](#configuration)) |

### 1. Start the backend

```bash
mvn -pl swarm-server -am package
mvn -pl swarm-server exec:java -Dexec.mainClass="fr.gakkel.swarmsimulator.swarmserver.server.SwarmServer"
```

You should see:

```
SwarmServer on :50051 — sim 30Hz — stream 20Hz
```

### 2. Open the Unity viewer

1. In **Unity Hub**, *Add project from disk* → select `unity-client/`.
2. Open the project with **Unity 6 (6000.4.6f1)**.
3. Load the scene `Assets/Scenes/SampleScene.unity`.
4. Hit **Play**.

### 3. Expected result

- Drones appear above the seabed and move as a group.
- A predator (a shark, or a red sphere in the simple view) chases them; nearby drones flee.
- Left-click in the scene to place the target. When a drone passes close to it, the
  drone blinks and the screen shows "Found by … in …s".
- Keys: **V** detailed / simple view, **B** seabed rocks, **F** follow camera, **N** next
  drone, **Tab** free camera. Full list: [Unity integration §9](docs/03-unity-integration.md#9-cameras-and-controls).

If nothing appears, the most common cause is the gRPC port already being used: stop the
previous JVM or start the backend on another port with `SWARM_PORT=50052 …`.

---

## Technical details

### Architecture

Two independent processes talk over gRPC. The backend is the only authority on the
simulation state; Unity only displays it.

```mermaid
flowchart LR
    subgraph Backend["Backend Java (swarm-server)"]
        SIM[SimulationLoop<br/>30 Hz tick]
        WORLD[(World<br/>drones, obstacles,<br/>predator, target)]
        BCAST[SwarmObserverImpl<br/>broadcaster 20 Hz]
        CTRL[SimulationControlImpl<br/>PlaceTarget RPC]
        SIM -->|writes| WORLD
        WORLD -->|reads| BCAST
        CTRL -->|mutates| WORLD
    end

    subgraph Unity["Unity viewer"]
        RECV[WorldStateReceiver<br/>background Task]
        DISP[MainThreadDispatcher<br/>ConcurrentQueue]
        VIZ[SwarmVisualizer<br/>+ Target/PredatorRenderer]
        RECV -->|Enqueue| DISP
        DISP -->|frame coroutine| VIZ
    end

    BCAST ==>|stream WorldState 20 Hz| RECV
    VIZ -.->|PlaceTarget unary| CTRL
```

Deeper dive: [`docs/architecture.md`](docs/architecture.md) (coordinate frames, threads,
message catalogue).

### Why these choices — ADRs

- [ADR-0001](docs/adr/0001-grpc-streaming.md) — **gRPC server-streaming** to push
  WorldState at 20 Hz (vs. polling or WebSockets).
- [ADR-0002](docs/adr/0002-no-spring-boot-for-mvp.md) — **No Spring Boot** for the MVP;
  `main()` + `ScheduledExecutorService` + `ServerBuilder` is enough.
- [ADR-0003](docs/adr/0003-minimal-3d-assets.md) — **Minimal 3D assets** (grey capsules,
  primitives) for the first version.
- [ADR-0004](docs/adr/0004-target-placement-operator-triggered.md) — **Target placed by
  the operator** (click), pluggable for later automation.
- [ADR-0005](docs/adr/0005-mission-console-replaces-fleet-dashboard.md) —
  **mission-console** replaces the old fleet-dashboard project.
- [ADR-0006](docs/adr/0006-detailed-and-simple-view.md) — **Detailed and simple view**:
  3D models for a demo, plain shapes for the operator (V key).
- [ADR-0007](docs/adr/0007-coordinate-frames.md) — **Coordinate frames**: the backend keeps its
  own axes, the wire is NED, Unity converts on its side.
- [ADR-0008](docs/adr/0008-shared-world-concurrency.md) — **Share the World without locks**
  between the simulation and the broadcast threads.
- [ADR-0009](docs/adr/0009-storage-and-offline-operation.md) — **One PostgreSQL database owned by
  the backend**, and a stack that runs offline on a ship workstation (proposed).
- [ADR-0010](docs/adr/0010-sorted-drone-list.md) — **Keep the drones sorted by id** so the same
  seed gives the same result, and do not optimise yet (proposed).
- [ADR-0011](docs/adr/0011-model-assumptions-and-scale.md) — **A realistic scale for the score**:
  a 7 x 7 km search area, a drone specification, a side-scan sonar, neighbours from the acoustic
  modem; the Unity demo keeps a small world (proposed).
- [ADR-0012](docs/adr/0012-loss-risk-replaces-the-predator.md) — **A loss risk instead of the
  predator**: the operator picks a level (none to extreme), lost drones do not come back; the
  predator stays for the live demo only (proposed).
- [ADR-0013](docs/adr/0013-simulation-events-and-end-of-a-run.md) — **Events and an end for each
  run**: the engine returns what happened (target detected, drone lost...) instead of logging it;
  a scoring simulation sets its wreck at the start and stops at detection, limit time or with no drone left;
  predator and respawn are demo options (proposed).
- [ADR-0014](docs/adr/0014-drop-dive-ascent-and-recovery.md) — **Drop, dive, ascent and
  recovery**: a drone carrier in the fleet, a drop point and a limit time in the mission; only
  the launch times and the latest surfacing times are computed in advance, the rest is simulated;
  partly supersedes ADR-0011 and ADR-0013 (proposed).
- [ADR-0015](docs/adr/0015-coverage-and-end-of-the-search.md) — **Coverage and end of the
  search**: the covered seabed is counted on a grid with the detection rule; the coverage
  threshold says if a mission with no wreck succeeds, and the search goes on up to the
  stop coverage while there is time (proposed).
- [ADR-0016](docs/adr/0016-what-the-engine-knows-and-what-a-drone-knows.md) — **Separate what the
  engine knows from what a drone knows**: the engine plays the sea and the sonar, the onboard
  software of each drone decides, and it never knows where the wreck is (proposed).
- [ADR-0017](docs/adr/0017-lawnmower-lines-in-pairs.md) — **Place the lawnmower lines in pairs**:
  35 m then 85 m apart for the side-scan sonar, so each line sees the blind gap of the other;
  replaces section 6 of ADR-0011 (proposed).
- [ADR-0018](docs/adr/0018-fleet-optimizer-first-version.md) — **Try every fleet built from the
  catalog, and propose three**: the safest, the fastest and the most economical, compared scenario
  by scenario (proposed).
- [ADR-0019](docs/adr/0019-spread-lawnmower-and-drone-messages.md) — **Spread the lawnmower strips
  from short messages between drones**: each drone tells the middle of its strip, and keeps away
  from its neighbours still there; a silent drone is forgotten after 30 min (proposed).
- [ADR-0022](docs/adr/0022-mission-file-and-evaluation-plan.md) — **Split the mission, the
  evaluation plan and the server settings**: the mission in a JSON file fully checked before any
  simulation, the fleets to try in an evaluation plan (#239), one source for each value (proposed).
- [ADR-0025](docs/adr/0025-lawnmower-line-direction.md) — **Choose the direction of the
  lawnmower lines from the busiest drone**: south-north or west-east, the one where the drone with
  the most lines has the shortest way; south-north when equal (proposed).
- [ADR-0026](docs/adr/0026-spread-lawnmower-line-direction.md) — **Give the spread lawnmower the
  same line direction**: its strips are cut across the lines, in the line frame of ADR-0025
  (proposed).
- [ADR-0027](docs/adr/0027-fleet-resilience-with-forced-losses.md) — **Measure fleet resilience
  with forced losses**: drones lost on purpose, compared with the twin run without loss
  (proposed).
- [ADR-0028](docs/adr/0028-one-random-generator-per-drone.md) — **Give each drone its own random
  generators**: losing a drone does not change the draws of the others (proposed).

### Configuration

All runtime parameters are read **once at startup**, in this order:
**environment variable → `application.properties` → built-in default**.

```bash
# examples
SWARM_PORT=50052 mvn -pl swarm-server exec:java -Dexec.mainClass="…server.SwarmServer"
SWARM_SEED=12345 SWARM_AGENT_COUNT=40 mvn -pl swarm-server exec:java -Dexec.mainClass="…"
```

| Variable | Property | Default | Meaning |
|----------|----------|---------|---------|
| `SWARM_PORT` | `swarm.port` | `50051` | gRPC listen port |
| `SWARM_AGENT_COUNT` | `swarm.agent-count` | `20` | Number of `demo-side-scan-drone` drones in the swarm, when `SWARM_FLEET` is not set |
| `SWARM_FLEET` | `swarm.fleet` | (unset) | Drone models and counts, for example `demo-side-scan-drone:6,demo-hovering-drone:4` |
| `SWARM_DRONE_CATALOG` | `swarm.drone-catalog` | `classpath:drone-catalog.json` | The [drone catalog](docs/drone-catalog.md), one for the live demo and the scoring: a file path, or `classpath:` for a file in the jar |
| `SWARM_DEMO_SEARCH_AREA_WIDTH` | `swarm.demo.search-area.width` | `100` | Live demo: size of the search area towards the East (m) |
| `SWARM_DEMO_SEARCH_AREA_LENGTH` | `swarm.demo.search-area.length` | `50` | Live demo: size of the search area towards the North (m) |
| `SWARM_DEMO_SEABED_DEPTH` | `swarm.demo.seabed.depth` | `100` | Live demo: depth of the flat seabed (m) |
| `SWARM_SEED` | `swarm.seed` | `42` | RNG seed (`random` draws one and logs it) |
| `SWARM_PREDATOR_SPEED` | `swarm.predator.speed` | `3.0` | Predator speed (m/s), slower than the drones |
| `SWARM_PREDATOR_EAT_RADIUS` | `swarm.predator.eat-radius` | `1.5` | Distance at which the predator catches a drone (m) |
| `SWARM_PREDATOR_ENABLED` | `swarm.predator.enabled` | `true` | Shows the predator of the live demo (`false` to hide it) |
| `SWARM_LOSS_RISK_LEVEL` | `swarm.loss-risk.level` | `none` | [Loss risk](docs/loss-risk-research.md): `none`, `low`, `medium`, `high`, `extreme` (0%, 0.2%, 2%, 5%, 15% per 24 h of diving). A lost drone does not come back. Live demo only: a scoring reads `lossRisk` in the mission file |
| `SWARM_BOIDS_*` | `swarm.boids.*` | (per rule) | Boids weights and radii |
| `SWARM_DIAG_*` | `swarm.diag.*` | (per threshold) | Diagnostics thresholds |

The full list, with defaults, is commented in
[`swarm-server/src/main/resources/application.properties`](swarm-server/src/main/resources/application.properties).

The old `SWARM_WORLD_*` / `swarm.world.*` keys were renamed: using one stops the start and gives
the new name. An unknown `swarm.*` key or `SWARM_*` variable gives a warning at the start of the
live demo, the scoring and the optimizer, with the closest known key when it looks like a typo.

### Scoring a fleet configuration

A **simulation** is one run of the engine, with one seed. A **scoring** runs many simulations of
one fleet configuration on one mission, side by side, with no display. Each simulation runs one
**scenario**: the wreck somewhere else each time, or no wreck. The scenarios come from the mission
and the seed, so every fleet is scored on the same ones.
Each simulation has a **profile**: `demo` for the live demo (1/30 s steps, real time, Unity) and
`scoring` (1 s steps, as fast as possible). The engine and its rules are the same in both
([ADR-0011](docs/adr/0011-model-assumptions-and-scale.md)).

```bash
SWARM_MISSION_FILE=examples/mission.json SWARM_EVALUATION_PLAN_FILE=examples/scoring-plan.json mvn -pl swarm-server exec:java -Dexec.mainClass="fr.gakkel.swarmsimulator.swarmserver.scoring.ScoringCommand"
```

**The mission file.** The mission (the problem to solve) is in a JSON file, apart from what is
tried (the evaluation plan, below) and from the settings of the server
([ADR-0022](docs/adr/0022-mission-file-and-evaluation-plan.md)). The same file serves the scoring
and the optimizer. Copy [`examples/mission.json`](examples/mission.json) and change its values:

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

| Field | Default | Meaning |
|-------|---------|---------|
| `searchArea.widthMeters` | **required** | Size of the search area towards the East (m), above 0 |
| `searchArea.lengthMeters` | **required** | Size of the search area towards the North (m), above 0; at most 10,000 km² in all |
| `seabedDepthMeters` | **required** | Depth of the flat seabed (m), above 0 |
| `dropPoint.eastMeters`, `dropPoint.northMeters` | **required** | Where the drone carrier drops the swarm, in metres from the south-west corner, inside the search area |
| `limitTimeHours` | **required** | How long the whole mission may last, from the first launch to the last recovery (h), from 1 s to one year |
| `lossRisk` | `none` | The risk of losing a drone: `none`, `low`, `medium`, `high` or `extreme` ([ADR-0012](docs/adr/0012-loss-risk-replaces-the-predator.md)) |
| `coverageThresholdPercent` | `95` | The share of the search area to cover before saying that the wreck is not there (above 0, up to 100; above 99, also set the stop coverage) |
| `stopCoveragePercent` | `99` | The coverage where the search stops, from the coverage threshold up to 100 |
| `noWreckSharePercent` | `20` | The share of the scenarios with no wreck in the search area, from 0 to less than 100: how much you doubt that the wreck is there |

The required fields have **no default value**: a score computed on values nobody chose would
mislead. A missing optional field takes its default, written in the logs. The whole file is
checked **before any simulation**: if it is wrong, nothing runs, the command ends with exit code 2
and lists **every** error at once, each with the field, the wrong value and what is expected:

```
Nothing was simulated: examples/mission.json has 2 errors:
  - coverageThresholdPercent: 950 is not valid, expected a percentage above 0 and up to 100
  - limitTimeHour: is not a field of the mission file, did you mean limitTimeHours?
```

An unknown field (a typo) is refused too. The old mission keys (`SWARM_SCORING_SEARCH_AREA_WIDTH`,
`swarm.scoring.limit-time-hours`…) are refused with the field that replaces them.

**The evaluation plan.** What is tried and how it is scored are in a second JSON file, given
with `SWARM_EVALUATION_PLAN_FILE` ([ADR-0022](docs/adr/0022-mission-file-and-evaluation-plan.md)).
The scoring and the optimizer read the same kind of file. A scoring needs a plan of **one** fleet
configuration: one drone carrier, one fleet, one version of a search pattern. The optimizer tries
every configuration of the plan. An example for a scoring,
[`examples/scoring-plan.json`](examples/scoring-plan.json):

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

| Field | Default | Meaning |
|-------|---------|---------|
| `fleets` | **required** | The fleets to try. Each fleet is written in full, with its `groups` |
| `fleets[].groups` | **required** | The groups of the fleet: today **one** group, a drone carrier and its drones. A fleet of several drone carriers, or of drones launched from the ship, will keep this format (#243) |
| `fleets[].groups[].droneCarrier` | **required** | The drone carrier, by its name in the drone catalog, for example `swarm-carrier` |
| `fleets[].groups[].drones` | **required** | For each drone model, the number of drones, for example `{ "side-scan-drone": 8, "hovering-drone": 2 }`. The drone carrier must carry them all |
| `searchPatterns` | **required** | The search patterns to try, each with the list of its versions (next table). Only the patterns written are tried |
| `simulationCount` | `300` | Number of simulations of each configuration, one for each scenario; more simulations give a narrower margin of error |
| `seed` | `42` | The seed of the scenarios: the same seed gives the same scenarios again |
| `successThresholdPercent` | `80` | For the optimizer: the lowest mission success probability accepted, fleets below it are not proposed |
| `safeDistanceMeters` | `10` | For the swarm behaviour: two detection drones closer than this are a near-collision. The same for every fleet of the plan, so their swarms compare fairly. 10 m is our own choice: a few lengths of a drone, well under the swath that keeps two Boids drones apart (100 m for the side-scan drone). We found no public figure for underwater drones |
| `forcedLosses` | see below | For the resilience test only: `minDrones`, `maxDrones`, `profiles`, `scenarioCount` ([Resilience test](#resilience-test-drones-lost-on-purpose), [ADR-0027](docs/adr/0027-fleet-resilience-with-forced-losses.md)) |

Each search pattern is a list of **versions**, and each version is tried as it is, with no
crossing: three versions of Boids give three configurations for each fleet. A version can have a
`name`, shown in the results. A setting left out keeps its default value.

| Pattern | Fields of a version | Meaning |
|---------|---------------------|---------|
| `boids` | `separationWeight`, `alignmentWeight`, `cohesionWeight`, `wanderWeight`, `boundaryRepulsionWeight`, `obstacleAvoidanceWeight` (weights, at least 0); `boundaryRepulsionRadiusMeters`, `obstacleAvoidanceRadiusMeters` (m, above 0) | Boids; a missing field keeps the full Boids of the code (separation 3, alignment 1.5, cohesion 1.5), not the weights of the live demo in `application.properties` ([ADR-0024](docs/adr/0024-graded-separation-and-three-boids-settings.md)). The radii of separation, alignment and cohesion are not here: they come from the drone catalog ([Boids rules](docs/01-boids-rules.md)) |
| `lawnmower` | `lineSpacingMeters`, `lineDirection` | The lawnmower, in parallel lines ([ADR-0017](docs/adr/0017-lawnmower-lines-in-pairs.md)): `[35, 85]` gives pairs (35 m within a pair, 85 m between two pairs), `[46]` regular lines; without this field, the spacings that fit the sonars of each fleet. `lineDirection`: `"southNorth"` or `"westEast"`; without it, the direction where the busiest drone has the shortest way ([ADR-0025](docs/adr/0025-lawnmower-line-direction.md)) |
| `lawnmowerSpread` | `lineSpacingMeters`, `lineDirection` | The same lines, in strips that spread out when a drone is gone ([ADR-0019](docs/adr/0019-spread-lawnmower-and-drone-messages.md)). `lineDirection` as for `lawnmower`, with the same default ([ADR-0026](docs/adr/0026-spread-lawnmower-line-direction.md)) |
| `antColony` | `markHalfLifeHours` | Ant colony: each drone avoids the places it believes searched ([ADR-0020](docs/adr/0020-ant-colony-one-map-per-drone.md)). The marks "searched" fade by half in this many hours; without this field, they never fade (a wreck does not move) |
| `antColonyBoids` | the fields of `boids`, `markWeight` (default `2`, at least 0), `markHalfLifeHours` | Ant colony + Boids: the drones flock with Boids and the marks push them towards the places not searched ([ADR-0021](docs/adr/0021-ant-colony-boids-marks-as-a-force.md)); a `markWeight` of `0` is Boids alone |

The plan is fully checked with the mission file, **before any simulation**: the errors of both
files are listed together, with exit code 2. The drone carriers and the drone models are looked
up in the catalog in the same list. A demo model (`demo-…`), a fleet too big for its drone
carrier, a fleet or a version written twice are refused:

```
Nothing was simulated: examples/evaluation-plan.json has 2 errors:
  - fleets[1].groups[0]: has 25 drones, but swarm-carrier carries 20
  - searchPatterns.boids[0].cohesionWeigth: is not a field of the evaluation plan file, did you mean cohesionWeight?
```

A plan of several configurations given to the scoring is refused, with each list to shorten. The
old keys of the scoring and of the optimizer (`SWARM_SCORING_FLEET`,
`swarm.optimizer.drone-counts`…) are refused with the field of the plan that replaces them. The
seed (`SWARM_SEED`), the Boids weights (`SWARM_BOIDS_*`) and the loss risk
(`SWARM_LOSS_RISK_LEVEL`) stay settings of the live demo: an evaluation does not read them, and
says so in a warning.

In each simulation the drone carrier launches the drones one by one at the drop point; they dive, search,
come back up in time to keep their energy reserve and to be recovered before the limit time
([ADR-0014](docs/adr/0014-drop-dive-ascent-and-recovery.md)). A simulation ends when the wreck is
detected, when the stop coverage is reached
([ADR-0015](docs/adr/0015-coverage-and-end-of-the-search.md)) or when every drone is back. It
gives the detection time, the coverage, the drones launched and their hours in the water, and the
estimated end of the mission, after the last recovery. A fleet that cannot fit in the limit time
is reported as "not possible".

The command ends with the **score**, the mission success probability. For the mission above:

```
mission success probability 34.3 % (103/300 scenarios, margin of error: 29.2 to 39.9 %)
| wreck found 103/240 | no wreck: coverage threshold reached 0/60, mean coverage 52.1 %
| estimated time 12.0 h (mean 7.9 h) | drones lost 0.00 | drones launched 10.0 | 80.8 h in the water
```

- A scenario is a success when the wreck is detected, or when there is none and the coverage
  reaches its threshold, with the last drone recovered before the limit time.
- The two values after the score are its margin of error: 300 scenarios do not give an exact
  probability. The true one lies between them 95 times out of 100.
- The estimated time is the one under which 9 successes out of 10 end. It is the real return of
  the fleet. When the drones search past the coverage threshold, the line also says how many more
  hours it took and up to which coverage.

On its own line after the score comes the **swarm behaviour** (#195). It says *why* a fleet
scores as it does, and never changes its score:

```
Swarm behaviour - 300 simulations | closest neighbour 90.7 m
| near-collisions 0.1 per simulation, 0.00 per drone-hour | spread 106.3 m | overlap 57.2 %
```

- **Closest neighbour**: the mean distance from each detection drone to its closest other drone.
- **Near-collisions**: how many times two detection drones came closer than the safe distance
  (`safeDistanceMeters`). A pair counts once when it enters the safe distance, not at every
  moment while it stays close. Per drone-hour, swarms of different sizes compare.
- **Spread**: how far the drones are from the centre of the swarm (a standard deviation, the
  same value as the cohesion spread of the live demo).
- **Overlap**: the share of the searched seabed that was searched more than once, on the grid of
  the coverage. A cell counts again when another drone sweeps it, or when the same drone comes
  back to it after more than a minute away. A cell that leaves the beam for a moment, when the
  heading wobbles, is still one pass.

Only the drones that search count: not the ones lost, diving, coming up or at the surface. The
drones are measured every 2 s of simulation time, so the scoring stays fast, and more often when
the safe distance is short or the drones fast: two drones flying head on cannot cross the safe
distance between two measures. The values are
computed for every search pattern: the lawnmower and the ant colony alone are the baseline to
judge the versions of Boids. In the example, the Boids drones gather into a tight school: about
90 m between two drones, the swath that keeps them apart (#245), so more than half of the
searched seabed is searched twice. Before #245 they never met (1.25 km between two drones, 26 %
of overlap) and the fleet scored 34.3 % instead of 18.3 %: the weights to search better are left
to the optimizer.

### Finding the best fleet (optimizer)

The **optimizer** tries many fleet configurations on the same mission and proposes three of them
([ADR-0018](docs/adr/0018-fleet-optimizer-first-version.md)). It reads the same mission file and an
evaluation plan (see above): it tries every fleet, on its drone carrier, with every version of
every search pattern. The example [`examples/evaluation-plan.json`](examples/evaluation-plan.json)
compares two drone carriers (`swarm-carrier`, 20 drones, and `large-swarm-carrier`, 40 drones),
two fleets each, two versions of Boids and two lawnmowers: 4 fleets × 4 versions = 16
configurations. Only the spacings written are tried: a lawnmower with no `lineSpacingMeters` takes
the spacings that fit the sonars of each fleet, nothing else. To also try the regular lines that
see the seabed twice (35 m for the side-scan sonar, #227), write them in another version, like
"seen twice" in the example.

```bash
SWARM_MISSION_FILE=examples/mission.json SWARM_EVALUATION_PLAN_FILE=examples/evaluation-plan.json mvn -pl swarm-server exec:java -Dexec.mainClass="fr.gakkel.swarmsimulator.swarmserver.scoring.OptimizerCommand"
```

Before the first simulation, the command logs the number of configurations and of simulations
(`16 fleet configurations x 300 simulations = 4800 simulations`). Above 30,000 simulations, it adds
a warning: the computation will take long. It starts anyway; the operator can stop it and shorten
the plan.

Every fleet is scored on the same scenarios, and the command logs one line per fleet, followed
by the line of its swarm behaviour (see above): this is where two versions of Boids show how
their swarms differ. In a terminal, a progress bar
below counts the simulations of all the fleets and shows the fleet being scored. Among the
fleets that reach the threshold, it proposes **the safest** (best success probability), **the
fastest** (shortest estimated time) and **the most economical** (fewest hours of drones in the
water). On a tie, the fleet that loses fewer drones. The fastest and the most economical fleets
are compared with the safest one, scenario by scenario, to say if the difference is real or may
be luck. When no fleet reaches the threshold, the command says so and shows the safest fleet
tried. For the mission above (20 fleets, 300 scenarios each, about 2 minutes on 12 cores):

```
Safest fleet - 20 x side-scan-drone on swarm-carrier, Boids "default" - mission success probability 94.7 % ... estimated time 12.0 h ... 81.9 h in the water
Fastest fleet - 20 x hovering-drone on swarm-carrier, lawnmower, lines every 109 m - mission success probability 90.0 % ... estimated time 5.2 h ...
  | against the safest fleet: better on 14 scenarios, worse on 28: a real difference
Most economical fleet - 10 x hovering-drone on swarm-carrier, lawnmower, lines every 109 m - mission success probability 86.7 % ... 35.8 h in the water
```

About the seed: the same seed gives the same starting positions and the same random
choices. The simulation still runs on the real clock (for example the respawn delay
after the predator), so two runs can drift apart over time. A simulation clock with a
`step(dt)` engine is planned before the optimizer (Step 2).

### Quick check (smoke plan)

The full evaluation plan takes minutes. To check in a few seconds that nothing is broken after a
change, run the **smoke plan**: one small fleet (5 side-scan drones on `swarm-carrier`), every
search pattern once with its default settings, 5 simulations each, on a 2 x 2 km mission
([`examples/smoke-mission.json`](examples/smoke-mission.json),
[`examples/smoke-plan.json`](examples/smoke-plan.json)): 25 simulations.

```bash
SWARM_MISSION_FILE=examples/smoke-mission.json SWARM_EVALUATION_PLAN_FILE=examples/smoke-plan.json mvn -pl swarm-server exec:java -Dexec.mainClass="fr.gakkel.swarmsimulator.swarmserver.scoring.OptimizerCommand"
```

Nothing is broken when the command logs `5 fleet configurations x 5 simulations = 25
simulations`, then one line for each search pattern, and ends with no error. Do not read its
numbers as a result: 5 simulations are too few to rate a fleet, and
the warning that no fleet reaches the success threshold is expected. The same check runs in
`mvn verify` (`SmokePlanTest`): every search pattern must run its 5 simulations and cover some of
the seabed.

### Resilience test (drones lost on purpose)

How well does a fleet configuration hold up when it loses drones (#234,
[ADR-0027](docs/adr/0027-fleet-resilience-with-forced-losses.md))? The `ResilienceCommand` reads
the same mission and plan files as the optimizer and tests every fleet configuration of the plan.
Each scenario runs once **without loss**, then once for each **loss case**, with the same seed:
its **twin**. The losses happen in the mission time of the run without loss, and the loss risk
of the mission is set to none during the test.

The `forcedLosses` part of the plan sets the test (all fields optional):

| Field           | Default      | Meaning                                                                 |
|-----------------|--------------|-------------------------------------------------------------------------|
| `minDrones`     | 1            | the fewest drones lost                                                  |
| `maxDrones`     | 3            | the most drones lost; a fleet that cannot keep one drone skips the case |
| `profiles`      | `["spread"]` | when: `start`, `middle`, `end` (one third of the mission) or `spread` (one loss in each slice) |
| `scenarioCount` | 100          | the scenarios of the test                                               |

```bash
SWARM_MISSION_FILE=examples/resilience-mission.json SWARM_EVALUATION_PLAN_FILE=examples/resilience-plan.json mvn -pl swarm-server exec:java -Dexec.mainClass="fr.gakkel.swarmsimulator.swarmserver.scoring.ResilienceCommand"
```

For each case the report gives the success probability with its margin of error, the **broken
successes** (scenarios that succeed without loss and fail with it), the mean coverage, the
**drop per lost drone** (in points of success) and a map of the search area that shows where
the coverage was lost (North at the top).

### Repository layout

| Path             | Role                                                          |
|------------------|---------------------------------------------------------------|
| `contracts/`     | `.proto` files + generated Java stubs (package `gakkel.swarm.v1`) |
| `swarm-server/`  | gRPC server, domain model, Boids simulation loop, unit tests  |
| `tests/`         | Module for end-to-end integration tests (empty for now)       |
| `unity-client/`  | Unity 6 (6000.4.6f1) / URP project — 3D viewer               |
| `docs/`          | Product, architecture, ADRs, deep dives, tech-debt snapshots  |

### Stack

- **Backend** — Java 21, Maven 3.9+, grpc-java, protobuf, SLF4J + Logback.
- **Viewer** — Unity 6 (6000.4.6f1, URP), gRPC C# client.
- **Tests** — JUnit 5, Mockito, AssertJ (about 200 unit tests and 3 end-to-end tests in `tests/`, run by CI on every push).

### Tests

```bash
# unit tests
mvn -pl swarm-server test

# full build (compile + tests, all modules)
mvn verify
```

### Going further

- [`docs/produit/project-write-up.md`](docs/produit/project-write-up.md) — one page on Step 2: the problem, the choices, the first numbers.
- [`docs/produit/persona-operateur.md`](docs/produit/persona-operateur.md) — the operator persona.
- [`docs/produit/glossaire.md`](docs/produit/glossaire.md) — the glossary (the words of the project).
- [`docs/architecture.md`](docs/architecture.md) — backend ↔ Unity flow, threading,
  frame remapping.
- [`docs/01-boids-rules.md`](docs/01-boids-rules.md) — the Boids rules.
- [`docs/02-grpc-contract.md`](docs/02-grpc-contract.md) — wire protocol reference.
- [`docs/03-unity-integration.md`](docs/03-unity-integration.md) — thread-safe gRPC
  bridge in Unity, cameras and keys.
- [`docs/04-seabed-bathymetry.md`](docs/04-seabed-bathymetry.md) — the real seabed and its data.
- [`docs/tech-debt/`](docs/tech-debt/) — tech-debt snapshots.
- [`CONTRIBUTING.md`](CONTRIBUTING.md) — how to contribute.

---

## Credits

- Craig W. Reynolds — *Flocks, Herds, and Schools: A Distributed Behavioral Model* (1987).
- Seabed bathymetry: IBCAO 5.2 (Jakobsson et al., 2024, [doi:10.1038/s41597-024-04278-w](https://doi.org/10.1038/s41597-024-04278-w)),
  included in the GEBCO Compilation Group (2026) GEBCO 2026 Grid
  (doi: [10.5285/4f68d5c7-45eb-f999e063-7086abc036fa](https://doi.org/10.5285/4f68d5c7-45eb-f999e063-7086abc036fa)),
  public domain. Not for navigation. Details: [`docs/04-seabed-bathymetry.md`](docs/04-seabed-bathymetry.md).

## License

[PolyForm Noncommercial 1.0.0](https://polyformproject.org/licenses/noncommercial/1.0.0) — see [`LICENSE`](LICENSE).
Copyright (c) 2026 Bourse Alexandre.

You may use, copy and modify this project for any **noncommercial** purpose
(personal use, study, research, teaching, evaluation). Commercial use requires
prior written permission from the author.

Versions published before this change remain available under the MIT license.
