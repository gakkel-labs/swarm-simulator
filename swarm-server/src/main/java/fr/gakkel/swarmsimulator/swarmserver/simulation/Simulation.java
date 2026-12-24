package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Agent;
import fr.gakkel.swarmsimulator.swarmserver.domain.AgentType;
import fr.gakkel.swarmsimulator.swarmserver.domain.CoverageMap;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCarrierSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DronePose;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropAndRecoveryPlan;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropPoint;
import fr.gakkel.swarmsimulator.swarmserver.domain.EndConditions;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.ForcedLoss;
import fr.gakkel.swarmsimulator.swarmserver.domain.ForcedLosses;
import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.Obstacle;
import fr.gakkel.swarmsimulator.swarmserver.domain.Predator;
import fr.gakkel.swarmsimulator.swarmserver.domain.ResourcesUsed;
import fr.gakkel.swarmsimulator.swarmserver.domain.Scenario;
import fr.gakkel.swarmsimulator.swarmserver.domain.SeabedCoverage;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationClock;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.DroneLost;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.DroneRespawned;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.EndReason;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.LossCause;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.RunEnded;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.TargetDetected;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent;
import fr.gakkel.swarmsimulator.swarmserver.domain.Target;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import fr.gakkel.swarmsimulator.swarmserver.domain.World;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.AntColonyBoidsSearchPattern;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.AntColonySearchPattern;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.BoidsSearchPattern;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.DroneIdentity;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.DroneKnowledge;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.DroneMessage;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.LawnmowerSearchPattern;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.OnboardSoftware;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.PerDroneRandom;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.PlannedAscent;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.SearchPattern;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.SensorMeasure;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.SpreadLawnmowerSearchPattern;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Random;
import java.util.UUID;
import java.util.function.Function;

/**
 * The simulation engine: {@link #step} moves the world forward by a given duration of
 * simulation time and returns what happened (the {@link SimulationEvent}s of the step). It has no
 * thread, no timer, no log and no gRPC, so it can run live (driven by {@link SimulationLoop} at
 * 30 Hz) or as fast as the computer allows, without display. The demo side effects (predator,
 * respawn) come only from {@link DemoOptions}.
 *
 * <p>Only one thread runs a simulation: it calls {@link #step} and reads {@link #isOver},
 * {@link #runEnd} and {@link #lostDroneIds}. Other threads only read the {@link World} and the
 * {@link SimulationClock}, which are made for it (ADR-0008).
 */
public final class Simulation {

    static final double RESPAWN_DELAY_SECONDS = 5.0;
    private static final double RESPAWN_MIN_DISTANCE_M = 30.0;
    private static final double INITIAL_SPEED_XY = 2.0;
    private static final double INITIAL_SPEED_Z = 1.0;
    // Steps of 1/30 s never add up to a round number of seconds as doubles, and the error grows
    // with each step. Without this margin, the run would end one step after its limit time.
    // Relative to the limit: 1e-9 covers millions of steps (each sum loses at most half a unit
    // of the last digit, about 1e-16 of the value).
    private static final double LIMIT_TIME_RELATIVE_TOLERANCE = 1e-9;

    // Distinct salts so the random streams derived from the one master seed don't share state.
    private static final long RESPAWN_SEED_SALT = 0x9E3779B97F4A7C15L;
    private static final long SEARCH_PATTERN_SEED_SALT = 0xC2B2AE3D27D4EB4FL;
    private static final long LOSS_RISK_SEED_SALT = 0x165667B19E3779F9L;
    private static final long DETECTION_SEED_SALT = 0x27D4EB2F165667C5L;
    private static final long MARK_HEADING_SEED_SALT = 0x85EBCA77C2B2AE63L;

    /** A drone eaten by the demo predator, waiting to come back into the search area. */
    private record PendingRespawn(Agent agent, double dueAtSeconds) {}

