package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.domain.DroneGroup;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropAndRecoveryPlan;
import fr.gakkel.swarmsimulator.swarmserver.domain.EndConditions;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.Scenario;
import fr.gakkel.swarmsimulator.swarmserver.simulation.DemoOptions;
import fr.gakkel.swarmsimulator.swarmserver.simulation.Simulation;
import fr.gakkel.swarmsimulator.swarmserver.simulation.SimulationProfile;
import fr.gakkel.swarmsimulator.swarmserver.simulation.SimulationResult;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The scoring of one fleet configuration on one mission: one simulation for each scenario of the
 * common set, all with the {@link SimulationProfile#SCORING} profile.
 *
 * <p>Simulation number {@code i} always runs scenario number {@code i}, so the same set gives the
 * same results, whatever the order or the threads they run on. This class has no thread: the
 * caller decides how many simulations run side by side.
 */
public final class Scoring {

    /** The profile of every simulation of a scoring: the same step for every configuration. */
    public static final SimulationProfile PROFILE = SimulationProfile.SCORING;

    private final FleetConfiguration fleet;
    private final Mission mission;
    private final ScenarioSet scenarioSet;
    private final DropAndRecoveryPlan plan;
    private final double safeDistanceMeters;

    /**
     * @param fleet       the fleet scored, with its drone carrier
     * @param mission     the mission, with its drop point and its limit time
     * @param scenarioSet the common scenarios of this mission: give the same set to every fleet
     *                    to compare
     * @throws IllegalArgumentException if the mission or the fleet lacks what a scoring needs
     *                                  (ADR-0014): a drop point, a limit time, a drone carrier
     */
    public Scoring(FleetConfiguration fleet, Mission mission, ScenarioSet scenarioSet) {
        this(fleet, mission, scenarioSet, EvaluationPlan.DEFAULT_SAFE_DISTANCE_METERS);
    }

    /**
     * The same, with the safe distance of the evaluation plan: two drones closer than it are a
     * near-collision (#195). It changes the swarm behaviour of the results, never the score.
     *
     * @throws IllegalArgumentException also if the safe distance is not a distance above 0
     */
    public Scoring(FleetConfiguration fleet, Mission mission, ScenarioSet scenarioSet,
                   double safeDistanceMeters) {
        EvaluationPlan.safeDistanceProblem(safeDistanceMeters).ifPresent(problem -> {
            throw new IllegalArgumentException("safe distance " + problem);
        });
        this.safeDistanceMeters = safeDistanceMeters;
        this.fleet = Objects.requireNonNull(fleet, "fleet");
        this.mission = Objects.requireNonNull(mission, "mission");
        this.scenarioSet = Objects.requireNonNull(scenarioSet, "scenarioSet");
        // Only the live demo goes without them; a score computed without them would mislead.
        if (mission.limitTime().isEmpty()) {
            throw new IllegalArgumentException("a scoring needs a mission with a limit time");
        }
        if (mission.dropPoint().isEmpty()) {
            throw new IllegalArgumentException("a scoring needs a mission with a drop point");
        }
        if (fleet.droneCarrier().isEmpty()) {
            throw new IllegalArgumentException("a scoring needs a fleet with a drone carrier");
        }
        // A score of a demo drone would say nothing about a real drone (#204). Checked here, so
        // no way of building a fleet (settings, optimizer, web) can skip it (#83).
        fleet.droneGroups().stream()
                .map(DroneGroup::specification)
                .filter(DroneSpecification::demoOnly)
                .findFirst()
                .ifPresent(demoDrone -> {
                    throw new IllegalArgumentException("drone model '" + demoDrone.model()
                            + "' is for the live demo only: a scoring needs real drone models");
                });
        // The plan only depends on the fleet and the mission: the same for every simulation.
        List<DroneSpecification> launchOrder = fleet.droneGroups().stream()
                .flatMap(group -> Collections.nCopies(group.count(), group.specification())
                        .stream())
                .toList();
        this.plan = DropAndRecoveryPlan.of(launchOrder, fleet.droneCarrier().orElseThrow(),
                mission);
    }

    /** The limit time of each simulation: the limit time of the mission (ADR-0014). */
    public double limitTimeSeconds() {
        return mission.limitTime().orElseThrow().toMillis() / 1000.0;
    }

    /**
     * Why the drone carrier cannot launch, let search and recover this fleet within the limit
     * time of the mission, or empty when it can (ADR-0014). Every simulation of a fleet that
     * does not fit ends at once, with {@code CONFIGURATION_NOT_POSSIBLE}.
     */
    public Optional<String> whyNotPossible() {
        return plan.whyNotPossible();
    }

    /** How many simulations this scoring runs: one for each scenario of the common set. */
    public int simulationCount() {
        return scenarioSet.size();
    }

    /**
     * Runs simulation number {@code simulationIndex} to its end and returns its result. Each call
     * builds its own simulation: calls can run on several threads at the same time. A fleet that
     * does not fit in the limit time gives a result that ends at once, with no simulation.
     */
    public SimulationResult simulate(int simulationIndex) {
        Scenario scenario = scenarioSet.scenarios().get(simulationIndex);
        if (!plan.isPossible()) {
            return SimulationResult.configurationNotPossible(scenario.wreckPosition().isPresent());
        }
        Simulation simulation = Simulation.create(fleet, mission, scenario,
                EndConditions.missionEnd(limitTimeSeconds(), mission.coverageGoals()),
                DemoOptions.none(), safeDistanceMeters);
        return simulation.runToEnd(PROFILE.stepSeconds());
    }
}
