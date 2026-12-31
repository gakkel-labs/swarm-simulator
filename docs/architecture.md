# Architecture — Gakkel swarm simulator

[Français](architecture.fr.md)

> How the Java backend and the Unity viewer work together today (end of Step 2).

---

## 1. Overview

Two independent processes talk over **gRPC**:

- **Java backend** (`swarm-server`): the only authority on the simulation. It holds the world,
  runs the Boids rules at 30 Hz and sends a `WorldState` 20 times per second.
- **Unity viewer** (`unity-client`): display only. It receives the `WorldState` and moves the
  drones on screen. It sends one command: `PlaceTarget`, when the operator clicks.

```mermaid
flowchart LR
    subgraph Backend["Java backend (swarm-server)"]
        SIM[SimulationLoop<br/>30 Hz tick]
        WORLD[(World<br/>drones, obstacles,<br/>predator, target)]
        BCAST[SwarmObserverImpl<br/>broadcaster 20 Hz]
        CTRL[SimulationControlImpl<br/>PlaceTarget RPC]
        SIM -->|writes| WORLD
        WORLD -->|reads| BCAST
        CTRL -->|sets target| WORLD
    end

    subgraph Unity["Unity viewer"]
        RECV[WorldStateReceiver<br/>background Task]
        DISP[MainThreadDispatcher<br/>ConcurrentQueue]
        VIZ[SwarmVisualizer<br/>+ Target/PredatorRenderer]
        PLACE[TargetPlacer<br/>left click]
        RECV -->|Enqueue| DISP
        DISP -->|each frame| VIZ
    end

    BCAST ==>|stream WorldState 20 Hz| RECV
    PLACE -.->|PlaceTarget unary| CTRL
```

Why this split: [ADR-0001 — gRPC streaming](adr/0001-grpc-streaming.md),
[ADR-0002 — no Spring Boot](adr/0002-no-spring-boot-for-mvp.md),
[ADR-0003 — minimal 3D assets](adr/0003-minimal-3d-assets.md) and
[ADR-0006 — detailed and simple view](adr/0006-detailed-and-simple-view.md).

