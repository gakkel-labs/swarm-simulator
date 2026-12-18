package fr.gakkel.swarmsimulator.swarmserver.config;

import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan.CarrierFleets;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class EvaluationSettingsTest {

    /** The mission file of the repository (ADR-0022). */
    private static final String EXAMPLE_MISSION = "../examples/mission.json";

    /** The evaluation plan file of the repository (#239): two drone carriers, four versions. */
    private static final String EXAMPLE_PLAN = "../examples/evaluation-plan.json";

    /** A plan of one fleet configuration, as for a scoring. */
    private static final String ONE_CONFIGURATION = """
            { "droneCarriers": [
                { "model": "swarm-carrier", "fleets": [ { "side-scan-drone": 10 } ] } ],
              "searchPatterns": { "lawnmower": [ {} ] } }
            """;

    @TempDir
    Path folder;

    private static Map<String, String> bothFiles(String missionFile, String planFile) {
        Map<String, String> env = new HashMap<>();
        env.put("SWARM_MISSION_FILE", missionFile);
        env.put("SWARM_EVALUATION_PLAN_FILE", planFile);
        return env;
    }

    private Path file(String name, String json) throws IOException {
        return Files.writeString(folder.resolve(name), json);
    }

    /** The errors of a wrong input, one "field: problem" each. */
    private static List<String> errorsOf(Runnable loading) {
        Throwable thrown = catchThrowable(loading::run);
        assertThat(thrown).isInstanceOf(InvalidInputException.class);
        return ((InvalidInputException) thrown).errors().stream().map(InputError::toString)
                .toList();
    }

    @Nested
    class ForTheOptimizer {

        @Test
        void bothFiles_giveTheMissionThePlanAndTheCatalog() {
            EvaluationSettings settings = EvaluationSettings.load(
                    bothFiles(EXAMPLE_MISSION, EXAMPLE_PLAN), new Properties());

            assertThat(settings.mission().searchArea()).isEqualTo(new SearchArea(7000, 7000));
            assertThat(settings.plan().droneCarriers()).extracting(CarrierFleets::droneCarrierModel)
                    .containsExactly("swarm-carrier", "large-swarm-carrier");
            assertThat(settings.catalog().droneCarrierModels()).contains("large-swarm-carrier");
        }

        @Test
        void propertyFile_canGiveBothFiles() {
            Properties props = new Properties();
            props.setProperty("swarm.mission-file", EXAMPLE_MISSION);
            props.setProperty("swarm.evaluation-plan-file", EXAMPLE_PLAN);

            EvaluationSettings settings = EvaluationSettings.load(Map.of(), props);

            assertThat(settings.plan().configurationCount()).isPositive();
        }

        @Test
        void noFile_namesBothVariables() {
            assertThat(errorsOf(() -> EvaluationSettings.load(Map.of(), new Properties())))
                    .containsExactly(
                            "SWARM_MISSION_FILE / swarm.mission-file: is missing, expected the"
                                    + " path of the mission file, for example"
                                    + " examples/mission.json",
                            "SWARM_EVALUATION_PLAN_FILE / swarm.evaluation-plan-file: is"
                                    + " missing, expected the path of the evaluation plan file,"
                                    + " for example examples/evaluation-plan.json");
        }

        @Test
        void errorsOfBothFiles_areReportedTogether() throws IOException {
            Path mission = file("mission.json", "{ \"seabedDepthMeters\": -5 }");
            Path plan = file("plan.json", "{ \"droneCarriers\": [] }");

            Throwable thrown = catchThrowable(() -> EvaluationSettings.load(
                    bothFiles(mission.toString(), plan.toString()), new Properties()));

            assertThat(thrown).isInstanceOf(InvalidInputException.class)
                    .hasMessageContaining(mission.toString())
                    .hasMessageContaining(plan.toString());
            assertThat(((InvalidInputException) thrown).errors()).extracting(InputError::field)
                    .contains("seabedDepthMeters", "droneCarriers", "searchPatterns");
        }

        @Test
        void missingCatalog_isAWrongInput() {
            Map<String, String> env = bothFiles(EXAMPLE_MISSION, EXAMPLE_PLAN);
            env.put("SWARM_DRONE_CATALOG", "no-such-catalog.json");

            assertThat(errorsOf(() -> EvaluationSettings.load(env, new Properties())))
                    .singleElement().asString().startsWith("file: ");
        }
    }

    @Nested
    class ForTheScoring {

        @Test
        void scoringPlanOfTheRepository_isOneConfiguration() {
            EvaluationSettings settings = EvaluationSettings.loadOneConfiguration(
                    bothFiles(EXAMPLE_MISSION, "../examples/scoring-plan.json"), new Properties());

            assertThat(settings.plan().configurationCount()).isOne();
        }

        @Test
        void planOfOneConfiguration_isAccepted() throws IOException {
            Path plan = file("plan.json", ONE_CONFIGURATION);

            EvaluationSettings settings = EvaluationSettings.loadOneConfiguration(
                    bothFiles(EXAMPLE_MISSION, plan.toString()), new Properties());

            assertThat(settings.plan().configurationCount()).isOne();
        }

        @Test
        void planOfSeveralConfigurations_namesEachListToShorten() {
            assertThat(errorsOf(() -> EvaluationSettings.loadOneConfiguration(
                    bothFiles(EXAMPLE_MISSION, EXAMPLE_PLAN), new Properties())))
                    .containsExactly(
                            "droneCarriers: has 2 drone carriers: a scoring scores one fleet"
                                    + " configuration, use the optimizer to compare them",
                            "droneCarriers[0].fleets: has 2 fleets: a scoring scores one fleet"
                                    + " configuration, use the optimizer to compare them",
                            "droneCarriers[1].fleets: has 2 fleets: a scoring scores one fleet"
                                    + " configuration, use the optimizer to compare them",
                            "searchPatterns: has 4 versions: a scoring scores one fleet"
                                    + " configuration, use the optimizer to compare them");
        }
    }

    @Nested
    class OldKeys {

        // A key of the plan left in the environment must not be ignored without a word: the
        // operator would think the evaluation used it (ADR-0022).
        @ParameterizedTest
        @CsvSource({
            "SWARM_SCORING_DRONE_CARRIER, droneCarriers[].model",
            "SWARM_SCORING_FLEET, droneCarriers[].fleets",
            "SWARM_SCORING_SEARCH_PATTERN, searchPatterns",
            "SWARM_SCORING_LAWNMOWER_LINE_SPACING, searchPatterns.lawnmower[].lineSpacingMeters",
            "SWARM_SCORING_SIMULATION_COUNT, simulationCount",
            "SWARM_OPTIMIZER_DRONE_COUNTS, droneCarriers[].fleets",
            "SWARM_OPTIMIZER_SEARCH_PATTERNS, searchPatterns",
            "SWARM_OPTIMIZER_LINE_SPACINGS, searchPatterns.lawnmower[].lineSpacingMeters",
            "SWARM_OPTIMIZER_SUCCESS_THRESHOLD_PERCENT, successThresholdPercent",
            "SWARM_ANT_COLONY_MARK_HALF_LIFE_HOURS, searchPatterns.antColony[].markHalfLifeHours",
            "SWARM_ANT_COLONY_BOIDS_MARK_WEIGHT, searchPatterns.antColonyBoids[].markWeight"})
        void oldPlanVariable_namesTheFieldOfThePlanFile(String oldKey, String field) {
            Map<String, String> env = bothFiles(EXAMPLE_MISSION, EXAMPLE_PLAN);
            env.put(oldKey, "1");

            assertThat(errorsOf(() -> EvaluationSettings.load(env, new Properties())))
                    .singleElement().asString()
                    .startsWith(oldKey + " / swarm.")
                    .contains("was moved to the evaluation plan file (ADR-0022)")
                    .contains("'" + field + "'");
        }

        @Test
        void oldMissionAndPlanProperties_areAllReported() {
            Properties props = new Properties();
            props.setProperty("swarm.scoring.limit-time-hours", "8");
            props.setProperty("swarm.optimizer.drone-counts", "5,10");

            assertThat(errorsOf(() -> EvaluationSettings.load(
                    bothFiles(EXAMPLE_MISSION, EXAMPLE_PLAN), props)))
                    .containsExactly(
                            "SWARM_SCORING_LIMIT_TIME_HOURS / swarm.scoring.limit-time-hours: was"
                                    + " moved to the mission file (ADR-0022): remove it and set"
                                    + " the field 'limitTimeHours' of the file given with"
                                    + " SWARM_MISSION_FILE",
                            "SWARM_OPTIMIZER_DRONE_COUNTS / swarm.optimizer.drone-counts: was"
                                    + " moved to the evaluation plan file (ADR-0022): remove it"
                                    + " and set the field 'droneCarriers[].fleets' of the file"
                                    + " given with SWARM_EVALUATION_PLAN_FILE");
        }

        @Test
        void oldScoringCatalogKey_namesTheOneCatalogKey() {
            Map<String, String> env = bothFiles(EXAMPLE_MISSION, EXAMPLE_PLAN);
            env.put("SWARM_SCORING_DRONE_CATALOG", "other.json");

            assertThat(errorsOf(() -> EvaluationSettings.load(env, new Properties())))
                    .singleElement().asString().contains("SWARM_DRONE_CATALOG");
        }

        @Test
        void keysOfTheLiveDemo_giveAWarning() {
            Map<String, String> env = bothFiles(EXAMPLE_MISSION, EXAMPLE_PLAN);
            env.put("SWARM_SEED", "7");
            env.put("SWARM_BOIDS_COHESION_WEIGHT", "2");
            env.put("SWARM_LOSS_RISK_LEVEL", "high");

            assertThat(EvaluationSettings.liveDemoKeyWarnings(env, new Properties()))
                    .containsExactly(
                            "SWARM_SEED / swarm.seed is for the live demo only: the seed of an"
                                    + " evaluation is the field 'seed' of the evaluation plan"
                                    + " file",
                            "SWARM_BOIDS_COHESION_WEIGHT is for the live demo only: the Boids"
                                    + " weights of an evaluation are in the field"
                                    + " 'searchPatterns.boids' of the evaluation plan file",
                            "SWARM_LOSS_RISK_LEVEL / swarm.loss-risk.level is for the live demo"
                                    + " only: the loss risk of an evaluation is the field"
                                    + " 'lossRisk' of the mission file");
        }
    }
}
