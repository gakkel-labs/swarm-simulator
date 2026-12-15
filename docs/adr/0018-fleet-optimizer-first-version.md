# ADR-0018: Try every fleet built from the catalog, and propose three

[Français](0018-fleet-optimizer-first-version.fr.md)

## Status
Proposed
Date: 2026-12-15

## Context
The score (#82) says how good one fleet is. The operator still has to guess which fleet to score.
The optimizer (#83) must try many fleets on the same mission and propose the best ones. The
problem sheet (problem-find-a-wreck, section 8) asks for three: the safest, the fastest and the
most economical. A scoring of 300 scenarios takes 6 to 13 s on 12 cores, so a few dozen fleets fit
in a few minutes. Later, the fleets to try will come from the database (Step 3).

## Decision
- **Where the fleets come from.** The optimizer reads them from `FleetsToTry`, a list in a fixed
  order. It does not know where they come from. In this first version, `CatalogFleets` builds them
  from the drone catalog. A database source can be added later without touching the optimizer.
- **Which fleets.** One drone model per fleet, no mixed fleets yet. Every model of the catalog
  except the demo-only ones. The numbers of drones 5, 10, 15 and 20 (a setting), never more than
  the drone carrier takes. Every search pattern: Boids; the lawnmower with the lines that fit the
  sensor (pairs 35 / 85 m for the side-scan sonar, ADR-0017); and, for a side-scan sonar, regular
  lines that see the seabed twice. Today: 2 models, 20 fleets.
- **Regular lines that see the seabed twice.** In the AF447 search (Metron report, 2011), the
  REMUS 6000 lines were 50 m closer than a range of about 650 m. Scaled to our sonar of 50 m per
  side: about 46 m. On 2 x 2 km they find more than the pairs (97.0 % against 87.7 %); on
  7 x 7 km the pairs win (38.7 % against 32.3 %). No spacing is the best everywhere, so both are
  tried.
- **Every fleet on the same scenarios**, scored one after the other; the simulations of one fleet
  run in parallel. The results keep the order of the fleets: the same master seed gives the same
  proposals.
- **Success threshold.** Set by the operator, 80 % by default. Only the fleets that reach it are
  proposed. When none does, nothing is proposed: the command says so and shows the safest fleet.
- **The three fleets.** The safest: best mission success probability. The fastest: shortest
  estimated time. The most economical: fewest hours of drones in the water (the problem sheet says
  "fewest resources"; the hours in the water are the resource the score already measures). On a
  tie, the fleet that loses fewer drones, then the first one tried.
- **Real difference or luck.** The fastest and the most economical fleets are compared with the
  safest one scenario by scenario. Only the scenarios that one fleet succeeds and the other fails
  count. The difference is called real when a fair coin would give such an uneven count less than
  5 times in 100 (sign test, also called McNemar test).
- **The rule "no demo-only model in a scoring"** moves from the settings into `Scoring`, so no
  way of building a fleet can skip it.

## Consequences
On 4 x 4 km, 1000 m deep, 12 h, 300 scenarios, seed 42: 20 fleets in 133 s on 12 cores.

| Proposed | Fleet | Score | Estimated time | Hours in the water |
|---|---|---|---|---|
| Safest | 20 x side-scan-drone, Boids | 94.7 % | 12.0 h | 81.9 h |
| Fastest | 20 x hovering-drone, lawnmower every 109 m | 90.0 % | 5.2 h | 51.2 h |
| Most economical | 10 x hovering-drone, lawnmower every 109 m | 86.7 % | 6.0 h | 35.8 h |

+ The operator gets three fleets with one command, and sees what safety takes in time and drones.
+ The 2-minute target of #83 is met without making the engine faster (#173 can wait).
− The safest fleet is picked on its score alone. 20 hovering drones with Boids score 94.0 % in
  6.8 h, a difference with the safest that may be luck; the operator only sees it in the list.
− Choosing the best of many fleets on the same scenarios flatters the winner a little. Scoring the
  three proposed fleets again on new scenarios would correct it.
− Mixed fleets make the number of fleets grow fast. They will need a quick first round on fewer
  scenarios, then 300 scenarios for the best ones only.

## Alternatives considered
- **A smarter search** (genetic algorithm, hill climbing): not needed while every fleet can be
  tried in a few minutes.
- **The safest fleet among those "not really different" from the best**: a better rule, kept for
  later; it needs a choice between those fleets that the operator has not made yet.
- **Several line spacings as a setting**: not needed now, the two spacings above cover both cases.
- **The economical fleet by the number of drones**: rejected, 20 drones for 5 hours spend fewer
  hours in the water than 10 drones for 12 hours.