The operator's control station (web) lives in its own repository,
[mission-console](https://github.com/gakkel-labs/mission-console), and starts in Step 3
([ADR-0005](adr/0005-mission-console-replaces-fleet-dashboard.md)).

---

## 2. Module layout

### Backend — Maven multi-module

Root `pom.xml` (`fr.gakkel.swarmsimulator:swarm-simulator:0.1-SNAPSHOT`, packaging `pom`) with 3 modules:

| Module          | Role                                                | Depends on     |
|-----------------|-----------------------------------------------------|----------------|
| `contracts/`    | `.proto` files + generated Java stubs (proto3)      | —              |
| `swarm-server/` | gRPC server, domain, Boids simulation loop          | `contracts`    |
| `tests/`        | End-to-end tests (`SwarmServerEndToEndTest`: real server on a free port, real gRPC client) | `swarm-server` |

Main versions in the root POM: Java **21**, gRPC **1.81.0**, Protobuf **3.25.5**,
JUnit **5.10.2**, Mockito **5.23.0**, SLF4J **2.0.13**, Logback **1.5.32**.

### Backend — packages

```
fr.gakkel.swarmsimulator.swarmserver
├── config         # Settings (server): env vars → application.properties → defaults;
│                  # EvaluationSettings (read when a scoring or the optimizer starts), JsonMissionFile
│                  # and JsonEvaluationPlanFile (the two JSON files of ADR-0022)
├── domain         # Agent, AgentType, World, Vector3D, LossRiskLevel, Predator (demo only), PredatorConfig,
│                  # Motion (position + velocity), Target, Obstacle, TriggerSource, BoidsConfig,
│                  # Scenario, EndConditions, SimulationEvent (domain events), SearchArea, Mission,
│                  # EvaluationPlan and SearchPatternVersion (what an evaluation tries),
│                  # SeabedCoverage (grid of the covered seabed), ResourcesUsed
│   └── onboard    # what runs in the drone: OnboardSoftware, DroneKnowledge, SensorMeasure,
│                  # DroneIdentity, SearchPattern, BoidsSearchPattern, BoidsRules,
│                  # LawnmowerSearchPattern, AscentDecision, PlannedAscent
├── simulation     # Simulation (the engine), SimulationProfile, SimulationResult, DemoOptions,
│                  # PerfectKnowledge (what each drone knows), SimulatedSensors (what its sonar gives),
│                  # WorldFactory, SimulationLoop, SimulationService,
│                  # SimulationConstants, FlockingDiagnostician,
│                  # DiagnosticsConfig, CohesionMetric (sliding-window spread), CohesionCsvExporter,
│                  # SwarmBehaviour (how the swarm behaved in one run), SwarmSample, NearCollisionCounter
├── evaluation     # ScenarioSet (the common scenarios), Scoring (one fleet on these scenarios),
│                  # Score (mission success probability, margin of error, estimated time),
│                  # SwarmBehaviourSummary (the swarm behaviour of every simulation, next to the score),
│                  # FleetsToTry and PlanFleets (the fleet configurations of the plan), RatedFleet,
│                  # ScenarioSuccesses, FleetComparison (real difference or luck), ProposedFleets
├── scoring        # ParallelScoring (simulations side by side, on their own threads), ScoringCommand (main),
│                  # FleetOptimizer (every fleet on the same scenarios), OptimizerCommand (main)
└── server         # SwarmServer (main), SwarmServerBootstrap (wiring), SwarmObserverImpl,
                   # SimulationControlImpl, PingServiceImpl, WorldStateBuilder, CoordinateConversions
```

The **predator** only exists in the live demo. In the engine, drones are lost through the
**loss risk** (`LossRiskLevel`, see [ADR-0012](adr/0012-loss-risk-replaces-the-predator.md) and the
[glossary](produit/glossaire.md)).

### Engine — events and end of a run

`Simulation.step()` returns what happened in the step, as domain events (`SimulationEvent`):
`TargetDetected`, `DroneLost` (loss risk or demo predator), `DroneRespawned`, `RunEnded`. The
engine writes no log: the live loop logs the events, and the score counts them.

The same engine runs in two ways ([ADR-0013](adr/0013-simulation-events-and-end-of-a-run.md)):

| | Live demo (Unity), profile `demo` | Scoring simulation (score, optimizer), profile `scoring` |
|---|---|---|
| Wreck | placed by a click, during the run | set by the `Scenario`, or none |
| End | never (`EndConditions.never()`) | wreck detected, stop coverage reached ([ADR-0015](adr/0015-coverage-and-end-of-the-search.md)), limit time, or no drone left |
| Demo options | predator, respawn and three obstacles (`DemoOptions` from the settings) | none (`DemoOptions.none()`): open, flat seabed |
| Flocking diagnostics, CSV | in `SimulationLoop` | not run |

### Backend — dependency rule

The domain is plain Java at the center. The simulation engine only uses the domain.
The adapters, which talk to the outside world, stay around them: `server` (gRPC and the
generated contract), `config` (JSON files, environment variables) and `scoring` (the threads that
run the simulations of a scoring, and its command). Between the two, `evaluation` judges a fleet
from many simulations: it uses the engine, and the engine does not know it. Arrows always point
inward.

```mermaid
flowchart TB
    SERVER[server<br/>gRPC, contract] --> SIMULATION[simulation<br/>engine]
    CONFIG[config<br/>JSON, env vars] --> SIMULATION
    SERVER --> DOMAIN[domain<br/>plain Java]
    SERVER -->|wiring at start| CONFIG
    CONFIG --> DOMAIN
    SIMULATION --> DOMAIN
    EVALUATION[evaluation<br/>scenarios, score] --> SIMULATION
    EVALUATION --> DOMAIN
    SCORING[scoring<br/>threads, command] --> EVALUATION
    SCORING --> SIMULATION
    SCORING --> CONFIG
    SCORING --> DOMAIN
```

An ArchUnit test checks this rule in every `mvn verify` (so in CI):
[`ArchitectureTest`](../swarm-server/src/test/java/fr/gakkel/swarmsimulator/swarmserver/ArchitectureTest.java).
Its rules are grouped by theme (domain, onboard, engine, evaluation, scoring, adapters):

- `domain` depends on no other package of the server;
- `domain.onboard`, the software of a drone, uses only a short list of domain classes: neither the
  world, the wreck, nor the true drones (#216,
  [ADR-0016](adr/0016-what-the-engine-knows-and-what-a-drone-knows.md)). Every search pattern is in
  it. `OnboardRulesTest` checks that the rule catches a pattern that cheats;
- `simulation` depends neither on `evaluation`, nor on `server`, nor on `config`, nor on `scoring`;
- `evaluation` depends neither on `server`, nor on `config`, nor on `scoring`, and follows the
  same rules as the engine below (threads, random, clock, `StrictMath`);
- `domain` and `simulation` use neither gRPC, Protobuf, Spring, nor threads
  (`Thread`, any `Executor`, `Executors`, `CompletableFuture`);
- `domain` and `simulation` use no unseeded random (`UUID.randomUUID`, a generator built with no
  seed such as `new Random()`, `Math.random`, `ThreadLocalRandom`, `Collections.shuffle(list)`)
  and do not read the computer clock (`System.currentTimeMillis` / `nanoTime`, any `now()` of
  `java.time` without a given `Clock`, `Clock.systemUTC`…), so the same seed gives the same
  result (#206). Method references such as `UUID::randomUUID` are caught too;
  `DeterminismRulesTest` checks that the rules catch each of these;
- `domain` and `simulation` call `StrictMath`, not `Math`, for the non-exact functions
  (`exp`, `log`, `sin`, `cos`, `atan2`, `hypot`…), so the result is the same on every JVM (#206);
- `scoring` follows the same rules on random and `StrictMath`, so the score of a fleet
  configuration is the same for the same seed. It may read the computer clock, but only to show
  the progress and the computation time (#206);
- only `server` uses the classes generated from the contract;
- `config` depends neither on `server`, nor on `evaluation`, nor on `scoring` (they use `config` to wire themselves at start);
- there is no cycle between packages.

Known exception: `SimulationLoop` (the live clock that paces the simulation for Unity) uses a
scheduler. It will move out of the engine in issue #186. The cohesion CSV it writes gets the
computer time from a `Clock` that `server` gives to `CohesionCsvExporter` (#206).

### Unity — scripts

```
unity-client/Assets/
├── Scripts/
│   ├── Grpc/
│   │   ├── WorldStateReceiver.cs     # opens the stream, retries after 3 s if the server is down
│   │   ├── MainThreadDispatcher.cs   # ConcurrentQueue<Action>, emptied each frame
│   │   ├── TargetPlacer.cs           # left click → PlaceTarget
│   │   ├── GrpcConnectionTest.cs     # checks the server can be reached
│   │   └── Generated/                # C# code made by contracts/generate-csharp.ps1 (do not edit)
│   ├── Visualization/
│   │   ├── SwarmVisualizer.cs        # one GameObject per drone; keys V and B
│   │   ├── DetailedView.cs           # shared switch detailed / simple view (ADR-0006)
│   │   ├── TargetRenderer.cs         # the target (wreck)
│   │   ├── PredatorRenderer.cs       # the predator
│   │   ├── HydrothermalChimney.cs    # obstacles in the detailed view
│   │   ├── SeabedTerrain.cs          # real seabed from IBCAO bathymetry
│   │   ├── SeabedRocks.cs            # rocks on the seabed
│   │   ├── UnderwaterAtmosphere.cs   # fog, light, bloom
│   │   ├── CausticsTexture.cs        # light patterns on the seabed
│   │   ├── MarineSnow.cs             # particles in the water
│   │   ├── GroupDetector.cs          # finds the groups of drones for the HUD
│   │   ├── SimulationUI.cs           # text HUD
│   │   ├── CameraController.cs       # overview, follow and free cameras
│   │   └── CoordinateUtils.cs        # the only C# place that swaps axes
│   └── Rotator.cs
└── Editor/
    └── SeabedTextureImporter.cs      # import settings of the seabed textures
```

The scene is `Assets/Scenes/SampleScene.unity`. Keys and cameras:
[Unity integration §9](03-unity-integration.md#9-cameras-and-controls).
Seabed data: [seabed bathymetry](04-seabed-bathymetry.md).

---

## 3. Backend lifecycle

`SwarmServer.main()` reads the settings (`Settings.load()`) and gives them to
`SwarmServerBootstrap.create(settings)`, which builds everything.

```mermaid
flowchart TD
    MAIN[SwarmServer.main]
    SET[Settings.load<br/>env → properties → defaults]
    BOOT[SwarmServerBootstrap.create]
    W[World 100 x 100 x 50<br/>20 drones, seed 42]
    SIMEX[ScheduledExecutor sim-loop<br/>1 daemon thread]
    SIM[SimulationLoop<br/>every 33 ms]
    BCASTEX[ScheduledExecutor swarm-broadcaster<br/>1 daemon thread]
    OBS[SwarmObserverImpl<br/>every 50 ms]
    GRPC[gRPC ServerBuilder<br/>port 50051]
    HOOK[Runtime ShutdownHook]

    MAIN --> SET --> BOOT
    BOOT --> W
    BOOT --> SIMEX --> SIM --> W
    BOOT --> BCASTEX --> OBS --> W
    BOOT --> GRPC
    GRPC --> OBS
    GRPC --> CTRL2[SimulationControlImpl]
    GRPC --> PING[PingServiceImpl]
    GRPC --> REFL[ProtoReflectionServiceV1]
    MAIN --> HOOK
```

All settings and their defaults: [README — Configuration](../README.md#configuration).

Three groups of threads work at the same time:

1. **`sim-loop`** (1 daemon thread) runs `SimulationLoop.tick()` every **33 ms**
   (`TICK_RATE_HZ = 30`). It moves the drones and the predator, and removes or adds drones.
2. **`swarm-broadcaster`** (1 daemon thread) runs `SwarmObserverImpl.broadcast()` every
   **50 ms** (`STREAM_RATE_HZ = 20`). It reads the `World`, builds the message with
   `WorldStateBuilder` and sends it to every subscriber that is ready (gRPC flow control:
   a slow client skips a frame). `SwarmServerBootstrap` calls `SwarmObserverImpl.start()`; the
   constructor starts nothing, which keeps tests simple.
3. **gRPC threads** handle the incoming calls (`SubscribeWorldState`, `PlaceTarget`, `SendPing`).

### Sharing the World between threads

No lock. Each piece of shared state uses the lightest safe tool:

- `World.agents` and `World.obstacles` are **`CopyOnWriteArrayList`**: a reader always walks a
  stable copy, even when a drone is removed at the same time.
- `World.predator` and `World.target` are `volatile`.
- `Agent.position` and `Agent.velocity` are `volatile Vector3D` (an immutable record).
- The target detection uses an `AtomicReference`: only the first drone wins.

Each drone is always whole, but one `WorldState` can mix drones from two ticks next to each
other. This is invisible at 20 Hz. Details and the limits:
[ADR-0008 — share the World without locks](adr/0008-shared-world-concurrency.md).

---

## 4. gRPC contract

All `.proto` files are in [`contracts/src/main/proto/`](../contracts/src/main/proto/).
Full reference: [gRPC contract](02-grpc-contract.md).

| Service             | RPC                       | Kind              | Role                                  | Proto package |
|---------------------|---------------------------|-------------------|---------------------------------------|---------------|
| `SwarmObserver`     | `SubscribeWorldState`     | server-streaming  | Push `WorldState` at 20 Hz            | `gakkel.swarm.v1` |
| `SimulationControl` | `PlaceTarget`             | unary             | Place the target (see ADR-0004)       | `gakkel.swarm.v1` |
| `PingService`       | `SendPing`                | unary             | Health check                          | `gakkel` |

Main messages (`swarm_observer.proto`):

```
Vec3            { float x, y, z }                          # NED, meters
AgentType       enum { UNSPECIFIED, EXPLORER, SPECIALIST, CARRIER }
AgentState      { string id (UUID), AgentType type, Vec3 position_xyz, Vec3 velocity_mps }
Obstacle        { Vec3 position_xyz, float radius_m }
PredatorState   { string id, Vec3 position_xyz, Vec3 velocity_mps }    # the predator
WorldState      { int64 timestamp_unix_ms,
                  repeated AgentState agents,
                  repeated Obstacle obstacles,
                  repeated PredatorState predators,
                  SearchStatus search_status,
                  float sensor_radius_m,
                  float cohesion_spread_m }
SearchStatus    { bool target_placed, Vec3 target_position,
                  float elapsed_sim_s, TargetFoundEvent found_event }
```

### Coordinate frames

The backend, the wire and Unity do **not** use the same axes:

| | X | Y | Z |
|---|---|---|---|
| Backend | East | Up | North |
| Contract (NED) | North | East | Down |
| Unity | East | Up | North |

Each side converts in one place only: `CoordinateConversions` in Java, `CoordinateUtils` in C#.
Details: [ADR-0007 — coordinate frames](adr/0007-coordinate-frames.md).

---

## 5. The simulation tick

```mermaid
sequenceDiagram
    participant Exec as sim-loop executor
    participant Loop as SimulationLoop
    participant Sim as Simulation
    participant Drone as OnboardSoftware (Boids)
    participant World as World
    participant Predator as Predator (demo only)

    loop every 33 ms
        Exec->>Loop: tick()
        Loop->>Sim: step(1/30 s)
        Sim->>World: copy the drone list
        Sim->>Drone: steer(what the drone knows) for each drone
        Drone-->>Sim: sum of the 7 rules
        Sim->>World: move each drone (speed limit, obstacles, walls)
        Sim->>Predator: update, try to catch a drone (respawn after 5 s)
        Sim->>Drone: reportsContact(sonar measure) while the target is not found (sensor radius 10 m)
        Sim-->>Loop: events of the step (target detected, drone lost...)
        Loop->>Loop: log the events, cohesion metric, CSV every 1 s, diagnostics every 5 s
    end
```

All forces are computed from the same copy before any drone moves, so the order of the drones
does not change the result. Details: [`SimulationLoop.java`](../swarm-server/src/main/java/fr/gakkel/swarmsimulator/swarmserver/simulation/SimulationLoop.java)
and the [Boids rules](01-boids-rules.md).

---

## 6. The Unity side (threads)

Unity lets **only the main thread** touch the scene. The gRPC stream arrives on a .NET
background thread, so a bridge is needed. Full pattern:
[Unity integration](03-unity-integration.md).

```mermaid
sequenceDiagram
    participant Server as swarm-server
    participant Net as .NET background thread
    participant Queue as ConcurrentQueue
    participant Main as Unity main thread
    participant Viz as SwarmVisualizer

    loop 20 Hz
        Server-->>Net: WorldState
        Net->>Queue: Enqueue(() => OnWorldStateReceived(ws))
    end

    loop every frame (~60 Hz)
        Main->>Queue: run all waiting actions
        Main->>Viz: OnWorldStateReceived(ws)
        Viz->>Viz: update Transforms
    end
```

If the server goes down (`StatusCode.Unavailable`), the receiver tries again after 3 s.

---

## 7. Frequencies

| Loop                                       | Frequency | Period   | Thread                          |
|--------------------------------------------|-----------|----------|---------------------------------|
| `SimulationLoop.tick`                      | 30 Hz     | 33 ms    | `sim-loop` (1 daemon)           |
| `SwarmObserverImpl.broadcast`              | 20 Hz     | 50 ms    | `swarm-broadcaster` (1 daemon)  |
| Unity `MainThreadDispatcher`               | ~60 fps   | ~16 ms   | Unity main thread               |

These loops only pace the live demo. The engine itself runs on a simulation clock: each
`step(dt)` moves the time by a fixed step, 1/30 s for the demo and 1 s for the scoring, which runs
as fast as possible. So the same seed gives the same result
([ADR-0010](adr/0010-sorted-drone-list.md)).

---

## 8. Going further

- [ADR-0001 — gRPC streaming](adr/0001-grpc-streaming.md)
- [ADR-0002 — no Spring Boot for the MVP](adr/0002-no-spring-boot-for-mvp.md)
- [ADR-0003 — minimal 3D assets](adr/0003-minimal-3d-assets.md)
- [ADR-0004 — operator-triggered target placement](adr/0004-target-placement-operator-triggered.md)
- [ADR-0005 — mission-console](adr/0005-mission-console-replaces-fleet-dashboard.md)
- [ADR-0006 — detailed and simple view](adr/0006-detailed-and-simple-view.md)
- [ADR-0007 — coordinate frames](adr/0007-coordinate-frames.md)
- [ADR-0008 — share the World without locks](adr/0008-shared-world-concurrency.md)
- [ADR-0009 — storage and offline operation](adr/0009-storage-and-offline-operation.md)
- [ADR-0010 — drones sorted by id, no optimisation yet](adr/0010-sorted-drone-list.md)
- [ADR-0011 — realistic scale, drone specification and sensors](adr/0011-model-assumptions-and-scale.md)
- [ADR-0012 — loss risk, predator for the demo only](adr/0012-loss-risk-replaces-the-predator.md)
- The later ADRs (0013 and up): [README](../README.md#why-these-choices--adrs)
- [Scoring and optimizer](scoring.md)
- [Boids rules](01-boids-rules.md) · [gRPC contract](02-grpc-contract.md) ·
  [Unity integration](03-unity-integration.md) · [Seabed bathymetry](04-seabed-bathymetry.md) ·
  [Sonar detection](05-sensor-detection.md)
- [Tech debt, 2026-11-22](tech-debt/tech-debt-2026-11-22.md) (earlier snapshots: [2026-05-21](tech-debt/tech-debt-2026-05-21.md), [2026-05-25](tech-debt/tech-debt-2026-05-25.md))