    private final World world;
    private final OnboardSoftware onboardSoftware;
    private final Random respawnRandom;
    private final LossRiskLevel lossRisk;
    private final Function<UUID, Random> lossRandom;
    private final SimulatedSensors simulatedSensors;
    private final boolean respawnEatenDrones;
    private final EndConditions endConditions;
    private final DroneOperations operations;
    /** The seabed covered by a mission run, or empty for the live demo, which never ends. */
    private final Optional<SeabedCoverage> coverage;
    /** The swarm behaviour of a mission run (#195), or empty for the live demo. */
    private final Optional<SwarmBehaviourRecorder> swarmRecorder;
    private final SimulationClock clock = new SimulationClock();
    private final List<PendingRespawn> pendingRespawns = new ArrayList<>();
    private final List<UUID> lostDroneIds = new ArrayList<>();
    // The forced losses still to come, by time (#234). Set once, before the first step.
    private final List<ForcedLoss> pendingForcedLosses = new ArrayList<>();
    private RunEnded runEnd;
    private Optional<ThresholdReached> thresholdReached = Optional.empty();
    private OptionalDouble estimatedMissionEnd = OptionalDouble.empty();
    private Optional<ResourcesUsed> resourcesUsed = Optional.empty();

    /**
     * A live demo simulation without loss risk: it never ends, and the drones eaten by a predator
     * placed in {@code world} come back. {@code searchPattern} says where each drone wants to go;
     * the simulation then applies the same physics to every pattern: the cruise speed of each
     * drone (from its specification), obstacles and walls. {@code respawnRandom} places the
     * drones that come back after the demo predator ate them.
     */
    public Simulation(World world, SearchPattern searchPattern, Random respawnRandom) {
        this(world, searchPattern, respawnRandom, LossRiskLevel.NONE, new PerDroneRandom(0L)::of,
                true, EndConditions.never());
    }

    /**
     * A simulation where each drone may be lost while it dives, at the rate of {@code lossRisk}.
     * {@code lossRandom} gives the generator of each drone, by its id, that draws when it is lost.
     * {@code respawnEatenDrones} brings the drones eaten by the demo predator back (live demo
     * only), and {@code endConditions} says when the run stops. The detection draws come from a
     * fixed seed: use {@link #create} for a run
     * whose every draw comes from the seed of its scenario.
     */
    public Simulation(World world, SearchPattern searchPattern, Random respawnRandom,
                      LossRiskLevel lossRisk, Function<UUID, Random> lossRandom,
                      boolean respawnEatenDrones, EndConditions endConditions) {
        this(world, searchPattern, respawnRandom, lossRisk, lossRandom,
                new PerDroneRandom(DETECTION_SEED_SALT)::of, respawnEatenDrones, endConditions,
                new FreeFlightOperations(), EvaluationPlan.DEFAULT_SAFE_DISTANCE_METERS);
    }

    /**
     * The same, with {@code detectionRandom} giving the generator of each drone, by its id, that
     * draws whether its sensor detects the wreck when it
     * has a chance below 1 (#179), {@code operations} saying how the drones enter, move and
     * leave the water, and {@code safeDistanceMeters} under which two drones are a
     * near-collision (#195).
     */
    Simulation(World world, SearchPattern searchPattern, Random respawnRandom,
               LossRiskLevel lossRisk, Function<UUID, Random> lossRandom,
               Function<UUID, Random> detectionRandom, boolean respawnEatenDrones,
               EndConditions endConditions, DroneOperations operations, double safeDistanceMeters) {
        this.operations = Objects.requireNonNull(operations, "operations");
        this.world = Objects.requireNonNull(world, "world");
        this.onboardSoftware = new OnboardSoftware(searchPattern, new PlannedAscent());
        this.respawnRandom = Objects.requireNonNull(respawnRandom, "respawnRandom");
        this.lossRisk = Objects.requireNonNull(lossRisk, "lossRisk");
        this.lossRandom = Objects.requireNonNull(lossRandom, "lossRandom");
        this.simulatedSensors = new SimulatedSensors(detectionRandom);
        this.respawnEatenDrones = respawnEatenDrones;
        this.endConditions = Objects.requireNonNull(endConditions, "endConditions");
        this.coverage = endConditions instanceof EndConditions.MissionEnd
                ? Optional.of(new SeabedCoverage(world.searchArea(), world.height()))
                : Optional.empty();
        this.swarmRecorder = endConditions instanceof EndConditions.MissionEnd
                ? Optional.of(new SwarmBehaviourRecorder(safeDistanceMeters))
                : Optional.empty();
    }

