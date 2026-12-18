# ADR-0022: Split the mission, the evaluation plan and the server settings

[Français](0022-mission-file-and-evaluation-plan.fr.md)

## Status
Proposed
Date: 2026-12-18

## Context
Issue #161 asks to refuse a wrong mission input at once, with all the errors listed, before any
simulation starts. It was written for a mission file (#55), but #55 was closed: today a scoring
and the optimizer read everything from environment variables and `application.properties`.

Looking at these settings shows three problems:

- **The problem and the solutions are mixed.** The `swarm.scoring.*` keys hold the mission (search
  area, seabed depth, drop point, limit time, coverage goals, share of no-wreck scenarios) next to
  the fleet scored, its search pattern and the number of simulations. Yet the mission is used by
  the scoring and the optimizer, and later by the real execution, the replay and the web control
  station.
- **The same question is asked twice.** "Which fleets to try?" is `swarm.scoring.fleet` for the
  scoring and `swarm.optimizer.drone-counts` / `search-patterns` / `line-spacings` for the
  optimizer, with their own separators (`,`, `;`, `|`, `:`).
- **One value can come from four places**: an environment variable, `application.properties`, a
  default, and soon a mission file. It is hard to know which mission really ran.

The operator also wants to compare things the optimizer cannot try today: several drone carriers
(the glossary says a fleet is a drone carrier + a swarm + specialised drones), and variations of
the Boids weights.

## Decision
**1. Three kinds of input, one source each.**

| Input | What it holds | Where |
|---|---|---|
| **Mission** | The problem: search area, seabed depth, drop point, limit time, loss risk, coverage threshold, stop coverage, share of no-wreck scenarios | a **mission file**, JSON, nowhere else |
| **Evaluation plan** | What to try: drone carriers, fleets (drone models and counts), search patterns, line spacings, Boids weights, ant colony settings. And how to score: number of simulations, seed, success threshold | an **evaluation plan file**, JSON, nowhere else |
| **Server settings** | How the server runs: port, location of the drone catalog, the settings of the live demo | environment variable or `application.properties`, as today |

The drone carrier is in the plan, not in the mission: it is part of the fleet, so of what is
compared. The drop point stays in the mission: the operator chooses it, whatever the ship. The
seed is in the plan: it replays a calculation, it does not describe the mission. The live demo
keeps its own keys (`swarm.boids.*`, `swarm.seed`, `swarm.loss-risk.level`…): it is not an
evaluation.

The files are given with `SWARM_MISSION_FILE` and `SWARM_EVALUATION_PLAN_FILE` (a file path).

**2. JSON, read with Jackson.** The project already reads the drone catalog in JSON with Jackson:
no new library. Lists and mixed fleets are written naturally, with no home-made separators. And
the mission file has the shape of the message the web control station will most likely send.
Example of a mission:

```json
{
  "searchArea": { "widthMeters": 7000, "lengthMeters": 7000 },
  "seabedDepthMeters": 1000,
  "dropPoint": { "eastMeters": 3500, "northMeters": 3500 },
  "limitTimeHours": 12,
  "lossRisk": "low",
  "coverageThresholdPercent": 95
}
```

Units are in the field names. The exact fields are fixed by the issue that reads each file.

**3. One plan for the scoring and the optimizer, but not one class.** Each dimension of the plan
is a list of values. The candidate fleet configurations are all the combinations: a scoring is a
plan with one value in each list. The responsibilities stay apart, as they already are:

- **describe** what to try: `EvaluationPlan`, a new value object that only holds the lists and
  refuses wrong values;
- **build** the candidates from the plan: `FleetsToTry` (`CatalogFleets` today);
- **score one** fleet on the scenarios: `Scoring`;
- **compare and rank** fleets: `FleetOptimizer`, `FleetComparison`, `ProposedFleets`.

The two commands stay, because they show different things: the scoring shows the detail of one
fleet, the optimizer shows a ranking. The scoring refuses a plan that gives more than one fleet.

Combinations multiply fast (4 drone counts × 2 patterns × 27 sets of Boids weights = 216 fleets,
each with 300 simulations). The optimizer shows the number of fleets and simulations before it
starts, and refuses a plan above a limit; the limit is set by the issue of the plan.

**4. A file is fully checked before any simulation (#161).**

- Every error is reported at once, each with the field, the wrong value and what is expected:
  `coverageThresholdPercent: 950 is not valid, expected a percentage above 0 and up to 100`.
- An unknown field is refused, so a typo (`limitTimeHour`) is never ignored in silence.
- A missing required field is an error; a missing optional field takes its default value, and the
  default is written in the logs.
- With the plan file (#239), the drone carriers and the drone models are checked against the
  catalog in the same list. Until then the catalog is checked just after the mission file, still
  before any simulation.
- If one error is found, no simulation runs and the command ends with exit code 2 and the list,
  with no Java stack trace.

**5. The rules live in the domain, the files are adapters.** `Mission` and its value objects
(`SearchArea`, `DropPoint`, `CoverageGoals`, `LossRiskLevel`…) refuse every wrong value, whatever
the source. The JSON reader only translates the file and collects the errors of each value object,
with the name of the field. The web control station will be another adapter to the same objects:
it will get the same list of errors, to show under each field of its form. This is the idea of
*ports and adapters*: the domain does not know where its data comes from.

**6. Old keys are refused, not ignored.** A mission key left in the environment or in
`application.properties` (`swarm.scoring.search-area.width`…) stops the command with the field of
the mission file that replaces it, as for the keys already renamed. The keys of the plan follow
when the plan file comes. An unknown `swarm.*` key or `SWARM_*` variable gives a warning, with the closest known key.

**7. In two steps.**
- **#161**: the mission file, its full check, and the removal of the mission keys. The fleet and
  scoring keys stay as they are until the next step.
- **#239**: the evaluation plan file, which replaces the other `swarm.scoring.*` and
  `swarm.optimizer.*` keys, and adds several drone carriers and variations of the Boids weights.

## Consequences
- One place to read to know which mission ran, and the same file can be scored, optimized or
  replayed.
- Comparing drone carriers or Boids weights becomes one more list in the plan, not a new command.
- The web control station reuses the rules and the error messages with no rewrite.
- The scripts that set `SWARM_SCORING_SEARCH_AREA_WIDTH` and the other mission variables must
  move to a mission file. The README shows how.
- JSON has no comments: the README describes every field, and the example file is read by the
  tests, so it stays valid.
- A value of the mission can no longer be changed with one variable: the operator copies the file.

## Alternatives considered
- **`.properties` files**: already used, and they allow comments. Rejected: lists and mixed fleets
  need home-made separators, a frequent source of errors today.
- **YAML**: nice to write by hand, but it needs a new library.
- **Mission and plan in one file**: rejected, one mission is evaluated many times with different
  plans, and the web will send the mission alone.
- **Keeping environment variables for the mission**: rejected, four possible sources for one value.
- **One class for the scoring and the optimizer**: rejected, it would describe, build, score and
  rank at once. Only the description of what to try is shared.
