# ADR-0027: Measure fleet resilience with forced losses compared to their twin run

[Français](0027-fleet-resilience-with-forced-losses.fr.md)

## Status
Proposed
Date: 2026-12-21

## Context
In ideal conditions the planned lawnmower beats Boids and the ant colony: it covers the search
area once, with no overlap. But real drones fail (leaks, batteries, navigation). The loss risk
([ADR-0012](0012-loss-risk-replaces-the-predator.md)) already loses drones at random, but it
cannot answer the question of issue #234: *what does each lost drone cost, for each search
pattern?* With random losses, a fleet loses 0 drones in one scenario and 4 in another, and the
effect of the losses drowns in the difference between scenarios (an easy or a hard wreck).

## Decision
1. **Forced losses, apart from the loss risk.** A resilience run loses N drones on purpose
   (`ForcedLosses`, cause `FORCED` in `DroneLost`). The loss risk of the mission is set to none
   during the test, so the two never mix. The draws of the forced losses use their own random
   stream: with no forced loss, a run is exactly the scoring run of the same scenario.
2. **Losses placed in the mission time of the run without loss.** Each scenario first runs
   without loss; it ends at T. The losses fall in parts of T, so "the end of the mission" means
   the same for a fleet that ends in 5 h and one that ends in 12 h. Four profiles: `start`,
   `middle`, `end` (every loss in one third of T) and `spread` (T cut into N slices, one loss in
   each: failures that come one after the other). `spread` is the default.
3. **Only a drone that searches can be lost**: one still diving or already coming back up would
   cost no search. If none searches when a loss is due, it waits for one until the end of its
   window; after it, the loss is given up and the report
   counts it ("losses not possible").
4. **Common random numbers.** The times (as parts of T) and the drone draws come only from the
   seed of the scenario. Every search pattern loses its drones at the same parts of its mission.
   The k-th loss has the same draws whatever N: the run with 3 losses keeps those of the run with
   2 (for `spread` the slices change with N, the draws stay).
5. **Paired comparison.** Each run with losses is compared with its twin without loss. The report
   counts the **broken successes**: scenarios that succeed without loss and fail with it, with
   their Wilson margin. The difficulty of each scenario cancels out, so 100 scenarios are enough
   to see a clear gap (the default `scenarioCount`). The report also gives the success, the mean
   coverage, the **drop per lost drone** (points of success lost, divided by N, the metric of the
   issue), the failures that the losses turned into successes by chance, and a map of the
   coverage lost (8 x 8 blocks of the search area).
6. **Settings in the evaluation plan** (`forcedLosses`, [ADR-0022](0022-mission-file-and-evaluation-plan.md)):
   `minDrones` 1, `maxDrones` 3, `profiles` `["spread"]`, `scenarioCount` 100 by default. A fleet
   too small for a case skips it; it is an error only when no fleet can lose `minDrones` and keep
   one drone.

## Results
A fleet of 10 side-scan drones on `swarm-carrier`, search area 4 x 4 km, seabed 1,000 m, limit
time 12 h, 300 scenarios, seed 42, profile `spread`
([`examples/resilience-mission.json`](../../examples/resilience-mission.json),
[`examples/resilience-plan.json`](../../examples/resilience-plan.json) with `scenarioCount` 300):
4,800 simulations in about 5 minutes.

| Search pattern | No loss | 1 drone lost | 2 drones lost | 3 drones lost | Broken successes (3 lost) |
|---|---|---|---|---|---|
| Lawnmower (fitted to the sonars) | 85.7 % | 71.7 % | 58.3 % | 55.7 % | 108/257 |
| Spread lawnmower (fitted to the sonars) | 86.7 % | 88.3 % | 89.3 % | 85.7 % | 16/260 |
| Boids `complet` | 37.0 % | 27.3 % | 31.0 % | 31.7 % | 53/111 |
| Ant colony + Boids | 52.0 % | 41.0 % | 44.7 % | 45.3 % | 56/156 |

- **The planned lawnmower is fragile**: it loses 10 to 14 points of success per lost drone. The
  lines of a lost drone stay unsearched.
- **The spread lawnmower holds**: no clear drop up to 3 drones lost out of 10. The other drones
  forget the silent one and share its lines ([ADR-0019](0019-spread-lawnmower-and-drone-messages.md)).
- **Boids and the ant colony** lose about 10 points with the first drone, then little more, but
  they start low on this mission. For them, losing a drone changes the whole path of the swarm:
  the pairs break many successes and fix many others by chance (23 to 40 "fixed"), so their
  success rate is the figure to read, not the broken successes alone.
- Some losses could not happen (up to 117 of 900 for Boids with 3 losses): in the last slice of
  the mission no drone searched any more, they were coming back up to be recovered. The drop per
  lost drone only counts the drones really lost. Ending the windows at the end of the search
  rather than at the end of the run would fix this; it is left for later.

## Consequences
- Each scenario costs 1 + (number of cases) runs: 4 runs by default. The command prints the total
  before it starts.
- The same mechanism can later lose the drone carrier's link or a specialist drone.
- A forced loss removes the drone at once; a slow failure (a drone that drifts) is not modelled.

## Alternatives considered
- **Use the loss risk with a high level**: the number of drones lost changes from one scenario
  to the next, so the cost of one drone cannot be read.
- **Compare two independent sets of scenarios**: the gap between two success rates is far noisier
  than the paired count; it would need many more scenarios.
- **All N losses at the same instant**: rare and unrealistic; the windows and the `spread`
  profile spread them over time.
- **Times as parts of the limit time**: a fleet that ends early would never see an "end" loss.