    /**
     * Builds a world and its simulation from a fleet configuration and a scenario. Everything
     * random in the run comes from the seed of the scenario: drone ids and start positions,
     * respawn places, the random part of the search pattern and the lost drones. The generators
     * belong to this simulation only: never share them with another simulation or thread.
     *
     * <p>A scoring simulation passes {@link DemoOptions#none()} and
     * {@link EndConditions#missionEnd}; the
     * live demo passes its demo options and {@link EndConditions#never()}.
     *
     * <p>With a drone carrier in the fleet (a scoring, ADR-0014), every drone starts on board:
     * the drone carrier launches them at the drop point of the mission, they dive, search, come
     * back up and are recovered ({@link CarrierOperations}). Without one, every drone starts in
     * the water at a random place and flies freely ({@link FreeFlightOperations}), as in the live
     * demo.
     *
     * @param mission  the search area, the flat seabed and the loss risk; with a drone carrier,
     *                 also the drop point and the limit time
     * @param scenario the wreck, placed at time 0 (or no wreck), and the master seed
     * @throws IllegalArgumentException if the wreck is outside the search area, if a mission
     *                                  run (end conditions {@code missionEnd}) has demo options
     *                                  or other coverage goals than the mission,
     *                                  or if a fleet with a drone carrier lacks a mission run,
     *                                  a drop point or a limit time, or does not fit in it
     */
    public static Simulation create(FleetConfiguration fleet, Mission mission, Scenario scenario,
                                    EndConditions endConditions, DemoOptions demo) {
        return create(fleet, mission, scenario, endConditions, demo,
                EvaluationPlan.DEFAULT_SAFE_DISTANCE_METERS);
    }

    /**
     * The same, with the safe distance of the evaluation plan: two drones closer than it are a
     * near-collision in the swarm behaviour of the run (#195).
     */
    public static Simulation create(FleetConfiguration fleet, Mission mission, Scenario scenario,
                                    EndConditions endConditions, DemoOptions demo,
                                    double safeDistanceMeters) {
        return create(fleet, mission, scenario, endConditions, demo, safeDistanceMeters,
                ForcedLosses.none());
    }

    /**
     * The same, where the fleet also loses drones on purpose, to measure its resilience (#234).
     * These losses draw nothing from the random streams of the run: with no forced loss, the run
     * is exactly the scoring run of the same scenario.
     */
    public static Simulation create(FleetConfiguration fleet, Mission mission, Scenario scenario,
                                    EndConditions endConditions, DemoOptions demo,
                                    double safeDistanceMeters, ForcedLosses forcedLosses) {
        Objects.requireNonNull(forcedLosses, "forcedLosses");
        if (!forcedLosses.losses().isEmpty()
                && !(endConditions instanceof EndConditions.MissionEnd)) {
            throw new IllegalArgumentException("only a mission run can lose drones on purpose");
        }
        if (endConditions instanceof EndConditions.MissionEnd && !demo.equals(DemoOptions.none())) {
            throw new IllegalArgumentException(
                    "a mission run has no demo option (predator, respawn), got " + demo);
        }
        if (endConditions instanceof EndConditions.MissionEnd missionEnd
                && !missionEnd.coverageGoals().equals(mission.coverageGoals())) {
            throw new IllegalArgumentException("the coverage goals of the run are "
                    + missionEnd.coverageGoals() + ", but the mission has "
                    + mission.coverageGoals());
        }
        long masterSeed = scenario.seed();
        World world;
        DroneOperations operations;
        if (fleet.droneCarrier().isPresent()) {
            world = new World(mission.searchArea(), mission.seabedDepthMeters());
            operations = carrierOperations(fleet, mission, endConditions,
                    new Random(masterSeed));
        } else {
            world = WorldFactory.createWorld(fleet.droneGroups(), mission.searchArea(),
                    mission.seabedDepthMeters(), demo, new Random(masterSeed));
            operations = new FreeFlightOperations();
        }
        LossRiskLevel lossRisk = mission.lossRisk();
        PerDroneRandom searchPatternRandom =
                new PerDroneRandom(masterSeed ^ SEARCH_PATTERN_SEED_SALT);
        // A factory: the configuration only names the pattern and its settings, and each run
        // gets a new pattern object with its own memory and random generator.
        SearchPattern searchPattern = switch (fleet.searchPattern()) {
            case SearchPatternSettings.Boids boids ->
                    new BoidsSearchPattern(boids.config(), searchPatternRandom);
            case SearchPatternSettings.Lawnmower lawnmower ->
                    new LawnmowerSearchPattern(lawnmower.lineSpacing(),
                            lawnmower.lineDirection());
            case SearchPatternSettings.SpreadLawnmower spread ->
                    new SpreadLawnmowerSearchPattern(spread.lineSpacing(),
                            spread.silenceBeforeForgetting(), spread.lineDirection());
            case SearchPatternSettings.AntColony antColony ->
                    new AntColonySearchPattern(antColony.cellMeters(), antColony.seenBand(),
                            antColony.minimumLegMeters(), antColony.markHalfLife(),
                            searchPatternRandom);
            // Two generators: the heading draws never change the wander of Boids, so with a
            // mark weight of 0 the drones fly exactly like Boids alone.
            case SearchPatternSettings.AntColonyBoids antColonyBoids ->
                    new AntColonyBoidsSearchPattern(antColonyBoids.boids(),
                            antColonyBoids.markWeight(), antColonyBoids.cellMeters(),
                            antColonyBoids.seenBand(), antColonyBoids.minimumLegMeters(),
                            antColonyBoids.markHalfLife(),
                            searchPatternRandom,
                            new PerDroneRandom(masterSeed ^ MARK_HEADING_SEED_SALT));
        };
        Simulation simulation = new Simulation(world, searchPattern,
                new Random(masterSeed ^ RESPAWN_SEED_SALT), lossRisk,
                new PerDroneRandom(masterSeed ^ LOSS_RISK_SEED_SALT)::of,
                new PerDroneRandom(masterSeed ^ DETECTION_SEED_SALT)::of, demo.respawnEatenDrones(),
                endConditions, operations, safeDistanceMeters);
        forcedLosses.losses().stream()
                .sorted(Comparator.comparingDouble(ForcedLoss::atSeconds))
                .forEach(simulation.pendingForcedLosses::add);
        // No random draw here: the same seed gives the same swarm with or without a wreck.
        scenario.wreckPosition().ifPresent(wreckPosition -> {
            if (!world.isInBounds(wreckPosition)) {
                throw new IllegalArgumentException(
                        "wreck " + wreckPosition + " is outside the search area");
            }
            world.setTarget(new Target(wreckPosition, simulation.clock()));
        });
        return simulation;
    }

