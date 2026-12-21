# Gakkel glossary

> Version française : [`glossaire.fr.md`](glossaire.fr.md)

This page fixes the words of the project. Everybody uses the same word for the same
thing: in the docs, on the screens, in the issues and in the code. These words will
become the objects of the code (Domain-Driven Design calls this the *ubiquitous
language*).

Each definition is short and written for non-technical readers. The column **In the
code** says if the word already exists in the code today (✅), or if it is planned (🔜).

More about the user: [`persona-operateur.md`](persona-operateur.md).

---

## 1. The mission

| Word | Definition | In the code |
|------|------------|:-----------:|
| **Mission** | A job given to drone fleets, with an objective, a search area and a time window. Example: find the wreck of an aircraft in a given search area. | 🔜 |
| **Mission file** | The JSON file where the operator writes the mission for a scoring or the optimizer: search area, seabed depth, drop point, limit time, loss risk, coverage goals, share of no-wreck scenarios. Only the problem, never the fleets to try. It is fully checked before any simulation: every error at once, with the field, the wrong value and what is expected. See [ADR-0022](../adr/0022-mission-file-and-evaluation-plan.md). | ✅ (`JsonMissionFile`, `examples/mission.json`) |
| **Evaluation plan** | The JSON file of what to try on a mission and how to score it: the fleets, each with its drone carrier, the search patterns, each with its versions (one set of Boids weights, one line spacing…), and the number of simulations, the seed and the success threshold. Each fleet, with each version, is a candidate fleet configuration; a scoring is a plan of one configuration. Fully checked with the mission file, the drone carriers and drone models looked up in the catalog. See [ADR-0022](../adr/0022-mission-file-and-evaluation-plan.md). | ✅ (`EvaluationPlan`, `JsonEvaluationPlanFile`, `PlanFleets`, `examples/evaluation-plan.json`) |
| **Version (of a search pattern)** | One way to try a search pattern in an evaluation plan: Boids with one set of weights, the lawnmower with one line spacing… Each version is tried as it is with every fleet, with no crossing. It can have a name, shown in the results. | ✅ (`SearchPatternVersion`) |
| **Campaign** | A sequence of missions that the operator prepares together. A campaign holds several missions; each mission keeps its own objective, search area and time window. Example: search a large region in several missions, one search area after another. Planned for later. | 🔜 |
| **Reference mission** | The mission used to build and test Gakkel first: the **civil search for a sunken wreck** (aircraft or ship). | — |
| **Other missions** | Missions Gakkel must also handle later: **inspection**, **seabed mapping (bathymetry)**, **mine countermeasures**, **scientific exploration** (take samples, deploy or recover instruments, measure the water). | — |
| **Objective** | What the mission must achieve. Example: "find the wreck", "map this area". | 🔜 |
| **Operator** | The person who prepares and follows the mission from the operations centre. Gakkel helps the operator; the operator decides. | — |
| **Operations centre** | The room (often on a research vessel) where the operator works. It receives the information sent by the drone carriers. | — |
| **Mission state** | Where the mission is in its life. Proposed states: *In preparation*, *Validated* (plan accepted), *In progress* (drones at sea), *Finished*, *Cancelled*. | 🔜 |
| **Mission phases** | The key moments of a mission for the operator: **Prepare**, **Launch**, **Detect**, **Confirm**, **Intervene**, **Close**. | 🔜 |
| **GO / NO-GO** | The decision to launch, or not, depending on the weather and sea traffic. | 🔜 |
| **Weather window** | The period when the weather allows the drones to be launched and recovered. | 🔜 |
| **Loss risk** | The probability of losing a drone during the mission. Drones are mostly lost through faults (leak, battery, navigation), worse where nobody can recover them. The operator picks a level for the search area: none, low, medium, high, extreme (0%, 0.2%, 2%, 5%, 15% loss per 24 h of diving). A simulation result gives the **lost drones**. See [ADR-0012](../adr/0012-loss-risk-replaces-the-predator.md) and [the studies](../loss-risk-research.md). | ✅ (*LossRiskLevel*) |
| **Forced loss** | A drone lost on purpose in a resilience test, at a chosen time: start, middle or end of the mission, or losses spread over the whole mission (one in each slice). It is separate from the loss risk: during this test the loss risk is set to none. Each run with losses is compared with its **twin without loss** (same scenario, same seed): the report counts the **broken successes**, the scenarios that succeed without loss and fail with it. See [ADR-0027](../adr/0027-fleet-resilience-with-forced-losses.md). | ✅ (`ForcedLosses`, `ResilienceCommand`) |
| **AIS** | The system that gives the position of nearby ships. The operator checks it before launch. | 🔜 |
| **Save / open a mission** | The operator can save a mission and open it again later, to reuse or change it. | 🔜 |
| **Advance preparation** | Preparing a mission at the base, before leaving: the operator plans the mission ahead and decides which drones and equipment to load. | 🔜 |
| **On-site preparation** | Preparing a mission on site, at sea: the operator opens a mission prepared in advance and adapts it to the real situation (weather, drones really on board, a failure). | 🔜 |
| **Mission report** | The final record: covered areas, contacts and their status, decisions taken. | 🔜 |

