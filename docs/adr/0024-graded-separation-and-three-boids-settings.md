# ADR-0024: Make the Boids separation grow as the neighbour gets closer, and turn cohesion off by default

[Français](0024-graded-separation-and-no-cohesion-by-default.fr.md)

## Status
Proposed
Date: 2026-12-21

## Context
Since ADR-0023 (#245), a Boids drone aligns with and joins the drones its acoustic modem hears
(1 km), and moves away from those closer than the wider swath of the pair (100 m for two
side-scan drones). The drones now gather into a tight school, as in the studies, but the school
sweeps one band of seabed. With the weights of the time (separation 1.8, alignment 1.5,
cohesion 1.5) the mission success probability was halved (#246).

In the code, separation and cohesion each returned a vector of length 1. Inside 100 m the
separation pushed with 1.8; beyond it, nothing, while cohesion always pulled with 1.5 towards
the centre of the group. So the drones settled just under the radius: 91 m apart.

## Decision
1. **The separation grows as the neighbour gets closer.** Each neighbour closer than the
   separation radius R of the pair pushes with (R − d) / R: 1 when it touches the drone, 0 at the
   edge of the radius. The pushes add up, and the result is never longer than 1, like the other
   rules. The radius stays the one of ADR-0023.
2. **Cohesion is off by default** (`cohesionWeight` = 0). The drones still align (the school) and
   keep one swath apart (the separation). Separation 1.8 and alignment 1.5 do not change.

The choice comes from the optimizer, on `examples/mission.json` (7 × 7 km, 300 simulations,
seed 42), with the grid of `examples/boids-weights-plan.json`: separation 1.8 / 3 / 5 crossed
with cohesion 0 / 0.3 / 0.75 / 1.5, for 10, 20 and 30 side-scan drones. The margin of error is
about ±5 points.

| Mission success probability (10 / 20 / 30 drones) | Separation of length 1 | Graded separation |
|---|---|---|
| Separation 1.8, cohesion 1.5 (old default) | 18.3 / 23.3 / 26.3 % | 17.3 / 20.7 / 23.0 % |
| Separation 1.8, cohesion 0.3 | 19.7 / 31.3 / 33.7 % | 16.3 / 21.0 / 27.3 % |
| Separation 1.8, cohesion 0 (new default) | 23.3 / 40.3 / 46.7 % | 26.0 / 41.0 / 43.3 % |
| Separation 5, cohesion 0 | 27.0 / 40.3 / 47.7 % | 28.3 / 42.0 / 46.7 % |

- Cohesion is what holds the search back. Without it, the closest neighbour goes from 91 m to
  about 150 m, and the overlap with 10 drones from 57 % to 41 %.
- The separation weight changes almost nothing: the differences stay inside the margin.
- The two shapes tie without cohesion. With cohesion, the graded separation is worse: a drone
  stops where the separation equals the cohesion, at d = R × (1 − w_coh / w_sep), so the swarm
  gets tighter (48 to 95 m).

Ant colony + Boids (#159) uses the same rules, and gains the same way: 23.3 / 28.7 / 34.7 % with
cohesion 1.5, 26.3 / 44.3 / 60.3 % without, as good as the ant colony alone (29.0 / 43.3 /
61.3 %).

A quick test with a sonar of 500 m on each side (a copy of the catalog, not kept) gives
98.3 / 98.7 / 98.0 % for Boids without cohesion, as good as the lawnmower (98.3 / 98.7 /
99.0 %), against 62.7 / 66.3 / 69.3 % with cohesion 1.5.

## Consequences
- With 10 drones, Boids stays under the 34.3 % of before ADR-0023: the swath of 100 m is narrow
  for a search area of 7 × 7 km.
- The live demo uses the same defaults: its drones no longer gather towards the centre of the
  group. Cohesion can be turned on again with `SWARM_BOIDS_COHESION_WEIGHT`.
- With cohesion turned on, keep it well under the separation weight, or the drones get closer
  than one swath.
- The separation takes the radius of each neighbour (`TooCloseNeighbor`), no longer a plain
  list of motions.

## Alternatives considered
- **Keep the separation of length 1 and turn cohesion off.** Same score. Rejected: the graded
  push is smoother (no jump at the edge of the radius), for the same score.
- **A choice of shape in the settings (`separationShape`).** Rejected: more code (the schema of
  the evaluation plan, the properties) for a setting that does not change the score.
- **A weak cohesion (0.1).** Not measured: 0.3 already costs 4 to 14 points.
