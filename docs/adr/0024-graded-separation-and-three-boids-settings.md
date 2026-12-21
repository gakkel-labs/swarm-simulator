# ADR-0024: Make the Boids separation grow as the neighbour gets closer, and keep three Boids settings

[Français](0024-graded-separation-and-three-boids-settings.fr.md)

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

The measures below show that cohesion is what holds the search back. Turning it off would give
the best score, but it would no longer be the full Boids of Reynolds, and the live demo must
still show a swarm.

## Decision
1. **The separation grows as the neighbour gets closer.** Each neighbour closer than the
   separation radius R of the pair pushes with (R − d) / R: 1 when it touches the drone, 0 at the
   edge of the radius. The pushes add up, and the result is never longer than 1, like the other
   rules. The radius stays the one of ADR-0023.
2. **Three Boids settings, named and scored apart:**

| Setting | Separation | Alignment | Cohesion | Where |
|---|---|---|---|---|
| **Full Boids** (`complet`), the default of the scoring and the optimizer | 3 | 1.5 | 1.5 | the defaults of the code (`BoidsConfig`) |
| **Dispersion Boids** (`dispersion`) | 3 | 1.5 | 0 | a version of an evaluation plan: `{ "name": "dispersion", "cohesionWeight": 0 }` |
| **Live demo** | 2.5 | 1.5 | 1.0 | `application.properties`, read by the live demo only |

   The full Boids gets separation 3 instead of 1.8: with the graded separation and cohesion 1.5,
   1.8 packs the drones 48 m apart, 3 keeps them about 60 m apart, for the same score. The
   dispersion Boids keeps the same separation, so only cohesion differs between the two. The demo
   weights keep a grouped swarm in Unity: the demo drone has a swath of 20 m, so its drones stop
   about 12 m apart. They are a first choice, to adjust by eye.

The scores come from the optimizer, on `examples/mission.json` (7 × 7 km, 300 simulations,
seed 42), with the grid of `examples/boids-weights-plan.json`: separation 1.8 / 3 / 5 crossed
with cohesion 0 / 0.3 / 0.75 / 1.5, for 10, 20 and 30 side-scan drones. The margin of error is
about ±5 points.

| Mission success probability (10 / 20 / 30 drones) | Separation of length 1 | Graded separation |
|---|---|---|
| Separation 1.8, cohesion 1.5 (old default) | 18.3 / 23.3 / 26.3 % | 17.3 / 20.7 / 23.0 % |
| Separation 3, cohesion 1.5 (**full Boids**) | 19.3 / 20.7 / 32.7 % | 16.3 / 20.7 / 25.0 % |
| Separation 3, cohesion 0 (**dispersion Boids**) | 25.3 / 37.0 / 42.0 % | 25.7 / 43.0 / 46.3 % |
| Separation 5, cohesion 0 | 27.0 / 40.3 / 47.7 % | 28.3 / 42.0 / 46.7 % |

- Cohesion is what holds the search back. Without it, the closest neighbour goes from about
  60 m to about 150 m, and the overlap with 10 drones from 73 % to 40 %.
- The separation weight changes almost nothing: the differences stay inside the margin.
- The two shapes tie without cohesion. With cohesion, the graded separation keeps the drones
  closer: a drone stops where the separation equals the cohesion, at d = R × (1 − w_coh / w_sep).

Ant colony + Boids (#159) uses the same rules and gains the same way: 23.3 / 28.7 / 34.7 % with
cohesion 1.5, 26.3 / 44.3 / 60.3 % without, as good as the ant colony alone (29.0 / 43.3 /
61.3 %).

A quick test with a sonar of 500 m on each side (a copy of the catalog, not kept) gives
98.3 / 98.7 / 98.0 % for Boids without cohesion, as good as the lawnmower (98.3 / 98.7 /
99.0 %), against 62.7 / 66.3 / 69.3 % with cohesion 1.5.

## Consequences
- A result says which Boids it is: the example plans name the versions `complet` and
  `dispersion`, and both scores are given side by side.
- The scoring and the optimizer no longer take the weights of the live demo: a missing field in
  an evaluation plan keeps the full Boids of the code.
- With 10 drones, no Boids setting reaches the 34.3 % of before ADR-0023: the swath of 100 m is
  narrow for a search area of 7 × 7 km.
- Keep cohesion well under the separation weight, or the drones get closer than one swath.
  Nothing checks it yet.
- The separation takes the radius of each neighbour (`TooCloseNeighbor`), no longer a plain
  list of motions.

## Alternatives considered
- **Cohesion 0 as the only default.** Best score, but it is no longer the full Boids, and a
  score called "Boids" would mislead. Rejected; kept as the named dispersion Boids.
- **Keep the separation of length 1.** Same score without cohesion. Rejected: the graded push is
  smoother (no jump at the edge of the radius).
- **A choice of shape in the settings (`separationShape`).** Rejected: more code (the schema of
  the evaluation plan, the properties) for a setting that does not change the score.
- **One set of weights for the demo and the scoring.** Rejected: the demo must show a grouped
  swarm, the scoring must search well.
