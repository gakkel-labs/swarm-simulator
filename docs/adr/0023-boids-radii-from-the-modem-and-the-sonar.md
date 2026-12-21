# ADR-0023: Take the Boids radii from the acoustic modem and the search sensor

[Français](0023-boids-radii-from-the-modem-and-the-sonar.fr.md)

## Status
Proposed
Date: 2026-12-21

## Context
Until issue #245, one radius of 25 m decided which drones a Boids drone flocked with, for the
three rules of Reynolds (separation, alignment, cohesion). It was chosen in May 2026 to make the
Unity demo look nice, with no source.

The swarm behaviour of #195 showed the effect on `examples/mission.json`: the drones are launched
one by one, and they never meet. The closest neighbour was about 1.25 km away and the spread
about 2.4 km, so the Boids weights barely mattered. Yet 26 % of the searched seabed was searched
twice.

The drone catalog already gives what a real drone has: an acoustic modem that carries 1 000 m,
and a search sensor that sees a band of seabed (the swath) 100 m wide for the side-scan drone.

## Decision
**1. Two radii, like the zones of Couzin et al. (2002).** The model of animal groups of
[Couzin et al.](https://www.cs.princeton.edu/courses/archive/fall24/cos597C/bib/couzinKJRF.pdf)
has a small zone of repulsion inside larger zones of orientation and attraction; Reynolds also
gives each rule its own neighbourhood ([Reynolds, Boids](https://www.red3d.com/cwr/boids/)).
Gakkel keeps the three rules, their formulas and their weights, and changes only the distance
each rule looks at:

| Radius | Rules | Value |
|---|---|---|
| Hearing | alignment, cohesion | the range of the acoustic modem of the drone (`acousticModem.rangeMeters`): 1 000 m |
| Separation | separation | the wider of the two swaths of the pair (`SearchSensor.swathWidthMeters`) |

The swath is 2 × the range of one side for a side-scan sonar (100 m), and 2 × range ×
sin(field of view / 2) for a forward imaging sonar (217 m for the hovering drone; a fan wider
than a half turn counts as 2 × range). Closer than its swath, a drone sees part of the seabed its
neighbour sees.

**2. Each model has its own radii, read in the catalog.** There is no Boids setting for them any
more: `swarm.boids.perception-radius` and the field `perceptionRadiusMeters` of the evaluation plan
are refused with a message that says where the radii come from now.

**3. The swath of a neighbour comes from the mission, not from the message.** Before the dive,
each drone knows the model of every place of the fleet (`DroneIdentity`). A position message
only carries the place of its sender in the launch order, as it already did; the drone finds the
swath of that place. Both drones of a pair take the wider swath, so they agree, and one never
chases the other.

**4. Only the range of the modem for now.** The engine still gives each drone the true position
of the others, with their place (`KnownDrone`). The delays and the lost messages of the modem
come with #180.

**5. The weights stay our own choice.** No study we found gives Boids weights for underwater
drones: they stay at 1.8 / 1.5 / 1.5, and the evaluation plan can try others.

### Sources
- Spacing between underwater drones that search together: a safe distance of 100 m, a
  communication range of 500 m ([Li et al. 2025, JMSE 13(11):2072](https://doi.org/10.3390/jmse13112072));
  drones closer than 90 m are penalised because their sonars overlap, with a communication range of
  240 m ([Li et al. 2024, JMSE 12(7):1194](https://doi.org/10.3390/jmse12071194)).
- Range of real acoustic modems: 1 to 6 km, with less data the farther it goes
  ([EvoLogics S2C](https://evologics.de/acoustic-modems),
  [WHOI Micro-Modem](https://acomms.whoi.edu/wp-content/uploads/sites/20/2014/08/Micromodem1_2005.pdf),
  review [Ramesh et al. 2026](https://arxiv.org/abs/2601.12244)); about 90 % of messages delivered in
  sea trials ([Fraunhofer FKIE, 2026](https://techxplore.com/news/2026-11-buoys-communication-link-underwater-surface.html)).
- In French, the trade-off between range and data rate:
  [Lurton et al., *Acoustique & Techniques*](https://www.bruit.fr/revues/78_13284.PDF).

## Consequences
- **Boids is now a swarm.** The drones gather after the drop and keep about 90 m apart, the
  spacing of the studies. Before, they never met and the weights barely mattered.
- **Boids searches worse with today's weights.** The school is 100 to 400 m wide and sweeps one
  band of seabed, so the overlap more than doubles and the score is about halved:

Measured with the optimizer on `examples/mission.json` and `examples/evaluation-plan.json`
(7 × 7 km, 300 simulations per fleet, seed 42), before and after this ADR:

| Fleet, Boids "default" | Score | Closest neighbour | Spread | Overlap |
|---|---|---|---|---|
| 10 side-scan drones | 34.3 % → 18.3 % | 1 254 m → 91 m | 2 442 m → 106 m | 26 % → 57 % |
| 20 side-scan drones | 45.3 % → 23.3 % | 964 m → 88 m | 2 395 m → 132 m | 36 % → 70 % |
| 30 side-scan drones | 60.3 % → 26.3 % | 578 m → 80 m | 2 407 m → 159 m | 50 % → 79 % |
| 36 side-scan + 4 hovering | 61.7 % → 22.3 % | 517 m → 83 m | 2 352 m → 368 m | 55 % → 79 % |

The "spread-out" weights go the same way (30 drones: 62.3 % → 30.7 %). The lawnmower fleets do
not change: they do not use Boids.

  This was accepted on 2026-12-21: the radii follow real drones, and the weights stay our own
  choice. Finding weights that search better (less cohesion) is a follow-up, with the optimizer.
- **A setting is gone.** An old `swarm.boids.perception-radius` or `perceptionRadiusMeters` stops
  the start with a message, rather than being ignored without a word.
- **Each drone knows the swath of every place of its fleet.** A new drone model with a new
  search sensor must give its swath (`swathWidthMeters`).
- **The golden masters changed**: in the recorded scoring run the wreck is found at 502 s instead
  of 505 s.

## Alternatives considered
- **One radius for all, tied to the modem (1 km)**: refused. Separation would push against
  drones 800 m away, and cohesion would pull every drone to one place: the swarm would search the
  same seabed.
- **One separation radius of 100 m for every model**: refused. A hovering drone sees 217 m, and
  the demo drone 20 m: one value would be wrong for all but the side-scan drone.
- **The type of sonar in the position message**: refused. The message stays a few bytes; the
  place of the sender, already in it, is enough with the fleet of the mission.
- **The distance where the detection is sure (`fullProbabilityUntilMeters`) instead of the
  range**: not kept. Harder to explain, and further from the 90 to 100 m of the studies.
- **A rule to gather the drones after the drop**: not now. The drones already gather with the new
  radii (see the consequences).
