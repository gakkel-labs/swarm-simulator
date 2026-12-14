# ADR-0017: Place the lawnmower lines in pairs

[Français](0017-lawnmower-lines-in-pairs.fr.md)

## Status
Proposed
Date: 2026-12-14

## Context
The lawnmower (#156) sweeps the search area in parallel lines. The side-scan sonar sees from 15 to
50 m on each side, with a blind gap of 30 m under the drone. ADR-0011, section 6, fills this gap
with regular lines every 50 m. But then each line sees again a large part of what its neighbour
already saw, and the fleet runs out of time on a large search area.

## Decision
**The lines come in pairs.** Inside a pair, each line sees the gap under the other one. Between two
pairs there is no gap left to fill, so the distance is longer. This replaces section 6 of ADR-0011.

```
Cross-section of two pairs (1 character = 5 m, # = seen by the sonar)

                  0      35               120    155 m
                  |      |                |      |
line 1  #######      #######
line 2         #######      #######
line 3                          #######      #######
line 4                                 #######      #######
```

- **Default distances, from the sensor.** Inside a pair: where the chance of detection starts to
  drop (35 m), as long as each line still sees the whole gap of the other. Between two pairs: the
  range of one side plus that distance (50 + 35 = 85 m), so the weak end of one beam is seen at
  full chance by the next line. A sensor with no gap, like a forward imaging sonar, gets regular
  lines, as wide as what it sees at full chance.
- **Both distances are settings**, so the optimiser (#83) can try others. The same distance twice
  gives regular lines.
- **Several drone models**: the whole fleet uses the smallest of each distance. The lines are never
  too far apart for one model, but it is not the best for the others.
- **Sharing**: the lines go from south to north. Each drone gets a block of neighbouring lines,
  from its place in the launch order, and starts at the nearest corner of its block. It computes
  its lines by itself, with no message.
- **Block done**: the drone goes back over its lines. A torpedo cannot stop, and a second look
  gives another chance to see the wreck.
- **What a drone knows**: `DroneKnowledge` now has a `DroneIdentity`, with the launch order, the
  number of drones and how the drone moves. Its chances of detection stay out (ADR-0016).

## Consequences
Scores with 10 side-scan drones, 300 scenarios, seed 42, seabed at 1000 m, 12 h limit time, drop
point at the centre:

| Search area | Search pattern | Score | Mean coverage, no wreck | Estimated time | Hours in the water |
|---|---|---|---|---|---|
| 7 x 7 km | lawnmower, pairs 35 / 85 m | 38.7 % | 60.0 % | 12.0 h | 82.1 h |
| 7 x 7 km | lawnmower, every 50 m | 32.3 % | 52.8 % | 12.0 h | 83.8 h |
| 7 x 7 km | Boids | 34.3 % | 52.1 % | 12.0 h | 80.8 h |
| 2 x 2 km | lawnmower, pairs 35 / 85 m | 87.7 % | 99.0 % | 5.8 h | 15.8 h |
| 2 x 2 km | Boids | 97.0 % | 99.0 % | 9.2 h | 27.1 h |

+ On a large search area, the pairs cover more seabed in the same time than regular lines.
+ On a small one, the lawnmower ends the mission much earlier than Boids.
− On a small one, it finds the wreck less often. The search stops at 99 % of coverage, and the
  lawnmower has then seen most places once or twice, while Boids passed there many more times.
− A lost drone leaves its lines empty: nobody takes them over until the drones can talk (#180).
− The drones turn inside the search area, so a few cells near its north and south sides wait for
  the second pass.
− On the way to its first line, a drone sees seabed that will be swept again. Several drop points
  (#198) would shorten this.

## Alternatives considered
- **Regular lines every 50 m** (ADR-0011): rejected as the default, lower score on 7 x 7 km. Still
  possible with the setting.
- **Regular lines every 100 m**: no overlap at all, but the gaps under the drones are never seen:
  the coverage threshold cannot be reached.
- **Choose the distance from the turn radius**: not needed for now. A U-turn of the side-scan drone
  is 17 m wide, less than the 35 m of a pair: the sonar sets the distance, not the turn.
- **The lawnmower in the live demo too**: rejected for now, the demo keeps Boids.
