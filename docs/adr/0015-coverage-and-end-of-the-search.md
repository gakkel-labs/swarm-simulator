# ADR-0015: Compute the coverage with the detection rule, and go on searching after the threshold

[Français](0015-coverage-and-end-of-the-search.fr.md)

## Status
Proposed
Date: 2026-12-14. Decision 3 changed the same day with #217: the run ended on the threshold before.

Completes [ADR-0013](0013-simulation-events-and-end-of-a-run.md), which left the coverage
threshold to #133.

## Context
A mission is a success in two cases ([problem sheet](../produit/problem-find-a-wreck.md), section
4): the wreck is found, or the operator shows that it is not there, because the coverage reached
the **coverage threshold**. By default 20% of the scenarios of the score (#82) have no wreck.
Until now the engine did not compute the coverage, so all of them would have been failures.

Two questions had to be settled: what counts as covered, and what happens when the threshold is
reached while the wreck is there but was missed. Real searches meet this second case. The search
for MH370 stopped in 2017 after more than 120,000 km² of seabed, without finding the aircraft.
The wreck of flight AF447 lay in an area where earlier teams had already listened for its beacons.

## Decision
1. **A grid over the search area.** `SeabedCoverage` cuts it into cells of 10 m at most. A cell is
   covered when a wreck at its center would have had a chance above 0 to be detected. The coverage
   and the detection ask the same class, `SensorSweep`, so they cannot disagree. Only the drones
   that search cover seabed, and a cell counts once.
2. **Two coverages belong to the mission** (`CoverageGoals`), and the operator can change both.
   Every fleet compared on a mission has the same ones.
   - The **coverage threshold**, 95% by default: the least for a success with no wreck.
   - The **stop coverage**, 99% by default, up to 100%: the search stops there. A stop coverage
     below the threshold is an error: a mission with no wreck could never succeed.
3. **The threshold says if a scenario is a success, it does not stop the search** (#217). The
   wreck may lie in the last 5%, or the first pass may have missed it. The drones come back up as
   soon as one of these happens: the wreck is detected, the stop coverage is reached
   (`STOP_COVERAGE_REACHED`), or there is no time or energy left.
   - With no wreck, the scenario is a success if the coverage reached the threshold within the
     limit time.
   - With a wreck that was never detected, it is a failure, even at 100%: the operator concludes
     "no wreck here" and is wrong.
   - `ThresholdReached` keeps the time when the threshold was reached, and when the mission would
     have ended if the search had stopped there, ascent and recovery included. Two fleets that
     both search until the limit time are compared with it.
4. **Resources.** The result of a run gives the drones launched and their hours in the water,
   from the launch to the surface or to the loss. Drones still in the water at the end count until
   they are back up. The hours count up to the real end of the run, not to the threshold. Energy
   waits for a real energy use (#197).

The live demo computes none of this: it never ends.

## Consequences
+ A scenario with no wreck can succeed, so the score can be computed (#82).
+ The time left is used to look for a wreck that is still hidden.
+ The grid is ready for the overlap metric (#195).
− A scoring takes longer. For 300 simulations with a limit time of 12 h over 7 x 7 km, on a
  12-thread computer: 10 side-scan drones go from 7 s to 10 s, 10 hovering drones from 3 s to
  about 14 s.
− The last percents are long to cover. With Boids, 10 side-scan drones and no wreck over 2 x 2 km
  (limit time of 12 h, mean of 300 simulations):

  | Stop coverage | End of the mission | Hours in the water, all drones |
  |---|---|---|
  | 95% | 7.3 h | 38 h |
  | 98% | 8.4 h | 49 h |
  | 99% (default) | 9.3 h | 57 h |
  | 100% | 12.0 h, never reached (99.9%) | 100 h |

− With a loss risk, more drones are lost: they stay longer in the water after the threshold. The
  losses are counted up to the real end of the run.
− A fleet too small for the search area fails every scenario with no wreck. With Boids, 10
  side-scan drones cover about 52% of 7 x 7 km in 12 h.
− A cell counts as soon as its center is covered. On a line along the grid, the edge of a band can
  be up to half a cell (5 m) off, and a gap under 10 m wide can disappear. Boids headings vary and
  average this out. The regular lines of #156 must check it.
− The coverage is the true one, seen by the engine: no position error (#209), no current (#199), and
  the threshold is known at once, with no delay of communication. At sea the operator only knows an
  estimated coverage. The drones do not use the grid to steer.
− The search area of a scoring is limited to 10,000 km².
− One pass at the edge of the band covers a cell as much as a pass right in it, although the
  chance to see the wreck there is close to 0 (ADR-0011 chose this definition).

## Alternatives considered
- **End the run on the threshold**: first choice, dropped with #217. It made the mission shorter,
  but left time unused while a wreck could still be found.
- **Always go on up to 100%**: rejected as the default. Boids never reaches it, so every mission
  with no wreck would last until the drones must come back.
- **Raise the stop coverage by itself when the threshold is higher**: rejected. A setting must not
  change without the operator knowing it.
- **Go on searching after the threshold only when the wreck was missed**: rejected. The simulation
  would use something the operator does not know, and the score would be too high. The search now
  goes on in every scenario, with or without a wreck.
- **Compute the swath as a polygon and add the areas**: rejected. Overlaps and turns are hard to
  add up exactly, and the geometry of the sensors would be written twice.
- **Cells of 5 m or 25 m**: on a trial run the coverage was the same within 0.02 points. 5 m was
  about 3 times slower. 25 m is close to the size of the nadir gap (30 m) and could hide a gap
  between two regular lines (#156).
- **Energy as full batteries used**: rejected. With a battery that drains at a constant rate, it
  says the same thing as the hours in the water.
