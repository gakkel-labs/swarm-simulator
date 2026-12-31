# ADR-0029: Recover each drone on the station that the plan keeps for it

[Français](0029-recover-drones-on-their-planned-station.fr.md)

## Status
Proposed
Date: 2026-12-31

Partly supersedes [ADR-0014](0014-drop-dive-ascent-and-recovery.md): the recovery queue.

## Context
The drone carrier plans the end of the mission before it starts (ADR-0014). Going back from the
limit time, `DropAndRecoveryPlan` gives each drone a recovery station and a latest time to be at the
surface. But the plan did not keep the station. `RecoveryQueue` then sent the first drone at the
surface to the first free station, whatever the plan said.

With one station, both agree. With several stations and different recovery times, the recovery could
end after the limit time, even when every drone was at the surface in time (#219). An example with
2 stations and 3 drones, all at the surface 2 h before the limit time:

| Drone | Recovery time | First free station | Planned station |
|---|---|---|---|
| A | 1 h | station 1, ends 1 h before the limit time | station 2, ends 1 h before the limit time |
| B | 1 h | station 2, ends 1 h before the limit time | station 2, ends at the limit time |
| C | 2 h | station 1, **ends 1 h after the limit time** | station 1, ends at the limit time |

The score already counts a mission that ends after its limit time as a failure. So a fleet that the
plan accepts could fail only because of the recovery order.

## Decision
1. **The plan keeps the station.** `PlannedDrone` has a `RecoverySlot`: the station and the
   latest start of the recovery.
2. **Each drone is recovered on its planned station**, as soon as it is at the surface and this
   station is free. On each station, the first drone at the surface is the first recovered.
3. **The promise**: when every drone is at the surface in time for the plan, the last recovery ends
   within the limit time, whatever the number of stations, the recovery times and the drones lost.

Why it is true: take the last group of drones that one station recovers without a pause. The pause
before it means that none of them was at the surface before the group started. The one that the plan
puts first among them was at the surface early enough to recover it and all those planned after it
on this station before the limit time. So the whole group fits. A lost drone only removes work.

## Results
The mission of `examples/mission.json` (7 x 7 km, 12 h), before and after, with seed 42 and 300
scenarios for each configuration:
- **`large-swarm-carrier`, 2 stations**: the scores, the estimated times and the hours in the water
  of the evaluation plan do not change, for the 30 side-scan drones and for the 36 side-scan + 4
  hovering drones, with two versions of Boids and two lawnmowers.
- **One station**: the smoke plan gives the same result. The order is the same as before.

So this decision fixes a promise more than a score. A test draws 5,000 small fleets with mixed
recovery times (`RecoveryWithinLimitTimeTest`): it fails with the single queue.

## Consequences
+ A fleet accepted by the plan is always recovered within the limit time.
+ The drone knows its station before it dives: no order has to be sent at the surface. This is also
  more discreet, which counts for mine countermeasures.
- A drone can wait for its station while another one is free, for example after a loss. The mission
  can then end a few minutes later than with a single queue, but never after the limit time.

## Alternatives considered
- **Keep a single queue and bring the drones back earlier**: rejected. A safe margin for any order
  takes search time from every drone.
- **Let the drone carrier send each drone to a station once it is at the surface**: kept for later
  (#264). It can use a free station when something does not go as planned, but it needs radio
  messages, which can be detected, and a rule that makes no other drone late.
