# ADR-0019: Spread the lawnmower strips from short messages between drones

[Français](0019-spread-lawnmower-and-drone-messages.fr.md)

## Status
Proposed
Date: 2026-12-15

## Context
With the lawnmower (#156, ADR-0017), each drone sweeps a fixed block of lines. When a drone is
lost, or goes up because of a technical problem, its block is never searched again.

The first idea (#158) kept the fixed blocks, added the Boids separation as a safety distance, and
let a neighbour take over a silent block. It was closed: the safety distance added almost nothing,
and the take-over was a hand-written rule, not a swarm behaviour. #233 replaces it.

Two facts shape the decision:
- **Drones do not surface at the same time** (position fix, technical problem), and they are
  launched one after the other: a silent drone is not always a lost drone.
- **Drones talk very little under water.** Research trials did use acoustic messages between
  drones (GOATS 2002, MONSUN), but at about 10 to 100 bits per second, with losses. In real
  searches (AF447) the drones did not talk to each other. The systems sold today (Exail UMIS) go
  through a surface relay (DriX) and a central software: a star, not a mesh.

## Decision
**1. Each drone tells the middle of its strip.** A `DroneMessage` holds the place of the sender in
the launch order and the middle of its strip: a few bytes. `DroneKnowledge` now has what a drone
*hears* (`messagesHeard`) apart from what it *sees* (`otherDrones`), and its clock. For now every
searching drone hears every message at once (`PerfectKnowledge`). This is an **assumption**, taken
from research trials, not from what is done in operations today. The realistic channel is a
surface relay, like DriX, which our drone carrier could be. The acoustic modem (#180) will add the
delays and the losses, in the engine only.

**2. The strips come from the separation rule of Boids, used alone.** The middle of my strip goes
halfway between the middles of my nearest west and east neighbours still there; a side of the
search area acts as a mirror. With every drone there, the strips have the same width. When a
drone is gone, the drones next to it move apart and share its width; several drones lost in a row
leave no strip unsearched. In robotics this is called a dispersion: a real swarm behaviour (no
drone decides for the others), but **not the full Boids** (no alignment, no cohesion: the lines
already give the heading). The name says so: `lawnmower-spread`, not "lawnmower + Boids".

**3. A silent drone is forgotten only after a wait.** 30 minutes by default
(`SpreadLawnmower.DEFAULT_SILENCE`): longer than a stop at the surface for a position, shorter
than the search. A drone never heard yet may still be diving: it is forgotten 30 minutes after the
drone launched just before it (or one launched after it) is known to search.

**4. The lines stay the lines of the lawnmower.** A drone sweeps the lines of ADR-0017 that are in
its strip, so the spacing stays regular. It changes its strip only at the end of a line, never on
its way to its first line. When its strip changes, it first sweeps the lines it has not seen in
this pass, then starts a new pass over its whole strip.

**5. The optimizer can try it, but not by default.** `lawnmower-spread` in
`swarm.optimizer.search-patterns`, with the same line spacings as the lawnmower. It is left out of
the default list: it makes each run half as long again.

## Consequences
- The fleet still searches the whole search area when drones are lost, with no rule about who
  takes over.
- `DroneKnowledge` separates seeing from hearing: the modem (#180), the ant colony marks (#157)
  and a real drone on a separate computer can use the same messages.
- A strip that changes during a line waits for the end of the line.
- A drone that goes up as planned, at the end of its search, falls silent like a lost one: 30
  minutes later its neighbours spread over lines it has already seen. The drones go up a few
  minutes apart, so this costs little; a last message "I go up" can fix it with the modem (#180).
- The wait for a drone never heard assumes the drones of a fleet dive the same way. A fleet that
  mixes slow and fast divers may need a longer wait. The optimizer tries one model per fleet.
- With perfect messages the strips settle in a few steps; with the real modem they will be slower.
- The lawnmower alone stays the reference with no communication: the optimizer tells whether the
  messages are worth it.

## First results (2026-12-15)
Optimizer, 4 x 4 km, 12 h, seed 42, 300 scenarios, side-scan and hovering drones, 10 and 20 of
each. With the highest loss risk (`extreme`), a mission loses only 0.2 to 0.4 drone on average.
The spread lawnmower and the lawnmower then stay inside each other's margin of error: 87.7 %
against 83.0 % (10 side-scan drones, pairs), 91.0 % against 88.7 % (10 side-scan drones, lines
every 35 m), 91.7 % against 93.7 % (20 side-scan drones, lines every 35 m), 94.0 % against 92.0 %
(20 hovering drones). The spread lawnmower is ahead in 5 fleets out of 6, but no difference is
proven yet: it needs missions where drones are really lost, or much longer ones. This was
expected.

## Alternatives considered
- **Fixed blocks and take-over of a silent block (#158)**: closed, a hand-written rule.
- **Each drone counts the drones still there and takes its share by rank**: simpler, no message
  content, but a global computation, not a rule between neighbours.
- **The drone carrier gives new strips (like Exail's central software)**: realistic today, but no
  swarm left. Noted in #120 to compare later.
- **Separation on the true positions of the neighbours**: a drone moves across its whole strip
  while it searches, so the strips would shake all the time.