    // The drones wait on board, in the order of the fleet; the plan says when each one is
    // launched and when it must be back at the surface.
    private static CarrierOperations carrierOperations(FleetConfiguration fleet, Mission mission,
                                                       EndConditions endConditions,
                                                       Random droneRandom) {
        if (!(endConditions instanceof EndConditions.MissionEnd missionEnd)) {
            throw new IllegalArgumentException(
                    "a fleet with a drone carrier needs a mission run that ends");
        }
        DropPoint dropPoint = mission.dropPoint().orElseThrow(() -> new IllegalArgumentException(
                "a fleet with a drone carrier needs a mission with a drop point"));
        // The plan fits every recovery in the limit time of the mission: the run must stop then.
        double missionLimitTimeSeconds = mission.limitTime().orElseThrow(() ->
                new IllegalArgumentException(
                        "a fleet with a drone carrier needs a mission with a limit time"))
                .toMillis() / 1000.0;
        if (Math.abs(missionEnd.limitTimeSeconds() - missionLimitTimeSeconds)
                > missionLimitTimeSeconds * LIMIT_TIME_RELATIVE_TOLERANCE) {
            throw new IllegalArgumentException("the run ends at " + missionEnd.limitTimeSeconds()
                    + " s, but the limit time of the mission is " + missionLimitTimeSeconds + " s");
        }
        DroneCarrierSpecification carrier = fleet.droneCarrier().orElseThrow();
        List<WorldFactory.OnBoardDrone> onBoard =
                WorldFactory.createDronesOnBoard(fleet.droneGroups(), dropPoint, droneRandom);
        DropAndRecoveryPlan plan = DropAndRecoveryPlan.of(onBoard.stream()
                .map(drone -> drone.agent().specification()).toList(), carrier, mission);
        plan.whyNotPossible().ifPresent(reason -> {
            throw new IllegalArgumentException(
                    "the drone carrier cannot run this fleet: " + reason);
        });
        return new CarrierOperations(plan, onBoard, dropPoint, carrier.recoveryStations());
    }

    public World world() {
        return world;
    }

    public SimulationClock clock() {
        return clock;
    }

    /**
     * The drones lost for good, in the order they were lost: to the loss risk, or to the demo
     * predator when respawn is off. They never come back.
     */
    public List<UUID> lostDroneIds() {
        return List.copyOf(lostDroneIds);
    }

