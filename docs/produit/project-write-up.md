# Project write-up: Step 2

> Version française : [`project-write-up.fr.md`](project-write-up.fr.md)

Written on 2026-12-18, during Step 2 ("Find the best fleet configuration"). One page on the problem,
the choices made, the first numbers, and what changed on the way.

## The problem

The operator prepares the search for a sunken wreck. The wreck position is known only roughly, the
search area may not contain it, and there are too many fleet configurations to compare by hand.
Gakkel simulates many missions before the real one and proposes the fleet with the best chance to
succeed. A mission succeeds when it ends before the limit time and the wreck is found, or when the
search area is covered above the coverage threshold (95 % by default) to show that the wreck is not
there. The north star metric is the **mission success probability**, computed on 300 scenarios that
every fleet shares. See the [problem sheet](problem-find-a-wreck.md).

## The main choices

- **A realistic scale for the score, a toy scale for the demo.** Real search areas (kilometres),
  real drone speeds and sonar ranges for the score; the Unity demo keeps its small world
  ([ADR-0011](../adr/0011-model-assumptions-and-scale.md),
  [ADR-0013](../adr/0013-simulation-events-and-end-of-a-run.md)).
- **Same seed, same result.** A fixed simulation clock (#80) and an ArchUnit test that guards it
  (#206), so every fleet is compared on the same scenarios
  ([ADR-0010](../adr/0010-sorted-drone-list.md)).
- **The drone carrier drops the drones one by one, they dive, search and come back up** before the
  limit time ([ADR-0014](../adr/0014-drop-dive-ascent-and-recovery.md)).
- **The engine knows the truth, each drone only knows what it sensed or was told**
  ([ADR-0016](../adr/0016-what-the-engine-knows-and-what-a-drone-knows.md)). This prepares a
  drone that runs its own code later.
- **Five search patterns**: Boids, the lawnmower
  ([ADR-0017](../adr/0017-lawnmower-lines-in-pairs.md)), the spread lawnmower with messages between
  drones ([ADR-0019](../adr/0019-spread-lawnmower-and-drone-messages.md)), the ant colony
  ([ADR-0020](../adr/0020-ant-colony-one-map-per-drone.md)) and ant colony + Boids
  ([ADR-0021](../adr/0021-ant-colony-boids-marks-as-a-force.md)).
- **The optimizer tries every fleet built from the drone catalog and proposes three**: the safest,
  the fastest and the most economical
  ([ADR-0018](../adr/0018-fleet-optimizer-first-version.md)), from a mission file that is checked
  before any simulation ([ADR-0022](../adr/0022-mission-file-and-evaluation-plan.md)).

## The first numbers

Search area 4 x 4 km, seabed 1,000 m deep, limit time 12 h, no loss risk, 300 scenarios per fleet
(20 % with no wreck), seed 42. **Ideal conditions**: flat seabed, no obstacles; the real seabed comes
in Step 3.5. The optimizer scored 48 fleets (2 drone models, 5, 10, 15 or 20
drones, the 5 search patterns) in 11 minutes on 11 threads.

| Fleet | Success probability | Estimated time | Hours in the water |
|---|---|---|---|
| **Usual method**: 10 side-scan drones, lawnmower every 35 m | 92.3 % | 12.0 h | 54.3 h |
| **Safest**: 20 hovering drones, ant colony + Boids | 96.0 % | 6.5 h | 59.4 h |
| **Fastest**: 20 hovering drones, lawnmower every 109 m | 90.0 % | 5.2 h | 51.2 h |
| **Most economical**: 10 hovering drones, spread lawnmower every 109 m | 88.0 % | 6.0 h | 35.8 h |

The estimated time is the one under which 9 successes out of 10 end. What this shows:

- The usual method succeeds well on this search area, but it uses the whole 12 h. The three
  proposed fleets end in about half that time. This leaves a margin before the limit time.
- With the same 10 side-scan drones, the search pattern alone moves the score from 65.7 % (Boids)
  to 95.7 % (spread lawnmower every 35 m). The choice of search pattern matters as much as the
  number of drones.
- Boids alone needs many drones: 20 side-scan drones reach 94.7 %, 10 only 65.7 %.
- The safest fleet is picked as the best of 48 on the same scenarios, which flatters it a little;
  its lead over the usual method may be luck. Its time saving is not.

## What changed, and why

- **The predator became a loss risk** for the score; the predator stays in the demo
  ([ADR-0012](../adr/0012-loss-risk-replaces-the-predator.md)). Published studies show that
  drones are lost through ordinary faults (leak, battery, navigation), almost never to something
  that chases them ([loss risk research](../loss-risk-research.md)).
- **Unity moved to Step 4 and the web to Step 3** (2026-11-23): the operator enters the mission on
  the web first; Unity only shows it.
- **Lawnmower + Boids (#158) was dropped** for the spread lawnmower (#233): the drones share the
  strips with short messages, so the strip of a lost drone is searched again
  ([ADR-0019](../adr/0019-spread-lawnmower-and-drone-messages.md)).
- **The reference fleet baseline (#134) was dropped**: the usual method is now one line of the
  optimizer output, so no separate tool is needed.
- **Two steps were added** (2026-11-25): Step 3.5 for real conditions (the real seabed) and
  Step 3.6 for the full fleet with specialised drones.

Next: the Step 2 demo (#85), then the web control station in Step 3.
