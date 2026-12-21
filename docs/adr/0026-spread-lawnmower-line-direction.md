# ADR-0026: Give the spread lawnmower the same line direction as the lawnmower

[Français](0026-spread-lawnmower-line-direction.fr.md)

## Status
Proposed
Date: 2026-12-21

## Context
Since #225 ([ADR-0025](0025-lawnmower-line-direction.md)), the lawnmower draws south-north or
west-east lines. The spread lawnmower (#233, [ADR-0019](0019-spread-lawnmower-and-drone-messages.md))
still drew south-north lines only: its strips were distances from the west side
(`KnownStrips`), and the drones told each other the middle of their strip from the west side.

## Decision
1. **The same setting.** `"lineDirection": "southNorth"` or `"westEast"` on a `lawnmowerSpread`
   version of the evaluation plan. Without it, the default rule of ADR-0025: the direction where
   the busiest drone has the shortest way.
2. **The same line frame.** Each drone chooses the direction once, when it starts to search, from
   the mission and the size of the fleet. It then gives the search area seen in the line frame to
   `KnownStrips` and `LawnmowerLines`: for west-east lines, a search area of 7 x 2 km becomes
   2 x 7 km. The rule of the strips does not change.
3. **The strips stay shared.** Every drone of a fleet finds the same direction, so the strip
   centers in the messages are distances across the same lines. Two drones never sweep the same
   strip.
4. **Names across the lines.** A distance in the line frame is from the west side for south-north
   lines, and from the south side for west-east lines. To avoid "east" meaning "north", the names
   say "across": `StripCenter.stripCenterAcrossMeters`, `KnownStrips.Strip(fromMeters, toMeters)`,
   `LawnmowerLines.acrossMeters`.

## Results
Optimizer, side-scan drones on a swarm carrier, lines in pairs 35 / 85 m, 300 simulations, seed
42, limit time 12 h, no loss risk. "Automatic" is the default rule.

| Search area | Drones | Direction | Success probability | Estimated time (mean) | Time in the water |
|---|---|---|---|---|---|
| 7 x 2 km | 10 | automatic = south-north | 86.0 % | 9.1 h (7.0 h) | 37.5 h |
| 7 x 2 km | 10 | west-east | 83.0 % | 9.7 h (7.5 h) | 43.4 h |
| 4 x 4 km | 10 | automatic = south-north | 86.7 % | 9.6 h (7.3 h) | 41.0 h |
| 4 x 4 km | 10 | west-east | 83.7 % | 9.6 h (7.3 h) | 42.1 h |
| 7 x 1.44 km | 10 | automatic = south-north | 86.0 % | 7.9 h (6.2 h) | 29.6 h |
| 7 x 1.44 km | 10 | west-east | 85.0 % | 8.5 h (6.6 h) | 34.0 h |
| 7 x 1.44 km | 12 | south-north | 87.3 % | 8.1 h (6.7 h) | 32.3 h |
| 7 x 1.44 km | 12 | automatic = west-east | 83.3 % | 7.9 h (6.7 h) | 32.6 h |

What it shows:
- The numbers are close to the ones of the lawnmower in ADR-0025: with all the drones there, the
  strips are the blocks of the lawnmower.
- On 7 x 2 km with 10 drones, west-east lines are slower (9.7 h against 9.1 h), as for the
  lawnmower. The rule keeps south-north.
- The square gives the same estimated time both ways. The gap in success probability (3 points)
  is in the margin of error (about +/- 4 points with 300 simulations).
- With 12 drones on 7 x 1.44 km, the rule chooses west-east and the estimated time is a little
  shorter (7.9 h against 8.1 h). The success probability is 4 points lower, at the edge of the
  margin of error. The rule only counts the distance, not the success probability.

## Consequences
- The lawnmower and the spread lawnmower now have the same settings for their lines, and can be
  compared in both directions.
- The messages between drones only make sense in a fleet where every drone finds the same
  direction. That is true as long as the rule only uses the mission and the size of the fleet,
  never the data sheet of one drone.
- Other angles and the current (#199) are still out of scope.

## Alternatives considered
- **Send real east and north coordinates in the messages**, and turn them in each drone:
  rejected, the line frame already gives one way to compute the strips, and the messages stay a
  single number.
- **Keep the names with "east"**: rejected, in the line frame of west-east lines "east" means
  north, which is ambiguous.
