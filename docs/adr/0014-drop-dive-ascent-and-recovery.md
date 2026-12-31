# ADR-0014: Drop the swarm from a drone carrier, plan only what the drone carrier decides, simulate the rest

[Français](0014-drop-dive-ascent-and-recovery.fr.md)

## Status
Proposed
Date: 2026-11-28
Partly superseded by [ADR-0029](0029-recover-drones-on-their-planned-station.md): each drone is recovered on the station that the plan keeps for it, not on the first free one.

Partly supersedes [ADR-0011](0011-model-assumptions-and-scale.md) and
[ADR-0013](0013-simulation-events-and-end-of-a-run.md) (see "What changes in ADR-0011 and
ADR-0013").

## Context
Today the drones of a scoring start at random points in the whole volume of water, and a run
ends at the shortest endurance of the fleet. At sea, a mission takes much longer than the search
itself (issue #178):

1. the drone carrier launches the drones one by one;
2. each drone dives to its working altitude (about 16 min for 1,000 m at 1 m/s);
3. it searches;
4. it comes back up early enough to reach the surface with an **energy reserve**;
5. the drone carrier recovers the drones one by one, and the mission ends after the last
   recovery.

A scoring that leaves out the drop, the dive, the ascent and the recovery is too optimistic, and
it cannot tell a fleet that fits in the limit time of the mission from one that does not.

Published values are rare ([research of 2026-11-26](../drone-catalog.md#where-the-values-of-the-scoring-catalog-come-from)):

| Value | Published | Source |
|---|---|---|
| Dive speed | 0.9 m/s measured, 1.0 m/s specified | Autosub6000 (McPhail, NOC 2008; JC044, 2010) |
| Ascent speed | 1.5 m/s measured and specified (1.3 to 1.7 m/s on figure 5) | Autosub6000 |
| Launch time | about 120 s per drone | ALARS, an automated launch and recovery ramp |
| Recovery time | none published | builders only say "fast" or give a sea state limit |
| Drift during the dive | 848 m North, 368 m West over 4,600 m | Autosub6000 |

The product also moved since ADR-0011: the swarm of Gakkel is meant to be made of **small drones
with 4 thrusters** (#196), which turn almost on the spot, and not only of torpedo-shaped drones.

## Decision

### 1. A drone carrier sheet, launch and recovery times in the drone specification
- A **drone carrier sheet** (`DroneCarrierSpecification`) gives the model, the **capacity** and
  two independent numbers: **launch stations** and **recovery stations** (1 and 1 in Step 2).
  It is kept in the same drone catalog file as the drones, in a `droneCarriers` list: the
  catalog moves to a database at Step 3 anyway, and the drone carrier and its drones are chosen
  together.
- The **launch time** and the **recovery time** belong to the **drone specification**
  (`LaunchAndRecovery`): a small drone is quicker to handle than a two-tonne torpedo lifted by a
  crane, and a fleet can mix models.
- The drone specification gets an **energy reserve** (`energyReservePercent`, 15% in the scoring
  catalog), and two vertical speeds instead of one: **dive speed** and **ascent speed**.
- The **max turn rate** stays a value of each drone model, never a rule of the engine: a torpedo
  turns slowly, a drone with 4 thrusters almost on the spot.

Scoring catalog values: dive 1.0 m/s, ascent 1.5 m/s (Autosub6000), launch 120 s (ALARS),
recovery 20 min and reserve 15% (**hypotheses**), drone carrier `swarm-carrier` of 20 drones with
1 launch station and 1 recovery station (**hypothesis**).

### 2. The drone carrier belongs to the fleet; the drop point and the limit time to the mission
In the glossary, a fleet is a drone carrier and its swarm. So `FleetConfiguration` holds the
drone carrier (empty only for the live demo), and refuses more drones than it carries. The
**drop point** and the **limit time** are set by the operator: they belong to the `Mission`. The
limit time runs from the first launch to the last recovery. A scoring needs all three, with **no
default value** (#177): `SWARM_SCORING_DRONE_CARRIER`, `SWARM_SCORING_DROP_POINT`,
`SWARM_SCORING_LIMIT_TIME_HOURS`.

### 3. Plan only what the drone carrier decides, simulate the rest
- **Computed in advance**, because it only depends on the drone carrier and the fleet: the
  **launch time of each drone**, and its **latest time to be at the surface**, so that every
  recovery still ends before the limit time.
- **Simulated step by step**, because it is physics: each drone has a **phase** (on board, dive,
  search, ascent, at the surface), a small state machine. The dive and the ascent move at the
  speeds of the drone specification. Only the search phase uses the search pattern (Boids, in
  the horizontal plane, as ADR-0011 says) and the sonar.
- **The decision to come back up** goes through a small interface (`AscentDecision`): "must this
  drone start its ascent now?". In Step 2 the answer is yes when the latest time to be at the
  surface, minus the time to come up from the current depth, is reached, or when the energy left
  (constant drain) only covers the reserve and the ascent. With a real seabed (#188) and a real
  energy use (#197), this implementation is replaced; the engine does not change.
- A **recovery queue** (`RecoveryQueue`, a pure function) gives the **estimated end of the
  mission**: each drone is recovered as soon as it is at the surface and a recovery station is
  free, with its own recovery time. A drone lost on the way is not recovered.
- A **fleet that cannot fit** in the limit time (launches, dive, ascent and recoveries take more
  than the limit time) gives a result "configuration not possible", with the reason, instead of
  a crash: the optimizer (#83) will try such fleets.
- How the drones enter, move in and leave the water is chosen by an object at creation
  (`DroneOperations`), like the demo options of ADR-0013, instead of testing "is it the demo?"
  at every step: `FreeFlightOperations` (free 3D flight, for the live demo, which does not
  change) and `CarrierOperations` (launch, dive, search, ascent, surface, for a scoring).
- While it searches, a drone keeps its cruise speed (a torpedo needs speed to steer) and turns
  towards the wish of the search pattern, never faster than its max turn rate. Only the
  horizontal part of the wish counts. At the edge of the search area it stays on the edge until
  the search pattern turns it back. Its sonar only works in this phase, and the search pattern
  only sees the drones that search: the swarm does not flock with a drone that dives or comes up.
- A run ends when the wreck is detected, when every drone launched is back at the surface or
  lost (`ALL_DRONES_BACK`), or at the limit time; a fleet that does not fit ends at once
  (`CONFIGURATION_NOT_POSSIBLE`). New events: `DroneLaunched`, `AscentStarted`, `DroneSurfaced`.

### 4. Two times for a run
A run keeps the time the wreck is detected (step Detect) **and** the estimated end of the mission
(last recovery). Detecting the wreck no longer ends the mission: the drones still have to come
back up and be recovered.

### 5. What changes in ADR-0011 and ADR-0013
| Earlier decision | Now |
|---|---|
| ADR-0011: one "dive and ascent speed" of 0.5 m/s | two speeds, 1.0 and 1.5 m/s (Autosub6000) |
| ADR-0011: "Energy: fixed endurance; a battery model would change little for the score" | constant drain only for Step 2, with an energy reserve; energy use is expected to matter a lot, a real model comes with #197 |
| ADR-0011: "Drone carrier: none in Step 2" | a drone carrier that does not move, from Step 2 |
| ADR-0011: ascent "at the end of the endurance or of the mission" | ascent decided to keep the energy reserve and fit every recovery in the limit time |
| ADR-0011: the drop point is computed from the search area | the operator sets the drop point in the mission; several drop points come with #198 |
| ADR-0011: sea state is a second-order effect | wrong for recovery: above a given sea state no drone can be recovered (#199) |
| ADR-0011: no current | the current moves a drone while it dives (#199) |
| ADR-0011: profile `batch`, default search area of 7 x 7 km | the code says `scoring`, and #177 removed every default search area |
| ADR-0013: a run ends when the wreck is detected; the limit time covers the search | the limit time covers the whole mission, recovery included; a run keeps the detection time and the estimated end |

## Consequences
+ A score (#82) counts the real time of a mission, from the first launch to the last recovery.
+ A fleet too big for the drone carrier or for the limit time is seen as such.
+ A real seabed (#188), a real energy use (#197), several drop points (#198) and the sea state
  (#199) plug in without rewriting the engine: they change a plan or an implementation of
  `AscentDecision`, not the phases.
+ Every hypothesis is written with its source, or marked as a hypothesis.
- The scoring results change: the drones start at the drop point, so the seed no longer draws
  their starting positions and their ids change. No score has been saved yet.
- More values in the drone catalog, and the catalog file format changes: a catalog written
  before this ADR must split its vertical speed and add the new fields.
- About 8 hours of work instead of 4: #178 is split into two pull requests (specifications and
  catalog first, then the phases).

Hypotheses of Step 2: one drop point that does not move, drones dive straight down (no current),
each drone dives only once (no relaunch after recharging, 6 to 8 h), launch and recovery always
possible (no sea state limit), constant energy drain, and no loss risk during the launch and the
recovery: the loss risk only applies to a drone in the water, although launch and recovery are
the riskiest phases ([loss risk research](../loss-risk-research.md)); a loss probability per
operation comes with #199.

## Alternatives considered
- **Compute the four times of each drone in advance (launch, start of search, start of ascent,
  at the surface)**: rejected after review. Three of them are results of the physics; computing
  them in advance repeats what the simulation does, and breaks with a real seabed (#188), a real
  energy use (#197), a wreck found while a drone still dives, or a fleet that mixes models.
- **"Last arrival at the surface + recovery time x drones left" as the end of the mission**:
  rejected, wrong: a drone is recovered as soon as it is at the surface, while others still search.
- **One launch interval and one recovery time on the drone carrier**: rejected. Wrong as soon as a
  fleet mixes two models, and the scoring could not compare models fairly.
- **A separate file for the drone carriers**: rejected. Two keys and two files that can stop
  matching, while the catalog moves to a database at Step 3.
- **The drone carrier in the mission**: rejected. The glossary puts it in the fleet; the
  optimizer may one day compare drone carriers.
- **A launch interval of 5 to 10 s, as first written in #178**: rejected, faster than anything
  published (about 120 s with an automated ramp).
- **Edit ADR-0011 and ADR-0013**: rejected, to keep the reasoning visible. They get a line
  "Partly superseded by ADR-0014".
