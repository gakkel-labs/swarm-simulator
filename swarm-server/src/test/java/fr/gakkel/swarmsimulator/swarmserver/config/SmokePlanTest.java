package fr.gakkel.swarmsimulator.swarmserver.config;

import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.PlanFleets;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.RatedFleet;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.ScenarioSet;
import fr.gakkel.swarmsimulator.swarmserver.scoring.FleetOptimizer;
import fr.gakkel.swarmsimulator.swarmserver.scoring.OptimizerResult;
import fr.gakkel.swarmsimulator.swarmserver.scoring.ParallelScoring;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The smoke plan of the repository (#249): every search pattern once, on a small mission, with 5
 * simulations each. It checks that nothing is broken, in seconds. It does not rate a fleet: 5
 * simulations are too few, and the numbers move with every change of the engine, so no fixed
 * value is checked here.
 */
class SmokePlanTest {

    private static final Map<String, String> SMOKE_FILES = Map.of(
            "SWARM_MISSION_FILE", "../examples/smoke-mission.json",
            "SWARM_EVALUATION_PLAN_FILE", "../examples/smoke-plan.json");

    private static final int SEARCH_PATTERN_COUNT = 5;
    private static final int SIMULATIONS_PER_CONFIGURATION = 5;

    @Test
    void smokeFiles_areValidAndGiveOneConfigurationPerSearchPattern() {
        EvaluationSettings settings = EvaluationSettings.load(SMOKE_FILES, new Properties());

        EvaluationPlan plan = settings.plan();
        assertThat(plan.configurationCount()).isEqualTo(SEARCH_PATTERN_COUNT);
        assertThat(plan.simulationCount()).isEqualTo(SIMULATIONS_PER_CONFIGURATION);
    }

    @Test
    void smokePlan_runsEverySearchPatternToTheEnd() {
        EvaluationSettings settings = EvaluationSettings.load(SMOKE_FILES, new Properties());
        EvaluationPlan plan = settings.plan();
        ScenarioSet scenarios = ScenarioSet.draw(settings.mission(), plan.simulationCount(),
                plan.seed());

        OptimizerResult result = new FleetOptimizer(
                new ParallelScoring(ParallelScoring.defaultThreadCount()),
                plan.safeDistanceMeters()).optimize(
                new PlanFleets(plan, settings.catalog()), settings.mission(), scenarios,
                plan.successThresholdPercent());

        // 5 configurations x 5 simulations = 25 simulations, each one run to its end.
        assertThat(result.ratedFleets()).hasSize(SEARCH_PATTERN_COUNT);
        assertThat(result.ratedFleets()).allSatisfy(rated -> {
            assertThat(rated.score().scenarioCount()).isEqualTo(SIMULATIONS_PER_CONFIGURATION);
            assertThat(searchedSomething(rated)).as("coverage of %s", rated.fleet()).isTrue();
        });
    }

    /** The drones covered some of the seabed in the scenario with no wreck. */
    private static boolean searchedSomething(RatedFleet rated) {
        return rated.score().meanNoWreckCoveragePercent().orElse(0) > 0;
    }
}
