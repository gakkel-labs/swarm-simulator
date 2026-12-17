# ADR-0021: Ant colony + Boids, the marks as one more force

[Français](0021-ant-colony-boids-marks-as-a-force.fr.md)

## Status
Proposed
Date: 2026-12-17

## Context
Issue #159 asks for the last search pattern planned for step 2: the ant colony + Boids. The
drones must stay together as a swarm, and still avoid the places already searched. The issue
says: "the ant colony marks (#157) become one more force, added to the Boids rules between
drones", and the weight of this force is a setting of the fleet configuration.

The ant colony (ADR-0020) already exists: each drone keeps its pheromone map, goes in straight
legs and announces each leg to the others. Boids exists too: separation, alignment, cohesion,
sides of the search area, obstacles.

The catalog has two models for the scoring: a torpedo drone with a side-scan sonar and a
manoeuvring drone with a forward-imaging sonar. The two other models are for the demo only. The
pattern must work for both sensors, and for the ones to come.

## Decision
**1. Boids flies the drone, the marks push it.** At each step, the force of the drone is the one
of Boids (all its rules), plus a mark force: a vector of length 1 towards a heading little
searched, times the **mark weight**. The heading is drawn with the probability rule of the ant
colony (16 headings, a look 1 km ahead, ADR-0020), in the shared code `MarkedHeadings`. With a
weight of 0, it is exactly Boids: the heading draws have their own random generator, so they do
not change the wander of Boids. The measures check it: with a weight of 0, every fleet has the
same score as Boids.

The weight is a setting of the fleet configuration (`AntColonyBoids.markWeight`), 2 by default,
close to the separation weight of Boids (1.8). It is set with
`swarm.ant-colony-boids.mark-weight`, for the scoring and the optimizer.

**2. The heading is kept for one leg.** Drawing a heading at each step would cost a lot (16 looks
at the map) and make the drone zigzag. The drone keeps the same heading for one leg: 60 s at its
cruise speed, longer when its sensor needs longer straight lines (the minimum leg of ADR-0020:
300 m for a side-scan sonar, none for a forward-imaging sonar), at least 4 turn radiuses (a
torpedo turns wide) and at least two cells. At each new draw, it marks on its map its track since
the draw before. It also draws a new heading when its own would take it out of the search area,
near a side: with a heavy weight, the mark force would beat the walls of Boids and press the
drone against the side until the end of the leg.

A first version kept 60 s for every sensor. With 20 side-scan drones, the mission success
probability fell to 72 % (92 % for Boids): legs of 90 m, too short for the image of a side-scan
sonar, and the coverage with no wreck stayed just under the threshold (94.1 % on average, for
95 % asked). Taking the length of the leg from the sensor fixes it, without handling one sensor
apart.

**3. A new message: the position and the velocity, every 2 minutes.** A Boids drone does not
choose its leg in advance: its heading changes at each step, pushed by its neighbors. So it
cannot announce A→B like the ant colony. As planned in ADR-0020, it sends
`DroneMessage.Position`: its index, the number of the message, its position to the metre and its
velocity to the centimetre per second, about 10 bytes. A drone that hears it:
- keeps the track of the other one until its next message (position + velocity × 2 min) as an
  **intention**, in the intention map of ADR-0020 (half-life of 15 minutes);
- marks as searched the straight track since the position before of the same drone, when the
  two messages follow each other;
- after a **lost message**, marks nothing; a message heard again, or late, is ignored.

