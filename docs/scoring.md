# Scoring and optimizer

> Version française : [`scoring.fr.md`](scoring.fr.md)

How to score a fleet configuration, find the best one, check quickly that nothing is broken, and
test what happens when drones are lost. Run the commands from the root of the repository, after
`mvn install -DskipTests` (see [Try it](../README.md#try-it)).

## Scoring a fleet configuration

A **simulation** is one run of the engine, with one seed. A **scoring** runs many simulations of
one fleet configuration on one mission, side by side, with no display. Each simulation runs one
**scenario**: the wreck somewhere else each time, or no wreck. The scenarios come from the mission
and the seed, so every fleet is scored on the same ones.
Each simulation has a **profile**: `demo` for the live demo (1/30 s steps, real time, Unity) and
`scoring` (1 s steps, as fast as possible). The engine and its rules are the same in both
([ADR-0011](adr/0011-model-assumptions-and-scale.md)).

```bash
SWARM_MISSION_FILE=examples/mission.json SWARM_EVALUATION_PLAN_FILE=examples/scoring-plan.json mvn -pl swarm-server exec:java -Dexec.mainClass="fr.gakkel.swarmsimulator.swarmserver.scoring.ScoringCommand"
```

**The mission file.** The mission (the problem to solve) is in a JSON file, apart from what is
tried (the evaluation plan, below) and from the settings of the server
([ADR-0022](adr/0022-mission-file-and-evaluation-plan.md)). The same file serves the scoring
and the optimizer. Copy [`examples/mission.json`](../examples/mission.json) and change its values:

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
| `lossRisk` | `none` | The risk of losing a drone: `none`, `low`, `medium`, `high` or `extreme` ([ADR-0012](adr/0012-loss-risk-replaces-the-predator.md)) |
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
with `SWARM_EVALUATION_PLAN_FILE` ([ADR-0022](adr/0022-mission-file-and-evaluation-plan.md)).
The scoring and the optimizer read the same kind of file. A scoring needs a plan of **one** fleet
configuration: one drone carrier, one fleet, one version of a search pattern. The optimizer tries
every configuration of the plan. An example for a scoring,
[`examples/scoring-plan.json`](../examples/scoring-plan.json):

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
| `forcedLosses` | see below | For the resilience test only: `minDrones`, `maxDrones`, `profiles`, `scenarioCount` ([Resilience test](#resilience-test-drones-lost-on-purpose), [ADR-0027](adr/0027-fleet-resilience-with-forced-losses.md)) |

Each search pattern is a list of **versions**, and each version is tried as it is, with no
crossing: three versions of Boids give three configurations for each fleet. A version can have a
`name`, shown in the results. A setting left out keeps its default value.

| Pattern | Fields of a version | Meaning |
|---------|---------------------|---------|
| `boids` | `separationWeight`, `alignmentWeight`, `cohesionWeight`, `wanderWeight`, `boundaryRepulsionWeight`, `obstacleAvoidanceWeight` (weights, at least 0); `boundaryRepulsionRadiusMeters`, `obstacleAvoidanceRadiusMeters` (m, above 0) | Boids; a missing field keeps the full Boids of the code (separation 3, alignment 1.5, cohesion 1.5), not the weights of the live demo in `application.properties` ([ADR-0024](adr/0024-graded-separation-and-three-boids-settings.md)). The radii of separation, alignment and cohesion are not here: they come from the drone catalog ([Boids rules](01-boids-rules.md)) |
| `lawnmower` | `lineSpacingMeters`, `lineDirection` | The lawnmower, in parallel lines ([ADR-0017](adr/0017-lawnmower-lines-in-pairs.md)): `[35, 85]` gives pairs (35 m within a pair, 85 m between two pairs), `[46]` regular lines; without this field, the spacings that fit the sonars of each fleet. `lineDirection`: `"southNorth"` or `"westEast"`; without it, the direction where the busiest drone has the shortest way ([ADR-0025](adr/0025-lawnmower-line-direction.md)) |
| `lawnmowerSpread` | `lineSpacingMeters`, `lineDirection` | The same lines, in strips that spread out when a drone is gone ([ADR-0019](adr/0019-spread-lawnmower-and-drone-messages.md)). `lineDirection` as for `lawnmower`, with the same default ([ADR-0026](adr/0026-spread-lawnmower-line-direction.md)) |
| `antColony` | `markHalfLifeHours` | Ant colony: each drone avoids the places it believes searched ([ADR-0020](adr/0020-ant-colony-one-map-per-drone.md)). The marks "searched" fade by half in this many hours; without this field, they never fade (a wreck does not move) |
| `antColonyBoids` | the fields of `boids`, `markWeight` (default `2`, at least 0), `markHalfLifeHours` | Ant colony + Boids: the drones flock with Boids and the marks push them towards the places not searched ([ADR-0021](adr/0021-ant-colony-boids-marks-as-a-force.md)); a `markWeight` of `0` is Boids alone |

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
([ADR-0014](adr/0014-drop-dive-ascent-and-recovery.md)). A simulation ends when the wreck is
detected, when the stop coverage is reached
([ADR-0015](adr/0015-coverage-and-end-of-the-search.md)) or when every drone is back. It
gives the detection time, the coverage, the drones launched and their hours in the water, and the
estimated end of the mission, after the last recovery. A fleet that cannot fit in the limit time
is reported as "not possible".

The command ends with the **score**, the mission success probability. For the mission above:

```
mission success probability 16.7 % (50/300 scenarios, margin of error: 12.9 to 21.3 %)
| wreck found 50/240 | no wreck: coverage threshold reached 0/60, mean coverage 21.0 %
| estimated time 12.0 h (mean 8.2 h) | drones lost 0.00 | drones launched 10.0 | 91.3 h in the water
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
Swarm behaviour - 300 simulations | closest neighbour 59.7 m
| near-collisions 0.2 per simulation, 0.00 per drone-hour | spread 73.5 m | overlap 73.2 %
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
judge the versions of Boids. In the example, the full Boids drones gather into a tight school: about
60 m between two drones, less than their swath of 100 m, so almost three quarters of the searched
seabed is searched more than once. This explains the low score. The "dispersion" version of Boids
(no cohesion) spreads the drones and searches better
([ADR-0024](adr/0024-graded-separation-and-three-boids-settings.md)).

## Finding the best fleet (optimizer)

The **optimizer** tries many fleet configurations on the same mission and proposes three of them
([ADR-0018](adr/0018-fleet-optimizer-first-version.md)). It reads the same mission file and an
evaluation plan (see above): it tries every fleet, on its drone carrier, with every version of
every search pattern. The example [`examples/evaluation-plan.json`](../examples/evaluation-plan.json)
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
tried. For the mission above (about 13 minutes on 12 cores):

```
Safest fleet - 30 x side-scan-drone on large-swarm-carrier, lawnmower, lines every 35 m "seen twice" - mission success probability 93.0 % ... estimated time 12.0 h ... 160.7 h in the water
Fastest fleet - 30 x side-scan-drone on large-swarm-carrier, lawnmower, lines in pairs 35 / 85 m "fitted to the sonars" - mission success probability 81.7 % ... estimated time 11.7 h ... 135.1 h in the water
  | against the safest fleet: better on 9 scenarios, worse on 43: a real difference
Most economical fleet - (the same as the fastest)
```

Here one fleet is both the fastest and the most economical. Only the fleets of 30 and 40 drones with
a lawnmower reach the threshold of 80 %: on 7 x 7 km, 20 drones do not have the time to cover the
whole search area in 12 h.

About the seed: the same seed gives the same result, bit for bit. The engine runs on a simulation
clock, never on the clock of the computer, and an automatic test guards this rule
([ADR-0010](adr/0010-sorted-drone-list.md)).

## Quick check (smoke plan)

The full evaluation plan takes minutes. To check in a few seconds that nothing is broken after a
change, run the **smoke plan**: one small fleet (5 side-scan drones on `swarm-carrier`), every
search pattern once with its default settings, 5 simulations each, on a 2 x 2 km mission
([`examples/smoke-mission.json`](../examples/smoke-mission.json),
[`examples/smoke-plan.json`](../examples/smoke-plan.json)): 25 simulations.

```bash
SWARM_MISSION_FILE=examples/smoke-mission.json SWARM_EVALUATION_PLAN_FILE=examples/smoke-plan.json mvn -pl swarm-server exec:java -Dexec.mainClass="fr.gakkel.swarmsimulator.swarmserver.scoring.OptimizerCommand"
```

Nothing is broken when the command logs `5 fleet configurations x 5 simulations = 25
simulations`, then one line for each search pattern, and ends with no error. Do not read its
numbers as a result: 5 simulations are too few to rate a fleet, and
the warning that no fleet reaches the success threshold is expected. The same check runs in
`mvn verify` (`SmokePlanTest`): every search pattern must run its 5 simulations and cover some of
the seabed.

## Resilience test (drones lost on purpose)

How well does a fleet configuration hold up when it loses drones (#234,
[ADR-0027](adr/0027-fleet-resilience-with-forced-losses.md))? The `ResilienceCommand` reads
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
