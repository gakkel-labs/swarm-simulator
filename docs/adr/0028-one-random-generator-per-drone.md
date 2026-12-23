# ADR-0028: Give each drone its own random generators

[Français](0028-one-random-generator-per-drone.fr.md)

## Status
Proposed
Date: 2026-12-23

## Context
One random generator served the whole swarm for each use: the wander of Boids and the headings of
the ant colony, the sonar detection, the loss risk. The drones drew from it one after the other.
When a drone was lost, the drones after it got other numbers, even far away (#223).

A real drone has its own generator, and its own sonar with its own noise. A drone program on a
separate computer cannot share a generator with the others.

## Decision
1. **One generator per drone and per use.** `PerDroneRandom` builds it from the seed of the
   scenario, a salt for the use, and the drone. The order of the calls does not count.
2. **How the drone is named.** On board, by its place in the launch order (`launchIndex`), which it
   knows. In the engine (detection, loss risk), by its id. Neither changes when another drone is
   lost.
3. **The seeds are mixed with SplitMix64.** `java.util.Random` gives almost the same first number
   for seeds that follow each other, as launch places do. The mix uses whole numbers only, so it
   gives the same result on every computer ([ADR-0010](0010-sorted-drone-list.md)).
4. **What stays shared**: the start positions, the respawn of the live demo, and the forced losses
   of the resilience test ([ADR-0027](0027-fleet-resilience-with-forced-losses.md)).

## Results
The mission of ADR-0027 (10 side-scan drones, 4 x 4 km, 12 h), before and after. The two lawnmowers
ran on 1,200 scenarios (seeds 42, 1001, 2002 and 3003), the others on 300 (seed 42).

**The scores do not change**: without loss, every gap is within the margin of error.

| Search pattern | Success before | Success after |
|---|---|---|
| Lawnmower | 84.2 % | 85.4 % |
| Spread lawnmower | 84.8 % | 85.6 % |
| Boids `complet` | 37.0 % | 38.3 % |
| Ant colony | 62.0 % | 62.3 % |
| Ant colony + Boids | 52.0 % | 46.3 % |

**The paired comparison is not sharper.** We expected fewer pairs to switch, that is a run with
losses and its twin without loss that end differently (broken or fixed). With 3 drones lost:

| Search pattern | Scenarios | Switched before | Switched after |
|---|---|---|---|
| Lawnmower | 1,200 | 494 | 489 |
| Spread lawnmower | 1,200 | 120 | 179 |
| Boids `complet` | 300 | 90 | 88 |
| Ant colony | 300 | 91 | 101 |
| Ant colony + Boids | 300 | 92 | 114 |

- **Spread lawnmower**: more pairs switch, on each of the four seeds. The likely reason, not
  checked: another drone passes over the wreck in place of the lost one. With a shared generator it
  got the draw of the lost drone, so the same luck. Now it has its own.
- **Its resilience holds**: with 3 drones lost, it succeeds in 81.8 % of the scenarios (82.8 %
  before).
- **Boids**: the weight of the wander is 0 by default, so its moves draw nothing. The noise of its
  pairs in ADR-0027 does not come from the wander.

## Consequences
- Losing a drone never changes the draws of the others. Their paths can still change, because they
  react to the drones around them.
- A drone program on its own computer can make the same draws alone, from the seed and its place.
- The resilience test needs more scenarios to show a small gap for the spread lawnmower. Its
  average stays right.
- The detections of a given seed change. The golden master of the scoring run was recorded again,
  with seed 57 instead of 42, to keep a missed pass before the detection.

## Alternatives considered
- **Keep one shared generator for the detection only**: the pairs of the spread lawnmower would be
  sharper, with the same scores. Rejected: the luck of a sonar would depend on how many times the
  other drones drew, which has no meaning at sea.
- **`new Random(seed + launchIndex)`**: simpler, but the first draws of the drones would be almost
  equal.
