# Project write-up: Step 2

> Version française : [`project-write-up.fr.md`](project-write-up.fr.md)

Written on 2026-12-18, during Step 2 ("Find the best fleet configuration"), and updated on
2026-12-31 with new numbers: the first ones no longer matched the code. The problem, the choices
made, the numbers, and what changed on the way.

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
- **The optimizer tries every fleet of an evaluation plan and proposes three**: the safest,
  the fastest and the most economical
  ([ADR-0018](../adr/0018-fleet-optimizer-first-version.md)), from a mission file that is checked
  before any simulation ([ADR-0022](../adr/0022-mission-file-and-evaluation-plan.md)).
- **Boids settings taken from the equipment and from published studies**, no longer chosen by eye
  ([ADR-0023](../adr/0023-boids-radii-from-the-modem-and-the-sonar.md),
  [ADR-0024](../adr/0024-graded-separation-and-three-boids-settings.md)).
- **Losing drones on purpose** to measure how well a fleet holds up
  ([ADR-0027](../adr/0027-fleet-resilience-with-forced-losses.md)).

## The numbers

Search area 4 x 4 km, seabed 1,000 m deep, limit time 12 h, no loss risk, 300 scenarios per fleet
(20 % with no wreck), seed 42. **Ideal conditions**: flat seabed, no obstacles; the real seabed comes
in Step 3.5. The optimizer scored 64 fleet configurations (2 drone models, 5, 10, 15 or 20 drones,
8 versions of the 5 search patterns) in 27 minutes on 11 threads.

| Fleet | Success probability | Estimated time | Hours in the water |
|---|---|---|---|
| **Usual method**: 10 side-scan drones, lawnmower every 35 m | 93.7 % | 12.0 h | 54.0 h |
| **Safest**: 10 side-scan drones, spread lawnmower every 35 m | 96.7 % | 12.0 h | 53.4 h |
| **Fastest**: 20 hovering drones, lawnmower every 109 m | 90.7 % | 5.2 h | 51.0 h |
| **Most economical**: 10 hovering drones, lawnmower every 109 m | 86.7 % | 6.0 h | 35.5 h |

The estimated time is the one under which 9 successes out of 10 end. What this shows:

- **The usual method is hard to beat on success.** The safest fleet is only 3 points above it. It is
  the best of 64 on the same scenarios, which flatters it: its lead may be luck.
- **The gain is in time.** The fastest fleet ends in less than half the time of the usual method, for
  3 points less. A fleet that is not among the three is a good compromise: 20 hovering drones with
  the spread lawnmower every 35 m reach 96.3 % in 6.7 h.
- **The search pattern matters as much as the number of drones.** With the same 10 side-scan drones,
  the score goes from 38.3 % (Boids) to 96.7 % (spread lawnmower every 35 m).
- **A swarm that stays grouped is a poor searcher.** Boids reaches 41.0 % with 20 side-scan drones.
  Without cohesion (the "dispersion" version), the same drones spread out and reach 66.7 %, still
  below the lawnmower (86.7 %).

### When drones are lost

Same search area, 10 side-scan drones, 300 scenarios, drones lost at different moments of the
mission ([resilience test](../scoring.md#resilience-test-drones-lost-on-purpose)):

| Search pattern | No loss | 1 drone lost | 2 drones lost | 3 drones lost |
|---|---|---|---|---|
| Lawnmower, lines in pairs 35 / 85 m | 84.0 % | 69.3 % | 55.3 % | 52.0 % |
| Spread lawnmower, same lines | 84.3 % | 85.3 % | 83.0 % | 77.0 % |
| Boids | 38.3 % | 28.3 % | 28.3 % | 32.3 % |
| Ant colony + Boids | 46.3 % | 39.3 % | 44.0 % | 44.3 % |

The two lawnmowers start level. With 3 drones lost, the plain one drops by 32 points and the spread
one by 7, because its drones share the strips of the lost ones. The scores have a margin of error of
about 5 points: the small rises are noise. Some searches end before the last loss, which then does
not happen.

## What changed, and why

- **The conclusion on Boids was reversed** (2026-12-21). The first version of this page proposed
  "20 hovering drones, ant colony + Boids" as the safest fleet, with 96.0 %. It now scores 57.7 %,
  and Boids with 20 side-scan drones went from 94.7 % to 41.0 %. Before, the drones only saw their
  neighbours within 25 m, a value chosen for the demo, so they almost never met and searched
  alone. They now hear each other as far as the acoustic modem reaches (#245), so they really
  gather, and search the same places. This is the most likely cause; the effect of each change was
  not measured apart on this search area. Boids stays the origin of the project and the live demo.
  The spread lawnmower keeps its idea: no leader, each drone decides from short messages.
- **Two changes make the comparison fairer**: the lawnmower chooses the direction of its lines
  (#225, #250), and each drone has its own random generators, so losing one does not change the
  draws of the others (#223).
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
