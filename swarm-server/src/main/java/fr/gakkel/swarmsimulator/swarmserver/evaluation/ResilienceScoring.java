package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.domain.EndConditions;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.ForcedLosses;
import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.Scenario;
import fr.gakkel.swarmsimulator.swarmserver.simulation.DemoOptions;
import fr.gakkel.swarmsimulator.swarmserver.simulation.Simulation;
import fr.gakkel.swarmsimulator.swarmserver.simulation.SimulationResult;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The resilience test of one fleet configuration (#234, ADR-0027). For each scenario of the
 * common set it runs the mission without loss, then once for each loss case the fleet can take,
 * with the losses placed in the mission time of the run without loss.
 *
 * <p>The loss risk of the mission is set to none: the random losses would mix with the forced
 * ones and hide their effect.
 */
public final class ResilienceScoring {

    private final FleetConfiguration fleet;
    private final Mission mission;
    private final ScenarioSet scenarioSet;
    private final List<LossCase> lossCases;
    private final double safeDistanceMeters;
    private final Scoring scoring;

    public ResilienceScoring(FleetConfiguration fleet, Mission mission, ScenarioSet scenarioSet,
                             List<LossCase> lossCases) {
        this(fleet, mission, scenarioSet, lossCases, EvaluationPlan.DEFAULT_SAFE_DISTANCE_METERS);
    }

    public ResilienceScoring(FleetConfiguration fleet, Mission mission, ScenarioSet scenarioSet,
                             List<LossCase> lossCases, double safeDistanceMeters) {
        this.fleet = Objects.requireNonNull(fleet, "fleet");
        this.mission = withoutLossRisk(Objects.requireNonNull(mission, "mission"));
        this.scenarioSet = Objects.requireNonNull(scenarioSet, "scenarioSet");
        this.lossCases = List.copyOf(Objects.requireNonNull(lossCases, "lossCases"));
        this.safeDistanceMeters = safeDistanceMeters;
        // The checks of a scoring (limit time, drop point, drone carrier, real drones) and its
        // run without loss.
        this.scoring = new Scoring(fleet, this.mission, scenarioSet, safeDistanceMeters);
    }

    private static Mission withoutLossRisk(Mission mission) {
        return new Mission(mission.searchArea(), mission.seabedDepthMeters(), LossRiskLevel.NONE,
                mission.dropPoint(), mission.limitTime(), mission.coverageGoals(),
                mission.noWreckSharePercent());
    }

    /** Why the fleet configuration cannot carry out the mission, or empty if it can. */
    public Optional<String> whyNotPossible() {
        return scoring.whyNotPossible();
    }

    /** How many scenarios the test runs, each one with several runs. */
    public int scenarioCount() {
        return scenarioSet.size();
    }

    /** How many runs each scenario needs: the run without loss and one for each case run. */
    public int runsPerScenario() {
        return 1 + (int) lossCases.stream()
                .filter(lossCase -> lossCase.fitsFleetOf(fleet.droneCount()))
                .count();
    }

    /** Runs the scenario of index {@code scenarioIndex} without loss, then with each case. */
    public ScenarioResilience simulate(int scenarioIndex) {
        SimulationResult withoutLoss = scoring.simulate(scenarioIndex);
        Map<LossCase, SimulationResult> withLosses = new LinkedHashMap<>();
        if (scoring.whyNotPossible().isPresent()) {
            return new ScenarioResilience(withoutLoss, withLosses);
        }
        Scenario scenario = scenarioSet.scenarios().get(scenarioIndex);
        double missionEndSeconds = withoutLoss.end().atSeconds();
        for (LossCase lossCase : lossCases) {
            if (lossCase.fitsFleetOf(fleet.droneCount())) {
                ForcedLosses forcedLosses = ForcedLosses.draw(lossCase.profile(),
                        lossCase.droneCount(), missionEndSeconds, scenario.seed());
                withLosses.put(lossCase, Simulation.create(fleet, mission, scenario,
                                EndConditions.missionEnd(scoring.limitTimeSeconds(),
                                        mission.coverageGoals()),
                                DemoOptions.none(), safeDistanceMeters, forcedLosses)
                        .runToEnd(Scoring.PROFILE.stepSeconds()));
            }
        }
        return new ScenarioResilience(withoutLoss, withLosses);
    }

    /** The report of the runs of every scenario. */
    public ResilienceReport report(List<ScenarioResilience> scenarios) {
        return ResilienceReport.of(lossCases, fleet.droneCount(), scoring.limitTimeSeconds(),
                scenarios);
    }
}
