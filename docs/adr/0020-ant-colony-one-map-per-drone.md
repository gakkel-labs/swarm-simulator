# ADR-0020: Ant colony search, with one pheromone map per drone

[Français](0020-ant-colony-one-map-per-drone.fr.md)

## Status
Proposed
Date: 2026-12-15

## Context
Issue #157 asks for an ant colony search pattern: the drones leave a mark where they have
searched, the mark fades, and the drones prefer the places with no mark. The issue spoke of "a
grid shared by all the drones".

Real ants leave their pheromone on the ground, so every ant reads the same marks. A drone cannot
mark the sea. A grid shared by every drone, with no message, would be a magic shared memory: the
simulation would cheat.

Two facts weigh on the choice:
- **Drones talk very little under water.** Research trials used acoustic messages at about 10 to
  100 bit/s, with losses (ADR-0019). The drone catalog already plans an acoustic modem that sends
  the position of the drone.
- **The work on "digital pheromones" for drones keeps one map per drone.** The drones swap
  short messages to fill it
  ([a UAV pheromone model](https://arxiv.org/pdf/2210.06684)). Under water, this kind of indirect
  coordination is chosen precisely because acoustic links have little bandwidth
  ([Sensors, 2019](https://www.mdpi.com/1424-8220/19/19/4089/html)).

The drones are not all alike: a torpedo-shaped drone with a side-scan sonar turns wide and needs
straight legs for a good image; a small hovering drone with a forward sonar turns almost on the
spot.

## Decision
**1. Each drone keeps its own pheromone map (`PheromoneMap`).** A grid over the search area. A cell
gets +1 each time a drone is believed to have seen it, and the mark fades by half every half-life
(6 h by default): a place searched long ago slowly becomes worth a new look.

**2. The map is filled by the drone's own track and by leg announcements.** When a drone starts
a leg, it announces it once, in a `DroneMessage.Leg`: its launch index, the number of the leg,
where it thinks it is (A) and where it wants to go (B), in metres. About 10 bytes. A drone that
hears it:
- keeps A→B as an **intention**, in a second map whose marks fade by half in 15 minutes: it keeps
  away from where the other is going, and the intention is soon gone if that drone is lost;
- marks the **leg before** of the same drone as searched, from its start to the new A: the path
  really done, even when the drone did not reach its B exactly;
- after a **lost announcement** (the leg number shows the gap), marks nothing: a leg can end
  before its B (too late, or two turn radiuses away), so the drone cannot know where the lost
  leg went. An announcement heard again, or late, is ignored. Adding the start of the leg before
  to each announcement (4 more bytes) would recover one lost announcement exactly: #180 will
  weigh it against the losses.

A drone of the ant colony picks its legs in advance, so it knows B. Boids does not: its heading
changes at every step. Another pattern sends another message: for Boids or "ant colony + Boids",
a position with heading and speed at a fixed interval. `DroneMessage` becomes a sealed interface:
`StripCenter` (ADR-0019) and `Leg`.

A hovering drone announces a leg about every 2 minutes, a torpedo drone less often: for 20
drones, about 13 bit/s at most, inside the rates of the research trials. As for ADR-0019, every
searching drone hears every message at once for now: the acoustic modem (#180) will add delays,
losses and range in the engine only.

The first version sent a position every 2 minutes. Between two positions it drew a straight line,
but a hovering drone turns in almost every interval: the line cut the corners. The leg
announcement gives the exact path and the intentions.

**3. What a drone marks depends on its sensor (`SeenBand`).** A side-scan sonar marks a band on
each side of the track, but not the gap right under the drone, which it does not see. A forward
imaging sonar marks the whole width of its fan. The band is where the sensor has its full chance
of detection. `SearchSensor` is sealed, so a new sensor (a downward camera, a multibeam sounder)
must say what it marks before the code compiles. The cells are as wide as the band.

**4. A drone goes in straight legs, as long as the drone needs.** At the end of a leg, it looks at
16 headings and draws one at random, more likely where the mean mark along the leg is low: weight
`(1 / (1 + mean mark))^4`. This is the probability rule of the ant colony. It judges a heading by
the marks up to 1 km ahead (or up to the side of the search area), not only along the next leg:
in the middle of a searched place, every short leg looks the same and the drone wanders there.
The map of the drone holds this; no sensor reaches 1 km. A leg is as long as the
longest of: the minimum leg of the sensor (300 m for a side-scan sonar, none for a forward sonar),
4 turn radiuses of the drone, and 2 cells. A torpedo drone gets long legs; a small hovering drone
picks its next cell almost at every cell. The draw uses the random generator of the run, so the
same seed gives the same result.

**5. Honest name.** This is not the ant colony optimization of Dorigo, where the pheromone attracts
the ants to a short path. Here the mark repels and fades: it is a coverage by stigmergy. The
setting keeps the word of the glossary, `ant-colony`, and the code says what it is.

**6. The optimizer can try it, but not by default.** `ant-colony` in
`swarm.optimizer.search-patterns` and `swarm.scoring.search-pattern`, with settings fitted to the
sensor of each drone model.

## Consequences
- The ant colony needs no plan of lines: it fits any search area and any drone, and it keeps
  searching when drones are lost, with no rule about who takes over.
- It leaves small gaps that take long to find: a drawn heading does not cover the search area as
  evenly as parallel lines. The first results below show it.
- A drone believes what it heard: a position that is wrong (dead reckoning drift, #209) marks the
  wrong cells.
- **The results below are optimistic: the range is unlimited.** With a real modem (about 1 km in
  the catalog) on a 4 km search area, distant drones never hear each other, and each searches
  again what the other saw. A drone looks only 1 km ahead, so it mostly needs its neighbours,
  which it hears; the cost is overlap, not forgotten places. #180 will measure it, with three
  answers to compare: drones that relay what they hear (fewer hops for less bit rate), a surface
  relay (the drone carrier or a DriX-like drone, today's practice), or nothing more.
- **Coordinates in metres, not grid cells.** A shared mission grid (20 m cells, set by the drone
  carrier before the dive) would need 1 byte per coordinate instead of 2: about 6 bytes per
  announcement instead of 10, at ±10 m, and only up to 256 cells per side (about 5 km). The saving
  is small next to the header of a real modem frame, so metres stay for now; #180 will decide if
  the bit rate becomes the limit. The map of marks stays private to each drone either way: the
  mission grid would only number the seabed to talk.
- Two maps per drone cost memory: a 4 x 4 km search area with 20 m cells is 40,000 cells, 640 kB
  per drone in floats.
- The settings (half-life, 15 min for intentions, minimum leg of the side-scan sonar, 4 turn
  radiuses, 1 km ahead, weight power 4) are first choices, not tuned. The optimizer can try them
  later.

## First results (2026-12-15)
Optimizer with the settings of ADR-0019: 4 x 4 km, 12 h, seed 42, 300 scenarios, highest loss
risk (`extreme`), side-scan and hovering drones, 10 and 20 of each. Mission success probability;
the margin of error is about ±4 to ±6 points. For each lawnmower, the best line spacing.

| Fleet | Boids | Lawnmower | Spread lawnmower | Ants, 1st try | Ants, positions | Ants, legs |
|---|---|---|---|---|---|---|
| 10 side-scan | 65.0 % | 88.7 % | 91.0 % | 59.3 % | 62.3 % | 61.7 % |
| 20 side-scan | 92.3 % | 93.7 % | 91.7 % | 87.3 % | 93.7 % | 93.0 % |
| 10 hovering | 60.7 % | 83.3 % | 83.7 % | 49.3 % | 58.3 % | 56.3 % |
| 20 hovering | 93.0 % | 92.0 % | 94.0 % | 75.0 % | 92.7 % | 92.3 % |

The first try sent positions and looked only along the next leg (200 to 300 m). Looking 1 km
ahead ("positions") raised the mean coverage of 10 hovering drones from 71 % to 85 %, and of 20
of them from 91 % to 99 %. The leg announcements ("legs", the decision above) raise the coverage
of 10 hovering drones again, to 87 %, but the success probability stays within the margin of
error: with perfect messages, the cut corners cost little. Their worth is for #180, where
messages get lost.

What it says:
- **With 10 drones, the lawnmowers win by more than 20 points.** The fleet has just the time to
  cover the search area once: parallel lines waste nothing, drawn headings leave gaps and
  overlaps. The ant colony is then close to Boids.
- **With 20 drones, every pattern is within the margin of error of the others.** There is time to
  cover the search area, and the gaps get found.
- **The side-scan sonar suffers most.** The gap under the drone stays unseen until another leg
  passes beside it; with random headings, that takes long (no-wreck runs of 10 side-scan drones
  never reach 95 % coverage).
- The ant colony is not a better search for a flat seabed with no obstacle. Its interest is
  elsewhere: no plan of lines, any shape of search area, and later obstacles and real seabed
  (Step 3.5), where lines are hard to plan.

## Alternatives considered
- **One grid shared by all the drones, as the issue said**: simple, but a drone cannot read what
  another one never told it. Refused: the simulation would cheat.
- **Each drone with its own track only, no message**: honest and simple, but each drone would
  search again what the others saw. It is the case of a lost acoustic link; the modem (#180) will
  show it.
- **Send the whole map**: far too big for an acoustic modem.
- **Choose the next cell, not a leg**: fine for a hovering drone, bad for a side-scan sonar, whose
  image needs straight lines. The leg length from the drone and its sensor covers both.
- **The ant colony + Boids of the glossary**: kept for later. The separation of Boids could keep
  the drones apart, but the marks already push them away from each other's tracks.
