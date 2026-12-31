# Gakkel — swarm simulator

> A drone mission system, starting with the search for a sunken wreck.
> This repository holds the simulation backend (Java) and the 3D viewer (Unity).

[![CI](https://github.com/gakkel-labs/swarm-simulator/actions/workflows/ci.yml/badge.svg)](https://github.com/gakkel-labs/swarm-simulator/actions)
[![License: PolyForm Noncommercial 1.0.0](https://img.shields.io/badge/License-PolyForm%20Noncommercial%201.0.0-blue.svg)](LICENSE)
[![Java](https://img.shields.io/badge/Java-21-orange.svg)](https://openjdk.org/projects/jdk/21/)

> Version française : [`README.fr.md`](README.fr.md)

![The Unity viewer: the swarm of drones above the seabed](docs/images/unity-swarm.jpg)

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

Step 1 (a nice Unity scene) is done, and Step 2 (find the best fleet configuration) is nearly
done: its demo is left. The same Java engine is used in two ways.

**Find the best fleet, before the mission.** From a mission file (search area, depth, drop point,
limit time), the backend simulates hundreds of missions for each fleet configuration:

- A **drone carrier** drops the detection drones one by one. They dive, search with their sonar,
  and come back up before the limit time.
- **Five search patterns** compete: Boids, the lawnmower (parallel lines), the spread lawnmower
  (the drones share the lines with short messages), the ant colony, and ant colony + Boids.
- The **score** is the mission success probability, on 300 scenarios that every fleet shares. The
  same seed gives the same result.
- The **optimizer** tries every fleet of a plan and proposes three: the safest, the fastest and
  the most economical.
- A **resilience test** loses drones on purpose, to see how well a fleet holds up.

On a search area of 4 x 4 km, 1,000 m deep, with a limit time of 12 h:

| Fleet | Success probability | Estimated time |
|---|---|---|
| Usual method: 10 side-scan drones, lawnmower | 93.7 % | 12.0 h |
| **Safest**: 10 side-scan drones, spread lawnmower | 96.7 % | 12.0 h |
| **Fastest**: 20 hovering drones, lawnmower | 90.7 % | 5.2 h |
| **Most economical**: 10 hovering drones, lawnmower | 86.7 % | 6.0 h |

These are ideal conditions: a flat seabed and no obstacles. What the numbers show, and their
limits: [the Step 2 write-up](docs/produit/project-write-up.md).

**Watch the swarm live, in Unity.** The backend simulates 20 drones that move as a group (Boids),
avoid obstacles and flee a predator. The viewer shows them above a real seabed (bathymetry of the
Gakkel Ridge):

- The **detailed view** shows 3D models (drones, a shark for the predator, a wreck, hydrothermal
  chimneys); the **simple view** (V key) shows plain shapes. Three cameras: overview, follow one
  drone, free.
- A **left-click places a target** (the "wreck"). The first drone that passes within 10 m of it
  detects it: the drone blinks and the screen shows which drone found it and after how many seconds.

What does **not** exist yet:

- No specialised drones: the Confirm and Intervene steps are not simulated.
- Unity does not replay a scored mission: it only shows the live Boids demo (Step 4).
- No control station: the mission is a JSON file and the optimizer is a command line (Step 3).
- No real conditions in the score: real seabed, current, navigation errors, false contacts
  (Step 3.5).

## The heart of the swarm: Boids

The project started from the **Boids** algorithm, invented by Craig Reynolds in 1986 to
animate flocks of birds. There is **no leader**: each drone only looks at its close
neighbours and follows three simple rules.

- **Separation:** don't get too close to your neighbours.
- **Alignment:** go in the same direction as your neighbours.
- **Cohesion:** stay close to the group.

From these local rules, a group behaviour emerges. This suits a drone swarm well: no
central brain, so losing one drone does not stop the others. Gakkel adds a few rules on top: avoid obstacles,
stay inside the search area, flee a predator, and a little random wandering (off by default).

The simulations also show its limit. A swarm that stays grouped is a poor searcher: with the same
10 side-scan drones, Boids finds the wreck far less often than the lawnmower, because the drones
search the same places. The spread lawnmower keeps the first idea of Boids, no leader and only
local decisions, and uses it to share the search area instead of staying together.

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
mvn install -DskipTests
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
- [ADR-0020](docs/adr/0020-ant-colony-one-map-per-drone.md) — **Ant colony with one map per
  drone**: each drone marks what it believes searched, from its own track and the legs the others
  announce (proposed).
- [ADR-0021](docs/adr/0021-ant-colony-boids-marks-as-a-force.md) — **Ant colony + Boids**: the
  marks are one more force, next to the Boids rules (proposed).
- [ADR-0022](docs/adr/0022-mission-file-and-evaluation-plan.md) — **Split the mission, the
  evaluation plan and the server settings**: the mission in a JSON file fully checked before any
  simulation, the fleets to try in an evaluation plan (#239), one source for each value (proposed).
- [ADR-0023](docs/adr/0023-boids-radii-from-the-modem-and-the-sonar.md) — **Boids radii taken from
  the equipment**: the acoustic modem for alignment and cohesion, the search sensor for separation
  (proposed).
- [ADR-0024](docs/adr/0024-graded-separation-and-three-boids-settings.md) — **A separation that
  grows as the neighbour gets closer**, and three Boids settings: full, dispersion, live demo
  (proposed).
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
- [ADR-0029](docs/adr/0029-recover-drones-on-their-planned-station.md) — **Recover each drone on the
  station that the plan keeps for it**: a fleet that fits is always recovered within the limit time
  (proposed).

### Configuration

All runtime parameters are read **once at startup**, in this order:
**environment variable → `application.properties` → built-in default**.

```bash
# examples
SWARM_PORT=50052 mvn -pl swarm-server exec:java -Dexec.mainClass="…server.SwarmServer"
SWARM_SEED=12345 SWARM_DRONE_COUNT=40 mvn -pl swarm-server exec:java -Dexec.mainClass="…"
```

| Variable | Property | Default | Meaning |
|----------|----------|---------|---------|
| `SWARM_PORT` | `swarm.port` | `50051` | gRPC listen port |
| `SWARM_DRONE_COUNT` | `swarm.drone-count` | `20` | Number of `demo-side-scan-drone` drones in the swarm, when `SWARM_FLEET` is not set |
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

### Scoring and optimizer

The scoring rates one fleet configuration; the optimizer rates every configuration of a plan and
proposes three. Both read a mission file and an evaluation plan, in JSON:

```bash
SWARM_MISSION_FILE=examples/mission.json SWARM_EVALUATION_PLAN_FILE=examples/evaluation-plan.json mvn -pl swarm-server exec:java -Dexec.mainClass="fr.gakkel.swarmsimulator.swarmserver.scoring.OptimizerCommand"
```

The fields of both files, how to read a score, the quick check and the resilience test:
[`docs/scoring.md`](docs/scoring.md).

### Repository layout

| Path             | Role                                                          |
|------------------|---------------------------------------------------------------|
| `contracts/`     | `.proto` files + generated Java stubs (package `gakkel.swarm.v1`) |
| `swarm-server/`  | gRPC server, domain model, simulation engine, scoring and optimizer, unit tests |
| `tests/`         | End-to-end tests: the real server and a real gRPC client        |
| `unity-client/`  | Unity 6 (6000.4.6f1) / URP project — 3D viewer               |
| `docs/`          | Product, architecture, ADRs, deep dives, tech-debt snapshots  |

### Stack

- **Backend** — Java 21, Maven 3.9+, grpc-java, protobuf, SLF4J + Logback.
- **Viewer** — Unity 6 (6000.4.6f1, URP), gRPC C# client.
- **Tests** — JUnit 5, Mockito, AssertJ (about 1,300 unit tests and 3 end-to-end tests in `tests/`, run by CI on every push).

### Tests

```bash
# unit tests
mvn -pl swarm-server test

# full build (compile + tests, all modules)
mvn verify
```

### Going further

- [`docs/produit/project-write-up.md`](docs/produit/project-write-up.md) — one page on Step 2: the problem, the choices, the numbers.
- [`docs/scoring.md`](docs/scoring.md) — score a fleet, find the best one, test its resilience.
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
