# ADR-0016: Separate what the engine knows from what a drone knows

[Français](0016-what-the-engine-knows-and-what-a-drone-knows.fr.md)

## Status
Proposed
Date: 2026-12-14

## Context
The score (#82) compares fleets and search patterns. It is only worth something if each simulated
drone decides from what a real drone would know.

Until now a search pattern received the whole simulated world (`SearchPattern.steer(Agent, World)`),
with the position of the wreck. Boids did not use it, but nothing stopped the next pattern from
doing it, by mistake or not. The engine also decided alone that a drone had detected the wreck.

Three planned issues need this line to be clear: the navigation error (#209), the acoustic modem
(#180) and the false contacts (#189). We also want to be able, later, to run the decisions of a
drone on a separate computer, for example a Raspberry Pi, connected to the simulation.

## Decision
The rule: **the sea is in the engine, the decisions are in the drone.**

| | Engine | Drone |
|---|---|---|
| Position | the true one | the one it estimates |
| Search sensor | knows where the wreck is, computes the chance to see it, draws the result | receives a measure: echo or no echo |
| Contact | checks what it is (with #189; for now every echo comes from the wreck) | decides to report it |
| Moves | applies the speed, the turn rate, the walls and the obstacles | chooses where to go |
| Ascent | moves the drone up to the surface | decides when to start |
| Wreck, true coverage | knows them | never knows them |

1. **A package for the drone**, `domain.onboard`. `OnboardSoftware` is the only door between the
   engine and the decisions of a drone. It answers three questions: where to go (`SearchPattern`),
   is this measure a contact, and must I come back up (`AscentDecision`).
2. **`DroneKnowledge` holds everything a drone knows**: its estimated position and speed, the other
   drones it knows, the limits of the search area, the depth of the seabed, the obstacles, and the
   predator of the live demo. The engine fills it in one place, `PerfectKnowledge`. For now it
   gives the truth.
3. **The detection draw stays in the engine** (`SimulatedSensors`). Whether an echo comes back
   depends on the sea. Giving the drone a chance of 30 % to see the wreck would already tell it
   that the wreck is near.
4. **An architecture test guards the package.** It lists what `domain.onboard` may use, so a new
   class of the engine is forbidden from its first day. Every search pattern and every ascent
   decision must be in this package.

## Consequences
+ A search pattern that reads the wreck or the world no longer passes the build.
+ #209 and #180 change what `PerfectKnowledge` gives, not the search patterns.
+ The results are the same as before: the golden masters did not change, and three fleets keep
  their score on 300 scenarios (34.3 %, 16.3 % and 25.0 %).
− The engine builds one `DroneKnowledge` for each drone at each step. Scoring 10 side-scan drones
  took 10.2 s before and about 10.5 s now (300 simulations, 12 h limit time, 7 x 7 km).
− Boids draws its wander force from one random generator shared by the whole swarm. A real drone
  would have its own. This tells nothing about the wreck, but losing a drone changes the draws of
  the others. Fixing it changes the trajectories, so it is left for another issue.
− A drone does not know who it is yet: `DroneKnowledge` has no launch order, no data sheet and no
  clock, because Boids does not need them. The lawnmower (#156) will add what it needs to give
  each drone its lines.
− A contact has no position yet: it comes with the estimated position (#209).
− The drone gives a steering force, not a heading and a speed. The engine turns it into a move.

## Alternatives considered
- **Keep `World` and forbid the wreck in code review**: rejected, a review can miss it and the
  score would be wrong without any sign.
- **A read-only view of `World` without the wreck**: rejected, it would still give the true
  position of every drone, which #209 must hide.
- **Let the drone draw its own detection**: rejected, it would need the chance to see the wreck,
  so a hint about its position.
- **A list of forbidden classes in the architecture test**: rejected, each new class of the engine
  would be allowed until someone adds it to the list.