## 2. The fleet and the drones

| Word | Definition | In the code |
|------|------------|:-----------:|
| **Drone** | A machine without a crew. In Gakkel, the drones are underwater drones. A fleet uses detection drones and specialised drones. | ✅ (*agent*) |
| **Fleet** | One team that works together: **one drone carrier + one swarm + one or more specialised drones**. The operator coordinates several fleets. | 🔜 |
| **Drone carrier** | It carries the swarm, **drops** it in the search area, takes it back (**recovery**), talks to the swarm and relays information to the operations centre. It also deploys the specialised drones. It does not move in Step 2. | ✅ (scoring, `DroneCarrierSpecification`) |
| **Drone carrier sheet** | The technical values of a drone carrier model: how many drones it carries (**capacity**), how many it can launch at the same time (**launch stations**) and how many it can recover at the same time (**recovery stations**). Kept in the drone catalog, with the drones ([ADR-0014](../adr/0014-drop-dive-ascent-and-recovery.md)). | ✅ (`DroneCarrierSpecification`) |
| **Swarm** | A group of **detection drones** that move together, with no leader. The swarm does the **first detection** over the search area. | ✅ |
| **Detection drone** | A drone of the swarm. It explores the search area with its sensors and reports what it finds. | ✅ (*agent* `EXPLORER`) |
| **Specialised drone** | A drone sent by the drone carrier for a precise job on site. It has one role or several roles, for example **qualify a contact** (check what it is) or **intervene** on it (recover the black box, neutralise a mine). Later, other roles: **take samples** or **deploy an instrument** (and recover it). | 🔜 (type reserved) |
| **Torpedo drone** | A torpedo-shaped drone with one propeller at the back. It goes far and long, but it must move forward to manoeuvre and turns wide. It often carries a side-scan sonar, which needs straight lines. Example: Autosub6000. In the catalog: `side-scan-drone`. | ✅ (`side-scan-drone`) |
| **Hovering drone** | A small drone with several thrusters. It can turn on the spot, go backwards and hold its position, but it also moves forward to search; it does not stay in place. It is slower and has less endurance than a torpedo drone. Example: Girona 1000. In the catalog: `hovering-drone`. In French: *drone manœuvrant*. | ✅ (`hovering-drone`) |
| **Underwater glider** | A drone with no propeller: it changes its buoyancy and glides on its wings, in a sawtooth path between the surface and the bottom, at about 0.25 to 0.5 m/s. It lasts several months and talks when it surfaces. It carries no side-scan sonar: in Gakkel it could be a support drone (relay, water measures), not a wreck hunter. | 🔜 (not handled yet) |
| **Drone pool** | All the drones available at the base, with their state: **ready**, **in maintenance** or **spare**. A drone can fail during a mission (or during a simulation); the backend can then propose **reserve drones** to take with the fleet. | 🔜 |
| **Fleet configuration** | The choice of drones for a mission: how many, which types, which settings. The backend can test many configurations and propose the best one. But this is a help, not a must: the operator can also choose the configuration themselves. Today it holds the drone models and how many of each, the search pattern and, for a scoring, the drone carrier. | ✅ (`FleetConfiguration`) |

