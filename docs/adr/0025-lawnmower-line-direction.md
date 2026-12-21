# ADR-0025: Choose the direction of the lawnmower lines from the busiest drone

[Français](0025-lawnmower-line-direction.fr.md)

## Status
Proposed
Date: 2026-12-21

## Context
The lawnmower (#156, [ADR-0017](0017-lawnmower-lines-in-pairs.md)) always drew its lines from
south to north. A search area is not always a square. On a search area long from west to east,
south-north lines are short and there are many turns. West-east lines would be longer, with fewer
turns.

Fewer turns is not always faster. With fewer lines, the blocks are harder to share: 34 lines for
10 drones give 3 lines to some drones and 4 to others, and the mission waits for the last one
(#225).

## Decision
1. **The direction is a setting of the lawnmower**: south-north or west-east
   (`LineDirection`). In the evaluation plan, `"lineDirection": "southNorth"` or `"westEast"` on a
   `lawnmower` version. Any other angle is out of scope.
2. **One way to draw the lines.** The lawnmower always draws south-north lines, in its own "line
   frame". For west-east lines, the line frame swaps east and north: a search area of 7 x 2 km
   becomes 2 x 7 km, the lines are drawn as before, and the direction of the drone is swapped
   back. The code of the lines and of the path does not change.
3. **The default direction, when the setting is not given**, is the one where the busiest drone
   has the shortest way:
   - the lines are drawn in both directions, for the number of drones of the fleet;
   - the busiest drone has `k = ceil(lines / drones)` lines;
   - its way is `k x line length + (k - 1) x turn`, where a turn is the mean distance between two
     lines;
   - the turn radius of the drones is left out on purpose: in a fleet of several models, each
     drone computes the rule on its own, and all must find the same lines;
   - the way to the first line is left out: it is about the same in both directions;
   - south-north when both ways are equal, so a square search area keeps the lines it always had,
     and the results of before stay the same.
4. **The spread lawnmower (#233) stays south-north.** Its strips are built on the east axis
   (`KnownStrips`); turning them is a follow-up.

## Results
Optimizer, 10 side-scan drones on a swarm carrier, lines in pairs 35 / 85 m, 300 simulations,
seed 42, limit time 12 h. "Automatic" is the default rule.

| Search area | Direction | Success probability | Estimated time (mean) | Time in the water |
|---|---|---|---|---|
| 7 x 2 km | automatic = south-north | 84.7 % | 9.1 h (7.0 h) | 38.2 h |
| 7 x 2 km | west-east | 84.0 % | 9.7 h (7.4 h) | 42.3 h |
| 4 x 4 km | automatic = south-north | 85.7 % | 9.7 h (7.4 h) | 41.7 h |
| 4 x 4 km | west-east | 84.0 % | 9.7 h (7.4 h) | 42.9 h |
| 7 x 1.44 km | automatic = south-north | 86.0 % | 7.9 h (6.3 h) | 30.0 h |
| 7 x 1.44 km | west-east | 86.3 % | 8.5 h (6.6 h) | 33.8 h |
| 7 x 1.44 km, 12 drones | south-north | 86.0 % | 8.1 h (6.8 h) | 33.3 h |
| 7 x 1.44 km, 12 drones | automatic = west-east | 83.3 % | 7.9 h (6.7 h) | 32.6 h |

What it shows:
- On 7 x 2 km with 10 drones, the west-east lines are **slower**: 34 lines share badly between 10
  drones (4 lines for the busiest one, 28 km), while 118 south-north lines give 12 lines of 2 km
  (25 km). The rule keeps south-north, and the score agrees.
- The square gives the same estimated time both ways; the gap in success probability is in the
  margin of error (about +/- 4 points with 300 simulations).
- With 12 drones on 7 x 1.44 km, 24 west-east lines give exactly 2 lines to each drone: the rule
  chooses west-east, and the estimated time is shorter. The success probability is lower, but by
  8 scenarios out of 300, in the margin of error.
- The direction moves the estimated time by a few percent, not more. The area of seabed to sweep
  does not change; only the rounding of the blocks and the turns do.

## Consequences
- The operator can choose the direction, and the scoring and the optimizer give a sensible one by
  default. The results show it after the line spacing ("lines in pairs 35 / 85 m, west-east") when
  it was chosen by hand.
- The rule only counts the distance. It does not see where the wreck is likely to be, nor the
  current (#199), which may favour lines along or across it.
- Two directions only: a search area turned at 30 degrees still gets lines along the sides of its
  bounding box.

## Alternatives considered
- **Always the longest lines (fewest turns)**: rejected, the 7 x 2 km run shows it is slower with
  10 drones.
- **Score both directions and keep the best one**: rejected for the default, it runs every
  simulation twice. It stays possible by hand: two versions in the evaluation plan.
- **A second set of classes for west-east lines**: rejected, the swap of the line frame keeps one
  way to draw the lines and the path.