    /**
     * Runs the simulation to its end, as fast as possible, with steps of {@code stepSeconds}, and
     * returns what happened. Only for a run that ends (a mission run): the live demo never ends.
     *
     * @throws IllegalStateException if the run never ends or has already ended
     */
    public SimulationResult runToEnd(double stepSeconds) {
        if (endConditions instanceof EndConditions.Never) {
            throw new IllegalStateException("this simulation never ends: it cannot run to its end");
        }
        if (isOver()) {
            throw new IllegalStateException("the run ended at " + runEnd.atSeconds() + " s");
        }
        List<SimulationEvent> events = new ArrayList<>();
        while (!isOver()) {
            events.addAll(step(stepSeconds));
        }
        return new SimulationResult(runEnd, events, world.target() != null,
                coveragePercent().orElseThrow(), thresholdReached, estimatedMissionEnd,
                resourcesUsed, swarmBehaviour(),
                coverage.map(covered -> covered.map(CoverageMap.BLOCKS_PER_SIDE,
                        CoverageMap.BLOCKS_PER_SIDE)));
    }

    /** True once the run has ended: no more step is allowed. */
    public boolean isOver() {
        return runEnd != null;
    }

    /** How and when the run ended, or empty while it goes on. */
    public Optional<RunEnded> runEnd() {
        return Optional.ofNullable(runEnd);
    }

    /**
     * When the mission ends, once the run is over: the drones in the water come back up and the
     * drone carrier recovers every drone at the surface (ADR-0014). Empty while the run goes on,
     * and for a run without drone carrier.
     */
    public OptionalDouble estimatedMissionEndSeconds() {
        return estimatedMissionEnd;
    }

    /**
     * The share of the search area covered so far, from 0 to 100 (#133), or empty for the live
     * demo, which does not compute it.
     */
    public OptionalDouble coveragePercent() {
        return coverage.isPresent()
                ? OptionalDouble.of(coverage.get().percent())
                : OptionalDouble.empty();
    }

    /**
     * When the coverage reached the threshold of the mission, within its limit time (#217), or
     * empty if it has not. The run goes on after it.
     */
    public Optional<ThresholdReached> thresholdReached() {
        return thresholdReached;
    }

    /**
     * How the swarm behaved so far (#195), or empty for the live demo, which does not compute it.
     */
    public Optional<SwarmBehaviour> swarmBehaviour() {
        // Both are present in a mission run, both empty in the live demo.
        return swarmRecorder.map(recorder ->
                recorder.behaviour(coverage.orElseThrow().overlapPercent()));
    }

    /**
     * Moves the world forward by {@code stepSeconds} of simulation time and returns what happened,
     * in order. The order inside a step: the drones that must come back up start their ascent,
     * drones move, the clock advances, drones reach the surface or are launched, some drones may
     * be lost (loss risk, then the forced losses of a resilience run), the demo predator hunts,
     * the seabed seen by the sensors is added to the coverage, the swarm behaviour is sampled,
     * the target is checked, the drones whose respawn delay is over come back, then the end
     * conditions are checked.
     *
     * @throws IllegalStateException if the run is already over
     */
    public List<SimulationEvent> step(double stepSeconds) {
        // Checked first so a bad step changes nothing in the world.
        if (!(stepSeconds > 0)) {
            throw new IllegalArgumentException("step must be positive, got " + stepSeconds);
        }
        if (isOver()) {
            throw new IllegalStateException("the run ended at " + runEnd.atSeconds() + " s");
        }
        List<SimulationEvent> events = new ArrayList<>();
        operations.beforeMove(world, onboardSoftware, clock.elapsedSeconds(), stepSeconds, events);
        Target target = world.target();
        Map<UUID, Vector3D> positionsBeforeMove = positionsIfNeeded(target);
        operations.move(world, onboardSoftware, clock.elapsedSeconds(), stepSeconds);
        clock.advance(stepSeconds);
        operations.afterMove(world, clock.elapsedSeconds(), events);
        loseDronesAtRisk(stepSeconds, events);
        loseForcedDrones(events);
        huntWithPredator(stepSeconds, events);
        // Only the drones still in the world, and whose sensor works: a drone lost in this step,
        // or still diving, cannot report the target.
        List<Agent> searchingDrones =
                world.agents().stream().filter(operations::canDetect).toList();
        coverage.ifPresent(covered -> sweepSeabed(covered, searchingDrones, positionsBeforeMove));
        swarmRecorder.ifPresent(recorder -> recorder.observe(clock.elapsedSeconds(),
                detectionDrones(searchingDrones)));
        checkTargetDetection(target, searchingDrones, positionsBeforeMove, events);
        respawnDronesWhoseDelayIsOver(events);
        checkEndConditions(events);
        return List.copyOf(events);
    }