## 3. How a fleet works: Drop, Detect, Confirm, Intervene

| Word | Definition | In the code |
|------|------------|:-----------:|
| **Drop** | Step 1. The drone carrier drops the swarm in the search area. | 🔜 |
| **Drop point** | Where the drone carrier drops the swarm, at the surface, inside the search area. Set in the mission. In Step 2 there is one drop point and the drones dive straight down from it; several drop points come with #198. | ✅ (`DropPoint`) |
| **Launch time / recovery time** | How long the drone carrier takes to put one drone in the water, and to take it back on board once it is at the surface. They depend on the drone model (a small drone is quicker to handle than a heavy torpedo), so they are part of the drone specification. | ✅ (`LaunchAndRecovery`) |
| **Detect** | Step 2. The swarm, now in the water, explores the search area with its sensors. When a detection drone sees a suspect object, it reports a **contact** to the drone carrier, which relays it to the operator. At this stage a contact is only a *possible* target: nobody knows yet if it is the wreck or a rock. | ✅ (simple version) |
| **Confirm** | Step 3. The drone carrier deploys a specialised drone to go and look at one contact up close. Detect says "there is something here"; Confirm says "yes, it is the wreck" or "no, it is not". The operator gives the order, or lets Gakkel do it automatically. | 🔜 |
| **Intervene** | Step 4. A specialised drone takes care of the confirmed contact: for example it recovers the black box or neutralises a mine. Confirm says "it is the wreck"; Intervene does something about it. | 🔜 |
| **Manual / automatic dispatch** | Chosen during preparation: the operator sends each specialised drone themselves, or Gakkel sends it automatically. The operator can take back control at any time. | 🔜 |

## 4. The search