The straight line between two positions cuts the turns. ADR-0020 measured that it costs little
with messages every 2 minutes. For 20 drones, it is about 13 bits per second, like the leg
announcements. As before, each drone hears every message at once; the acoustic modem (#180) will
add the delays, the losses and the range, in the engine only.

**4. By default, the marks "searched" no longer fade**, for both ant colonies. ADR-0020 made
them fade by half in 6 h, like the pheromone of a real ant, which must go when the food is gone.
But a wreck does not move: a place searched stays searched. Each pass still adds 1 to the mark,
so once the search area is covered, the drones go by themselves where the fewest passes were
made, with no fading. Fading becomes a setting of the fleet configuration: unset by default,
`swarm.ant-colony.mark-half-life-hours` to bring it back (for example 6). The **intentions** still
fade in 15 minutes: the one of a lost drone must go, or the others would avoid forever a place
nobody searched. This changes decision 1 of ADR-0020 on this point.

**5. Not in the default list of the optimizer**, like the ant colony: the operator adds
`ant-colony-boids` to compare.

## Consequences
- Boids stays visible: it moves the drones, and the ant colony + Boids with a weight of 0 is
  Boids.
- The drones keep their neighbors: cohesion and alignment hold them in a group. It is the
  expected interest of this pattern, when the range of the modem counts (#180): a drone alone
  hears nothing.
- `DroneMessage` has a third kind: `StripCenter` (ADR-0019), `Leg` (ADR-0020), `Position`.
- The heading choice from the marks is shared with the ant colony (`MarkedHeadings`): a change of
  the rule changes both patterns.
- The measures of the table below use the fading of 6 h; the ones with no fading follow.
- The settings (60 s, 2 minutes, weight of 2) are first choices. The optimizer may try several
  weights later; for now, the operator chooses one per run.

## First results (2026-12-17)
Same settings as ADR-0020: optimizer, 4 × 4 km, 12 h, seed 42, 300 scenarios, highest loss risk
(`extreme`). Mission success probability; the margin of error is about ±4 to ±6 points. The
lawnmower column comes from ADR-0020 (best line spacing). Boids and the ant colony were measured
again: the same numbers as in ADR-0020, so the shared code changed nothing.

| Fleet | Lawnmower | Boids (= weight 0) | Ant colony | Ant colony + Boids, 0.5 | Ant colony + Boids, 2 | Ant colony + Boids, 5 |
|---|---|---|---|---|---|---|
| 10 side-scan | 88.7 % | 65.0 % | 61.7 % | 60.0 % | 61.3 % | 62.7 % |
| 20 side-scan | 93.7 % | 92.3 % | 93.0 % | 92.7 % | 94.0 % | 92.7 % |
| 10 forward sonar (manoeuvring) | 83.3 % | 60.7 % | 56.3 % | 57.3 % | 60.0 % | 57.7 % |
| 20 forward sonar (manoeuvring) | 92.0 % | 93.0 % | 92.3 % | 91.3 % | 93.3 % | 95.7 % |

Mean coverage with no wreck, 20 drones: side-scan 96.7 % (Boids), 96.3 % (ant colony), 96.5 %
(ant colony + Boids, weight 2); forward sonar 97.2 % (Boids), 99.0 % (ant colony), 99.0 % (ant
colony + Boids, weight 2).

What it says:
- **Every pattern with no plan of lines is within the margin of error of the others.** The ant
  colony + Boids does neither better nor worse than Boids or the ant colony, whatever the weight.
- **With 10 drones, the lawnmower keeps a lead of more than 20 points**, for the reason of
  ADR-0020: the fleet has just the time to cover the search area once.
- **The marks cover better than Boids alone with 20 forward-sonar drones** (99.0 % against
  97.2 %), while the success probability stays within the margin.
- **No weight stands out.** 2 stays the default.
- As for the ant colony, the interest is not on a flat seabed with perfect messages. It will come
  with the limited range of the modem (#180), then the obstacles and the real seabed (step 3.5).

### With or without fading (2026-12-17)
Same settings, weight of 2. "6 h" is the fading of ADR-0020, used in the table above; "never" is
the new default.

| Fleet | Ant colony, 6 h | Ant colony, never | Ant colony + Boids, 6 h | Ant colony + Boids, never |
|---|---|---|---|---|
| 10 side-scan | 61.7 % | 58.7 % | 61.3 % | 60.3 % |
| 20 side-scan | 93.0 % | 92.0 % | 94.0 % | 93.7 % |
| 10 forward sonar (manoeuvring) | 56.3 % | 57.3 % | 60.0 % | 56.7 % |
| 20 forward sonar (manoeuvring) | 92.3 % | 94.0 % | 93.3 % | 96.0 % |

Everything is within the margin of error: on a mission of 12 h, fading does not change the
result. "Never" stays the default because it fits a wreck that does not move, and fading stays
possible for longer missions or a moving target.

## Alternatives considered
- **The legs of the ant colony, with the separation of Boids added**: it would be mostly the ant
  colony. ADR-0020 already noted that the marks keep the drones apart, so separation alone brings
  almost nothing. Refused: Boids would not be visible.
- **Drawing the heading at each step**: too costly, and the drone zigzags.
- **Keeping 60 s for every sensor**: measured above, bad for the side-scan sonar.
- **Removing fading with no setting**: refused, the operator keeps both options to compare.
- **Announcing legs like the ant colony**: a Boids drone does not know its leg in advance.
- **A force that follows the slope of the marks around the drone** (gradient): more "Boids", but
  it only looks around the drone. ADR-0020 showed that a drone must look far (1 km) to leave a
  place already searched.