    /**
     * The wish of {@code onboardSoftware} for each of {@code drones}, in the same order, before
     * any of them moves. A wish that is not a finite vector is refused: NaN would pass the speed
     * limit and reach the display. The drones first hear what the others tell, at
     * {@code nowSeconds} on their clocks.
     */
    static List<Vector3D> checkedSteers(OnboardSoftware onboardSoftware, List<Agent> drones,
                                        World world,
                                        Function<Agent, DroneIdentity> identities,
                                        double nowSeconds) {
        List<DroneMessage> messagesSent = new ArrayList<>();
        for (Agent drone : drones) {
            onboardSoftware.messageOf(identities.apply(drone)).ifPresent(messagesSent::add);
        }
        List<DroneKnowledge> knowledge =
                PerfectKnowledge.ofEach(drones, world, identities, nowSeconds, messagesSent);
        List<Vector3D> steers = new ArrayList<>(drones.size());
        for (int index = 0; index < drones.size(); index++) {
            Vector3D steer = onboardSoftware.steer(knowledge.get(index));
            if (!isFinite(steer)) {
                throw new IllegalStateException("search pattern gave the force " + steer
                        + " to drone " + drones.get(index).id());
            }
            steers.add(steer);
        }
        return steers;
    }

    // One draw per drone, from its own generator: a drone already lost does not change when the
    // others are lost (#223). With no risk there is no draw at all: the run is the same
    // as before #130.
    private void loseDronesAtRisk(double stepSeconds, List<SimulationEvent> events) {
        if (lossRisk == LossRiskLevel.NONE) {
            return;
        }
        double lossProbability = lossRisk.lossProbabilityDuring(stepSeconds);
        for (Agent agent : List.copyOf(world.agents())) {
            if (lossRandom.apply(agent.id()).nextDouble() < lossProbability) {
                world.removeAgent(agent);
                operations.droneLost(agent, clock.elapsedSeconds());
                lostDroneIds.add(agent.id());
                events.add(new DroneLost(agent.id(), LossCause.LOSS_RISK, clock.elapsedSeconds()));
            }
        }
    }

    // A loss whose time has come takes one of the drones that search, picked by its draw in the
    // sorted order of the world: a drone still diving or already coming back up costs no search.
    // With none searching, it waits until the end of its window, then it is given up: the run
    // counts fewer forced losses than asked. A window shorter than a step still gets its try.
    private void loseForcedDrones(List<SimulationEvent> events) {
        double nowSeconds = clock.elapsedSeconds();
        Iterator<ForcedLoss> pending = pendingForcedLosses.iterator();
        while (pending.hasNext()) {
            ForcedLoss loss = pending.next();
            if (loss.atSeconds() > nowSeconds) {
                return;
            }
            List<Agent> searching = world.agents().stream()
                    .filter(operations::canDetect)
                    .toList();
            if (!searching.isEmpty()) {
                Agent agent = searching.get((int) (loss.droneDraw() * searching.size()));
                world.removeAgent(agent);
                operations.droneLost(agent, nowSeconds);
                lostDroneIds.add(agent.id());
                events.add(new DroneLost(agent.id(), LossCause.FORCED, nowSeconds));
                pending.remove();
            } else if (nowSeconds > loss.latestSeconds()) {
                pending.remove();
            }
        }
    }

    private void huntWithPredator(double stepSeconds, List<SimulationEvent> events) {
        Predator predator = world.predator();
        if (predator == null) return;
        predator.update(world, stepSeconds);
        Agent eaten = predator.tryEat(world);
        if (eaten == null) return;
        events.add(new DroneLost(eaten.id(), LossCause.DEMO_PREDATOR, clock.elapsedSeconds()));
        if (respawnEatenDrones) {
            double dueAtSeconds = clock.elapsedSeconds() + RESPAWN_DELAY_SECONDS;
            pendingRespawns.add(new PendingRespawn(eaten, dueAtSeconds));
        } else {
            lostDroneIds.add(eaten.id());
        }
    }