| Word | Definition | In the code |
|------|------------|:-----------:|
| **Search area** | The part of the sea to search, often 50 to 100 km². | ✅ (*world*) |
| **Search pattern** | The way the drones move to cover the search area. It is a setting of the fleet configuration. Patterns planned for step 2: **lawnmower** (parallel lines), **Boids** (free flocking), **lawnmower + Boids**, **ant colony** (drones avoid places already searched) and **ant colony + Boids**. Today Boids, the lawnmower, the spread lawnmower (instead of lawnmower + Boids, ADR-0019), the ant colony (ADR-0020) and the ant colony + Boids (ADR-0021) exist; all but Boids are for the scoring only. | ✅ (`SearchPattern`, `BoidsSearchPattern`, `LawnmowerSearchPattern`, `SpreadLawnmowerSearchPattern`, `AntColonySearchPattern`, `AntColonyBoidsSearchPattern`) |
| **Pheromone map** | For the ant colony: what one drone believes is already searched, a grid over the search area with one mark per pass, which does not fade by default (a wreck does not move, ADR-0021); the operator may make it fade. Each drone keeps its own, filled with its own track and the legs the other drones announce: a drone cannot mark the sea like an ant marks the ground. | ✅ (`PheromoneMap`) |
| **Leg** | For the ant colony: a straight part of the track of a drone, from where it thinks it is (A) to where it wants to go (B). A drone announces each leg it starts; the others keep it as an **intention** (they keep away from it) and mark the leg before as searched. | ✅ (`DroneMessage.Leg`) |
| **Mark weight** | For the ant colony + Boids: how much the marks count next to the Boids rules. The marks push the drone towards a heading little searched; at 0, it is Boids alone. A setting of the fleet configuration. To tell where they are, these drones send their position and velocity every 2 minutes, because a Boids drone does not know its leg in advance. | ✅ (`AntColonyBoids.markWeight`, `DroneMessage.Position`) |
| **Coverage** | The part of the search area already searched. The goal is no gaps and no overlaps. The simulation counts the seabed that went through the useful band of a search sensor at least once ([ADR-0015](../adr/0015-coverage-and-end-of-the-search.md)). | ✅ (`SeabedCoverage`) |
| **Target** | In the simulation, the object to find (the "wreck"). In the live demo the operator places it with a click in the viewer; in a batch run the scenario sets it at the start, or there is none. | ✅ |
| **Contact** | Something a drone has detected and that could be the target. A contact must be checked. Status: *to review*, *confirmed*, *dismissed*. | 🔜 |
| **Detection** | The moment the search sensor of a drone "sees" the target: its beam passes over the target, or the target comes into its fan, and the detection chance is drawn (#179). The drone receives an echo and reports a contact (#216). | ✅ (`SensorDetection`, `SimulatedSensors`) |
| **Onboard software** | What runs in a drone: it decides where to go, if a sonar echo is a contact, and when to come back up. It only uses what the drone knows, never the position of the wreck ([ADR-0016](../adr/0016-what-the-engine-knows-and-what-a-drone-knows.md)). | ✅ (`OnboardSoftware`, `DroneKnowledge`) |
| **Sensor radius** | The distance at which a drone can detect the target (10 m in the live demo). It is the range of the drone's search sensor, read from its drone specification: one side of the side-scan sonar band, or the length of the forward imaging sonar fan (#179, [ADR-0011](../adr/0011-model-assumptions-and-scale.md)). | ✅ |
| **Sonar** | The underwater sensor that "sees" with sound. Simulated later. | 🔜 |
| **Side-scan sonar** | The search sensor of a detection drone. It sees a band of seabed on each side (50 m), not right under the drone (blind gap), and its detection chance falls with range. | ✅ (`SearchSensor.SideScanSonar`, #179) |
| **Swath** | The band of seabed a search sensor sees as the drone moves. The lawnmower spaces its lines from it ([diagram](#diagram-swath-nadir-and-line-spacing)). Boids keeps two drones apart by the wider of their two swaths (#245). | ✅ (`LineSpacing`, `SearchSensor.swathWidthMeters`) |
| **Line direction** | The way the lines of the lawnmower go over the search area: south-north or west-east. The spread lawnmower has the same setting (#250). Without a choice of the operator, the one where the busiest drone has the shortest way (#225). See [ADR-0025](../adr/0025-lawnmower-line-direction.md). | ✅ (`LineDirection`) |
| **Nadir** | The point of the seabed right under the drone. The side-scan sonar does not see around the nadir: this is the gap the next line must cover ([diagram](#diagram-swath-nadir-and-line-spacing)). | 🔜 |
| **Working altitude** | The height above the seabed where a search sensor works well (15 m for the side-scan sonar). | 🔜 |
| **Seabed following** | The drone keeps its working altitude: if the seabed rises, the drone rises. The search pattern only decides the horizontal moves. | 🔜 |
| **Forward imaging sonar** | The search sensor of a small 4-thruster detection drone. It gives an acoustic image of a fan of seabed in front of the drone (about 130° wide, up to 120 m), with no gap under it. A drone that turns on the spot can sweep it all around itself ([drone catalog](../drone-catalog.md)). The engine detects in this fan, with one chance when the target comes into it (#179). | ✅ (scoring, `SearchSensor.ForwardImagingSonar`) |
| **Forward obstacle sonar** | A navigation sensor that sees a cone in front of the drone (about 100 m). A drone sees an obstacle only there. | 🔜 |
| **Drone specification** | The technical values of a drone model: speeds (cruise, dive, ascent), turn rate, working altitude, endurance, energy reserve, launch and recovery times, sensors, acoustic modem. A value object: one per drone model ([ADR-0011](../adr/0011-model-assumptions-and-scale.md), [ADR-0014](../adr/0014-drop-dive-ascent-and-recovery.md)). | ✅ (`DroneSpecification`) |
| **Energy reserve** | The share of its endurance a drone keeps for safety (15% in the scoring catalog): it must reach the surface with this energy left. Not to be mixed up with the **reserve drones** of the drone pool. | ✅ (`DroneSpecification`) |
| **Drone model** | A kind of drone, with its own name and drone specification, for example `side-scan-drone`. A fleet configuration says which models and how many of each: a swarm can mix several models. | ✅ |
| **Drone catalog** | The list of drone models available, each with its drone specification, and of the drone carriers, each with its drone carrier sheet. It is a configuration file, not code: adding a model means adding one entry, with no rebuild ([format](../drone-catalog.md)). Later, the operator will edit it from the control station. | ✅ (`DroneCatalog`) |
| **Acoustic link** | The underwater radio-like link (with sound) between the swarm and the drone carrier. It is slow and can be cut. | 🔜 |
| **Acoustic modem** | The device each drone uses to send its position by sound (every 10 s, range about 1 km, some messages lost). Boids aligns with and joins the drones in the range of the modem (#245); the delays and losses of the messages come with #180. | ✅ (`AcousticModem`, range only) |
| **Score** | The **success probability** of a fleet configuration: the share of successful scenarios in the common set of scenarios. Example: "succeeds in 460 scenarios out of 500" = 92%. It comes with its **margin of error**: the two values between which the true probability lies, 95 times out of 100. Used by the backend to compare configurations ([problem sheet](problem-find-a-wreck.md)). | ✅ (`Score`) |
| **Scenario** | One case of the common set: where the wreck lies (or no wreck) and its seed. The same scenario always gives the same run. | ✅ (`Scenario`) |
| **Common set of scenarios** | The list of scenarios every fleet configuration is simulated on: the wreck at position A, B, C… (spread across the search area), plus scenarios with no wreck. Each scenario has its seed. All configurations run on the same scenarios, so the comparison is fair. | ✅ (`ScenarioSet`) |
| **Share of no-wreck scenarios** | The share of the scenario set where the wreck is not in the search area. The operator sets it in the mission, depending on their doubt (20% by default). | ✅ (`Mission.noWreckSharePercent`) |
| **Limit time** | The time when the mission must be over, from the first launch to the last recovery (drone energy, weather). Set by the operator in the mission. Going over it is a failure. | ✅ (`Mission.limitTime`, `EndConditions`) |
| **Estimated time** | The expected duration of a mission: the time under which 9 successful scenarios out of 10 end, at the real return of the fleet (last recovery). Going over it makes the mission late, not failed. | ✅ (`Score.estimatedTimeSeconds`) |
| **Coverage threshold** | The coverage to reach to show that the wreck is not in the search area. Chosen by the operator (95% by default). It is the least for a success: the drones go on searching up to the stop coverage, while there is time. | ✅ (`CoverageGoals.thresholdPercent`) |
| **Stop coverage** | The coverage where the search stops and the drones come back up. Chosen by the operator (99% by default), from the coverage threshold up to 100%. | ✅ (`CoverageGoals.stopPercent`) |
| **Resources used** | What a fleet used during a mission: the drones launched and their hours in the water, all drones together. Energy comes later (#197). | ✅ (`ResourcesUsed`) |

### Diagram: swath, nadir and line spacing

As a reminder, what the side-scan sonar of a detection drone sees, then how the lawnmower places its lines so that the nadir of one line is seen by the other line of its pair. Details in [ADR-0011](../adr/0011-model-assumptions-and-scale.md) for the sonar and [ADR-0017](../adr/0017-lawnmower-lines-in-pairs.md) for the lines.

```
          front view, the drone comes towards us

                       ●  drone
                      /|\        working altitude: 15 m
                     / | \
                    /  |  \
  //////////////////   |   //////////////////   seabed
  |<--- range ---->| nadir |<--- range ---->|
  |  15 to 50 m    | 2x15 m|    15 to 50 m  |
  |<----------------- swath ---------------->|
```

```
Cross-section of two pairs of lines, 35 m then 85 m apart (1 character = 5 m, # = seen by the sonar)

                  0      35               120    155 m
                  |      |                |      |
line 1  #######      #######
line 2         #######      #######
line 3                          #######      #######
line 4                                 #######      #######
```

## 5. Swarm behaviour (Boids)

| Word | Definition | In the code |
|------|------------|:-----------:|
| **Boids** | An algorithm by Craig Reynolds (1986): each drone follows simple rules with its close neighbours, and a group behaviour appears. No leader. | ✅ |
| **Separation** | Rule: don't get too close to your neighbours. | ✅ |
| **Alignment** | Rule: go in the same direction as your neighbours. | ✅ |
| **Cohesion** | Rule: stay close to the group. | ✅ |
| **Obstacle** | Something in the search area that drones must avoid (a sphere in the simulation). | ✅ |
| **Boundary** | The edges of the search area (in the simulation, the edges of the world). Drones are pushed back when they get too close. | ✅ |
| **Predator** | An animal that chases the drones, **only in the live demo**: it makes the scene lively and shows why a drone disappears. It is not a mission concept: batch runs never have one. On by default in the live view; it can be switched off. | ✅ (*Predator*) |
| **Wander** | A little random movement so the swarm does not look mechanical. | ✅ |
| **Swarm behaviour** | How the swarm behaved during the simulations: closest neighbour, near-collisions, spread and overlap. It sits next to the score and explains it, it never changes it (#195). | ✅ (`SwarmBehaviour`, `SwarmBehaviourSummary`) |
| **Safe distance** | Two detection drones closer than this are a **near-collision**. A setting of the evaluation plan, 10 m by default. | ✅ (`EvaluationPlan.safeDistanceMeters`) |
| **Near-collision** | Two detection drones that come closer than the safe distance. Counted once, when they enter it. Not a real collision: no drone is lost. | ✅ (`NearCollisionCounter`) |
| **Spread** | How far the drones are from the centre of the swarm. | ✅ (`SwarmSample`) |
| **Overlap** | The share of the searched seabed that was searched more than once. Some overlap is chosen (lines that see the seabed twice), too much is time lost. | ✅ (`SeabedCoverage.overlapPercent`) |

Details and formulas: [`../01-boids-rules.md`](../01-boids-rules.md).

## 6. Technical words

| Word | Definition | In the code |
|------|------------|:-----------:|
| **Backend** | The Java program that runs the simulation. It is the only one that decides what happens. | ✅ |
| **Viewer** (Unity) | The 3D display. It will let you follow a mission live and replay it afterwards, watching the drones move. It only shows what the backend sends; it decides nothing. | ✅ |
| **Control station** | The operator's web application, where the mission is defined (repository `mission-console`). The operator can create a mission there alone, from start to end, without using the simulation. | 🔜 |
| **Detailed view / simple view** | The two looks of the viewer. The detailed view shows 3D models and a real seabed, to present the project; the simple view shows plain shapes, to read the swarm behaviour. The V key switches ([ADR-0006](../adr/0006-detailed-and-simple-view.md)). | ✅ |
| **Replay** | Play again a mission that is finished, in the viewer, to see how the drones moved and what happened. | 🔜 |
| **Simulation** | A computer run that imitates the mission, to test it before going to sea. It helps the operator; it is not a required step. In the code, one simulation is one run of the engine with one seed. | ✅ |
| **Simulation profile** | How one simulation is run: `demo` (small search area, real time, shown in the 3D view) or `scoring` (real-size search area, steps of 1 s, as fast as possible, no display). Same engine, same rules. | ✅ (`SimulationProfile`) |
| **Scoring** | Many simulations of one fleet configuration on one mission, one for each scenario of the common set, run side by side. The score is computed from their results. | ✅ (`Scoring`) |
| **Agent** | The code name of a drone in the simulation. Its type says its role: `EXPLORER` (detection drone), `SPECIALIST` (specialised drone, type only reserved), `CARRIER` (drone carrier). | ✅ |
| **Tick** | One step of the simulation. The backend computes 30 ticks per second. | ✅ |
| **WorldState** | A "photo" of the simulation at one moment: drones, obstacles, demo predator, target. The backend sends one 20 times per second. | ✅ |
| **gRPC stream** | The connection that carries the WorldState from the backend to the viewer, non-stop. | ✅ |
| **Seed** | A number that sets the random choices. The same seed gives the same starting positions. | ✅ |
| **Simulation clock** | A time that belongs to the simulation, not to the computer. It will make runs repeatable and faster than real time. | 🔜 |
| **Optimizer** | The part of the backend that tries many fleet configurations on the same scenarios and proposes three, using the score: the safest, the fastest and the most economical. | ✅ |
| **NED** | The direction system used on the wire between the backend and the viewer: North, East, Down (depth). Inside, the backend uses East, Up, North ([ADR-0007](../adr/0007-coordinate-frames.md)). | ✅ |