    // Where each drone is before it moves: the side-scan beam needs both ends of the step.
    // Nothing to keep in a live demo with no wreck left to find, as in the golden master run.
    private Map<UUID, Vector3D> positionsIfNeeded(Target target) {
        boolean stillToFind = target != null && !target.isFound();
        if (!stillToFind && coverage.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Vector3D> positions = new HashMap<>();
        for (Agent agent : world.agents()) {
            positions.put(agent.id(), agent.position());
        }
        return positions;
    }

    // The swarm of the step Detect: the detection drones, not the specialised ones (#195).
    private static List<Agent> detectionDrones(List<Agent> searchingDrones) {
        return searchingDrones.stream()
                .filter(agent -> agent.type() == AgentType.EXPLORER)
                .toList();
    }

    private void sweepSeabed(SeabedCoverage covered, List<Agent> searchingDrones,
                             Map<UUID, Vector3D> positionsBeforeMove) {
        covered.startStep(clock.elapsedSeconds());
        for (Agent agent : searchingDrones) {
            Vector3D startPosition = positionsBeforeMove.getOrDefault(agent.id(), agent.position());
            covered.sweep(agent.id(), agent.specification().searchSensor(), startPosition,
                    new DronePose(agent.position(), operations.headingOf(agent)));
        }
    }

    // The sensors measure, and each drone says if its measure is a contact (#216). Every echo
    // comes from the wreck for now, so the first contact is the detection, and the next drones
    // are not asked. The drones come in the sorted order of the world (ADR-0010). A drone that
    // entered the world in this step has no start position: its beam has not moved yet.
    private void checkTargetDetection(Target target, List<Agent> agents,
                                      Map<UUID, Vector3D> positionsBeforeMove,
                                      List<SimulationEvent> events) {
        if (target == null || target.isFound()) return;
        simulatedSensors.startStep(target, agents);
        for (Agent agent : agents) {
            Vector3D startPosition = positionsBeforeMove.getOrDefault(agent.id(), agent.position());
            DronePose end = new DronePose(agent.position(), operations.headingOf(agent));
            SensorMeasure measure = simulatedSensors.measure(agent, startPosition, end);
            if (onboardSoftware.reportsContact(measure)) {
                target.markFound(agent.id().toString());
                events.add(new TargetDetected(agent.id(), clock.elapsedSeconds()));
                return;
            }
        }
    }

    // Drones come back in the order they were eaten, so the random draws keep the same order.
    private void respawnDronesWhoseDelayIsOver(List<SimulationEvent> events) {
        Iterator<PendingRespawn> iterator = pendingRespawns.iterator();
        while (iterator.hasNext()) {
            PendingRespawn pending = iterator.next();
            if (clock.elapsedSeconds() < pending.dueAtSeconds()) continue;
            iterator.remove();
            respawn(pending.agent());
            events.add(new DroneRespawned(pending.agent().id(), clock.elapsedSeconds()));
        }
    }

    private void checkEndConditions(List<SimulationEvent> events) {
        Optional<EndReason> reason = switch (endConditions) {
            case EndConditions.Never never -> Optional.empty();
            case EndConditions.MissionEnd missionEnd -> missionEndReason(missionEnd, events);
        };
        reason.ifPresent(endReason -> {
            runEnd = new RunEnded(endReason, clock.elapsedSeconds());
            estimatedMissionEnd = operations.estimatedMissionEnd(world, clock.elapsedSeconds());
            resourcesUsed = operations.resourcesUsed(clock.elapsedSeconds());
            events.add(runEnd);
        });
    }

    // A wreck found within the limit time wins over the other reasons of the same step: the
    // mission succeeded. Then comes the stop coverage. What happens in a step that goes past
    // the limit time does not count, neither a wreck seen nor a coverage reached: the engine
    // cannot tell when, inside the step, it happened. A threshold reached earlier still counts.
    private Optional<EndReason> missionEndReason(EndConditions.MissionEnd missionEnd,
                                                 List<SimulationEvent> events) {
        double limitTimeSeconds = missionEnd.limitTimeSeconds();
        double toleranceSeconds = limitTimeSeconds * LIMIT_TIME_RELATIVE_TOLERANCE;
        double elapsedSeconds = clock.elapsedSeconds();
        boolean targetDetected = events.stream()
                .anyMatch(event -> event instanceof TargetDetected);
        boolean withinLimitTime = elapsedSeconds <= limitTimeSeconds + toleranceSeconds;
        if (withinLimitTime) {
            noteThresholdReached(missionEnd.coverageGoals().thresholdPercent());
        }
        if (targetDetected && withinLimitTime) {
            return Optional.of(EndReason.TARGET_DETECTED);
        }
        boolean stopCoverageReached = coverage.isPresent()
                && coverage.get().hasReached(missionEnd.coverageGoals().stopPercent());
        if (stopCoverageReached && withinLimitTime) {
            return Optional.of(EndReason.STOP_COVERAGE_REACHED);
        }
        if (elapsedSeconds >= limitTimeSeconds - toleranceSeconds) {
            return Optional.of(EndReason.LIMIT_TIME_REACHED);
        }
        if (pendingRespawns.isEmpty()) {
            return operations.endWhenNoDroneSearches(world);
        }
        return Optional.empty();
    }

    private void noteThresholdReached(double thresholdPercent) {
        if (thresholdReached.isEmpty() && coverage.isPresent()
                && coverage.get().hasReached(thresholdPercent)) {
            double nowSeconds = clock.elapsedSeconds();
            thresholdReached = Optional.of(new ThresholdReached(nowSeconds,
                    operations.estimatedMissionEnd(world, nowSeconds)));
        }
    }

    private void respawn(Agent agent) {
        Vector3D position = findRespawnPosition(world.predator());
        Vector3D velocity = new Vector3D(
                respawnRandom.nextDouble(-INITIAL_SPEED_XY, INITIAL_SPEED_XY),
                respawnRandom.nextDouble(-INITIAL_SPEED_XY, INITIAL_SPEED_XY),
                respawnRandom.nextDouble(-INITIAL_SPEED_Z, INITIAL_SPEED_Z));
        agent.update(position, velocity);
        world.addAgent(agent);
    }

    private Vector3D findRespawnPosition(Predator predator) {
        for (int attempt = 0; attempt < 20; attempt++) {
            Vector3D position = new Vector3D(
                    respawnRandom.nextDouble(0, world.width()),
                    respawnRandom.nextDouble(-world.height(), 0),
                    respawnRandom.nextDouble(0, world.depth()));
            if (predator == null || position.distanceTo(predator.position()) >= RESPAWN_MIN_DISTANCE_M) {
                return position;
            }
        }
        return new Vector3D(world.width() / 2, -world.height() / 2, world.depth() / 2);
    }

    private static boolean isFinite(Vector3D vector) {
        return vector != null && Double.isFinite(vector.x()) && Double.isFinite(vector.y())
                && Double.isFinite(vector.z());
    }

    static Vector3D clampSpeed(Vector3D velocity, double maxSpeed) {
        double magnitude = velocity.magnitude();
        if (magnitude > maxSpeed) return velocity.scale(maxSpeed / magnitude);
        return velocity;
    }

    record ObstacleCollision(Vector3D position, Vector3D velocity) {}

    static ObstacleCollision resolveObstacleCollision(Vector3D position, Vector3D velocity, Obstacle obstacle) {
        double distance = position.distanceTo(obstacle.position());
        if (distance >= obstacle.radius()) return new ObstacleCollision(position, velocity);
        Vector3D outward = distance > 1e-10
                ? position.subtract(obstacle.position()).scale(1.0 / distance)
                : new Vector3D(0, 1, 0);
        Vector3D ejected = obstacle.position().add(outward.scale(obstacle.radius()));
        double radial = velocity.dot(outward);
        Vector3D corrected = radial < 0 ? velocity.subtract(outward.scale(radial)) : velocity;
        return new ObstacleCollision(ejected, corrected);
    }

    static Vector3D constrainVelocityToWalls(Vector3D position, Vector3D velocity, World world) {
        double vx = velocity.x();
        double vy = velocity.y();
        double vz = velocity.z();
        if (position.x() < 0               && vx < 0) vx = 0;
        if (position.x() > world.width()   && vx > 0) vx = 0;
        if (position.y() < -world.height() && vy < 0) vy = 0;
        if (position.y() > 0               && vy > 0) vy = 0;
        if (position.z() < 0               && vz < 0) vz = 0;
        if (position.z() > world.depth()   && vz > 0) vz = 0;
        if (vx == velocity.x() && vy == velocity.y() && vz == velocity.z()) return velocity;
        return new Vector3D(vx, vy, vz);
    }
}
