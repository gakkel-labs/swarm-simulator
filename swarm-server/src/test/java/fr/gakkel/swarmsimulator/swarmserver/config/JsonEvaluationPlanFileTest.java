package fr.gakkel.swarmsimulator.swarmserver.config;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCatalog;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan.CarrierFleets;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan.PlannedFleet;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternVersion;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class JsonEvaluationPlanFileTest {

    /** The example of the repository, the one the README shows to the operator. */
    private static final Path EXAMPLE = Path.of("..", "examples", "evaluation-plan.json");

    private static final String CARRIERS = """
            "droneCarriers": [
              { "model": "swarm-carrier", "fleets": [ { "side-scan-drone": 10 } ] }
            ]""";

    private static final BoidsConfig DEFAULT_BOIDS = BoidsConfig.builder().build();

    /** The catalog of the server: two drone carriers, two drone models and the demo models. */
    private static final DroneCatalog CATALOG =
            JsonDroneCatalogRepository.fromLocation("classpath:drone-catalog.json").load();

    private static EvaluationPlan parse(String json) {
        return JsonEvaluationPlanFile.parse(json, "evaluation-plan.json", CATALOG);
    }

    /** A plan with the drone carriers above and these search patterns. */
    private static String withPatterns(String searchPatterns) {
        return "{ " + CARRIERS + ", \"searchPatterns\": " + searchPatterns + " }";
    }

    /** The errors of an invalid plan file, one "field: problem" each. */
    private static List<String> errorsOf(String json) {
        Throwable thrown = catchThrowable(() -> parse(json));
        assertThat(thrown).isInstanceOf(InvalidInputException.class);
        return ((InvalidInputException) thrown).errors().stream().map(InputError::toString)
                .toList();
    }

    private static List<SearchPatternVersion> versionsOf(String searchPatterns) {
        return parse(withPatterns(searchPatterns)).searchPatternVersions();
    }

    @Nested
    class ValidFile {

        @Test
        void exampleOfTheRepository_isAValidPlan() {
            EvaluationPlan plan = JsonEvaluationPlanFile.read(EXAMPLE, CATALOG);

            assertThat(plan.droneCarriers()).extracting(CarrierFleets::droneCarrierModel)
                    .containsExactly("swarm-carrier", "large-swarm-carrier");
            assertThat(plan.configurationCount()).isPositive();
        }

        @Test
        void requiredFieldsOnly_takeTheDefaultsForTheOthers() {
            EvaluationPlan plan = parse(withPatterns("{ \"boids\": [ {} ] }"));

            assertThat(plan).isEqualTo(new EvaluationPlan(
                    List.of(new CarrierFleets("swarm-carrier",
                            List.of(new PlannedFleet(Map.of("side-scan-drone", 10))))),
                    List.of(new SearchPatternVersion.Boids(Optional.empty(), DEFAULT_BOIDS)),
                    EvaluationPlan.DEFAULT_SIMULATION_COUNT, EvaluationPlan.DEFAULT_SEED,
                    EvaluationPlan.DEFAULT_SUCCESS_THRESHOLD_PERCENT));
        }

        @Test
        void scoringMethod_isTheOneOfTheFile() {
            EvaluationPlan plan = parse("{ " + CARRIERS + """
                    , "searchPatterns": { "boids": [ {} ] },
                      "simulationCount": 50, "seed": 7, "successThresholdPercent": 90 }
                    """);

            assertThat(plan.simulationCount()).isEqualTo(50);
            assertThat(plan.seed()).isEqualTo(7);
            assertThat(plan.successThresholdPercent()).isEqualTo(90);
        }

        @Test
        void eachCarrier_hasItsOwnFleets_mixedOnesInTheOrderWritten() {
            EvaluationPlan plan = parse("""
                    { "droneCarriers": [
                        { "model": "swarm-carrier", "fleets": [ { "side-scan-drone": 10 } ] },
                        { "model": "large-swarm-carrier",
                          "fleets": [ { "side-scan-drone": 28, "hovering-drone": 2 } ] } ],
                      "searchPatterns": { "boids": [ {} ] } }
                    """);

            Map<String, Integer> mixed = new LinkedHashMap<>();
            mixed.put("side-scan-drone", 28);
            mixed.put("hovering-drone", 2);
            assertThat(plan.droneCarriers()).containsExactly(
                    new CarrierFleets("swarm-carrier",
                            List.of(new PlannedFleet(Map.of("side-scan-drone", 10)))),
                    new CarrierFleets("large-swarm-carrier", List.of(new PlannedFleet(mixed))));
            assertThat(plan.droneCarriers().get(1).fleets().getFirst().dronesByModel().keySet())
                    .containsExactly("side-scan-drone", "hovering-drone");
        }

        @Test
        void boidsVersion_aMissingWeightKeepsItsDefault() {
            List<SearchPatternVersion> versions = versionsOf("""
                    { "boids": [ { "name": "spread-out", "separationWeight": 3.0,
                                   "cohesionWeight": 0.5, "perceptionRadiusMeters": 30 } ] }
                    """);

            assertThat(versions).containsExactly(new SearchPatternVersion.Boids(
                    Optional.of("spread-out"), BoidsConfig.builder().separationWeight(3.0)
                            .cohesionWeight(0.5).perceptionRadius(30).build()));
        }

        @Test
        void lawnmowerVersions_pairsRegularOrFittedToTheSonars() {
            List<SearchPatternVersion> versions = versionsOf("""
                    { "lawnmower": [ { "lineSpacingMeters": [35, 85] },
                                     { "lineSpacingMeters": [46] }, {} ],
                      "lawnmowerSpread": [ { "lineSpacingMeters": [35, 85] } ] }
                    """);

            assertThat(versions).containsExactly(
                    new SearchPatternVersion.Lawnmower(Optional.empty(),
                            Optional.of(new LineSpacing(35, 85))),
                    new SearchPatternVersion.Lawnmower(Optional.empty(),
                            Optional.of(LineSpacing.regular(46))),
                    new SearchPatternVersion.Lawnmower(Optional.empty(), Optional.empty()),
                    new SearchPatternVersion.SpreadLawnmower(Optional.empty(),
                            Optional.of(new LineSpacing(35, 85))));
        }

        @Test
        void antColonyVersions_marksThatFadeOrNot() {
            List<SearchPatternVersion> versions = versionsOf("""
                    { "antColony": [ {}, { "markHalfLifeHours": 6 } ],
                      "antColonyBoids": [ { "separationWeight": 1.0 },
                                          { "markWeight": 4, "markHalfLifeHours": 1.5 } ] }
                    """);

            assertThat(versions).containsExactly(
                    new SearchPatternVersion.AntColony(Optional.empty(), Optional.empty()),
                    new SearchPatternVersion.AntColony(Optional.empty(),
                            Optional.of(Duration.ofHours(6))),
                    new SearchPatternVersion.AntColonyBoids(Optional.empty(),
                            BoidsConfig.builder().separationWeight(1.0).build(),
                            SearchPatternSettings.AntColonyBoids.DEFAULT_MARK_WEIGHT,
                            Optional.empty()),
                    new SearchPatternVersion.AntColonyBoids(Optional.empty(), DEFAULT_BOIDS, 4,
                            Optional.of(Duration.ofMinutes(90))));
        }
    }

    @Nested
    class InvalidFile {

        @Test
        void missingRequiredFields_areAllReported() {
            assertThat(errorsOf("{ \"seed\": 7 }")).containsExactly(
                    "droneCarriers: is missing",
                    "searchPatterns: is missing");
        }

        @Test
        void unknownField_isRefused_withTheClosestName() {
            assertThat(errorsOf("{ " + CARRIERS + """
                    , "searchPatterns": { "lawnmowr": [ {} ], "boids": [ { "cohesionWeigth": 1 } ] },
                      "simulationCounts": 50 }
                    """)).containsExactly(
                    "simulationCounts: is not a field of the evaluation plan file, did you mean"
                            + " simulationCount?",
                    "searchPatterns.lawnmowr: is not a field of the evaluation plan file, did you"
                            + " mean lawnmower?",
                    "searchPatterns.boids[0].cohesionWeigth: is not a field of the evaluation"
                            + " plan file, did you mean cohesionWeight?");
        }

        @Test
        void emptyLists_areRefused() {
            assertThat(errorsOf("{ \"droneCarriers\": [], \"searchPatterns\": {} }"))
                    .containsExactly(
                            "droneCarriers: is empty, expected at least one drone carrier",
                            "searchPatterns: is empty, expected at least one of: boids,"
                                    + " lawnmower, lawnmowerSpread, antColony, antColonyBoids");
            assertThat(errorsOf(withPatterns("{ \"boids\": [] }"))).containsExactly(
                    "searchPatterns.boids: is empty, expected at least one version");
        }

        @Test
        void wrongFleets_areAllReported() {
            assertThat(errorsOf("""
                    { "droneCarriers": [ { "fleets": [] },
                        { "model": "swarm-carrier",
                          "fleets": [ { "side-scan-drone": 0 }, {}, { "side-scan-drone": 2.5 } ] } ],
                      "searchPatterns": { "boids": [ {} ] } }
                    """)).containsExactly(
                    "droneCarriers[0].model: is missing",
                    "droneCarriers[0].fleets: is empty, expected at least one fleet",
                    "droneCarriers[1].fleets[0].side-scan-drone: 0 is not valid, expected a"
                            + " whole number of drones of at least 1",
                    "droneCarriers[1].fleets[1]: is empty, expected at least one drone model"
                            + " and its number of drones",
                    "droneCarriers[1].fleets[2].side-scan-drone: 2.5 is not valid, expected a"
                            + " whole number of drones of at least 1");
        }

        @Test
        void sameCarrierOrSameFleetTwice_isRefused() {
            assertThat(errorsOf("""
                    { "droneCarriers": [
                        { "model": "swarm-carrier",
                          "fleets": [ { "side-scan-drone": 10 }, { "side-scan-drone": 10 } ] },
                        { "model": "swarm-carrier", "fleets": [ { "side-scan-drone": 5 } ] } ],
                      "searchPatterns": { "boids": [ {} ] } }
                    """)).containsExactly(
                    "droneCarriers[0].fleets[1]: is the same fleet as droneCarriers[0].fleets[0],"
                            + " it would be scored twice",
                    "droneCarriers[1].model: swarm-carrier is already droneCarriers[0]: give it"
                            + " one entry with all its fleets");
        }

        @Test
        void wrongSettingsOfTheVersions_areAllReported() {
            assertThat(errorsOf(withPatterns("""
                    { "boids": [ { "separationWeight": -1, "perceptionRadiusMeters": 0 } ],
                      "lawnmower": [ { "lineSpacingMeters": [85, 35] },
                                     { "lineSpacingMeters": [0.5] },
                                     { "lineSpacingMeters": [10, 20, 30] } ],
                      "antColony": [ { "markHalfLifeHours": 0 } ],
                      "antColonyBoids": [ { "markWeight": -2 } ] }
                    """))).containsExactly(
                    "searchPatterns.boids[0].separationWeight: -1 is not valid, expected a"
                            + " weight of at least 0",
                    "searchPatterns.boids[0].perceptionRadiusMeters: 0 is not valid, expected a"
                            + " radius in metres above 0",
                    "searchPatterns.lawnmower[0].lineSpacingMeters: [85,35] is not valid,"
                            + " expected one distance, or two with the shortest first, each of at"
                            + " least 1 m",
                    "searchPatterns.lawnmower[1].lineSpacingMeters: [0.5] is not valid,"
                            + " expected one distance, or two with the shortest first, each of at"
                            + " least 1 m",
                    "searchPatterns.lawnmower[2].lineSpacingMeters: [10,20,30] is not valid,"
                            + " expected one distance, or two with the shortest first, each of at"
                            + " least 1 m",
                    "searchPatterns.antColony[0].markHalfLifeHours: 0 is not valid, expected a"
                            + " number of hours above 0, or no field for marks that never fade",
                    "searchPatterns.antColonyBoids[0].markWeight: -2 is not valid, expected a"
                            + " weight of at least 0");
        }

        @Test
        void sameVersionTwice_isRefused_evenWithAnotherName() {
            assertThat(errorsOf(withPatterns("""
                    { "boids": [ { "name": "a" }, { "name": "b" }, { "name": "a",
                                   "separationWeight": 3 } ] }
                    """))).containsExactly(
                    "searchPatterns.boids[1]: has the same settings as searchPatterns.boids[0],"
                            + " it would be scored twice",
                    "searchPatterns.boids[2].name: \"a\" is already the name of"
                            + " searchPatterns.boids[0]");
        }

        @Test
        void wrongScoringMethod_isReported() {
            assertThat(errorsOf("{ " + CARRIERS + """
                    , "searchPatterns": { "boids": [ {} ] },
                      "simulationCount": 0, "seed": 4.2, "successThresholdPercent": 120 }
                    """)).containsExactly(
                    "simulationCount: 0 is not valid, expected a whole number of at least 1",
                    "seed: 4.2 is not valid, expected a whole number",
                    "successThresholdPercent: 120 is not valid, expected a percentage above 0"
                            + " and up to 100");
        }

        @Test
        void notJson_isReported() {
            assertThat(errorsOf("{ \"droneCarriers\": [ ")).singleElement().asString()
                    .startsWith("file: is not valid JSON");
        }

        @Test
        void fieldWrittenTwice_isReported() {
            assertThat(errorsOf("{ " + CARRIERS + ", \"searchPatterns\": { \"boids\": [ {} ] },"
                    + " \"seed\": 1, \"seed\": 2 }")).singleElement().asString()
                    .startsWith("file: is not valid JSON");
        }
    }

    @Nested
    class CheckedAgainstTheCatalog {

        @Test
        void unknownDroneCarrierAndDroneModels_areInTheSameList() {
            assertThat(errorsOf("""
                    { "droneCarriers": [
                        { "model": "swarm-carier", "fleets": [ { "side-scan-drne": 10 } ] },
                        { "model": "tanker", "fleets": [ { "submarine": 1 } ] } ],
                      "searchPatterns": { "boids": [ { "separationWeight": -1 } ] } }
                    """)).containsExactly(
                    "droneCarriers[0].model: swarm-carier is not a drone carrier of the catalog,"
                            + " did you mean swarm-carrier?",
                    "droneCarriers[0].fleets[0].side-scan-drne: is not a drone model of the"
                            + " catalog, did you mean side-scan-drone?",
                    "droneCarriers[1].model: tanker is not a drone carrier of the catalog,"
                            + " expected one of: swarm-carrier, large-swarm-carrier",
                    "droneCarriers[1].fleets[0].submarine: is not a drone model of the catalog,"
                            + " expected one of: side-scan-drone, hovering-drone",
                    "searchPatterns.boids[0].separationWeight: -1 is not valid, expected a"
                            + " weight of at least 0");
        }

        @Test
        void demoModel_isRefused() {
            assertThat(errorsOf("""
                    { "droneCarriers": [
                        { "model": "swarm-carrier", "fleets": [ { "demo-side-scan-drone": 10 } ] } ],
                      "searchPatterns": { "boids": [ {} ] } }
                    """)).containsExactly(
                    "droneCarriers[0].fleets[0].demo-side-scan-drone: is for the live demo only,"
                            + " expected one of: side-scan-drone, hovering-drone");
        }

        @Test
        void fleetOfMoreDronesThanAnIntHolds_isAnErrorNotACrash() {
            assertThat(errorsOf("""
                    { "droneCarriers": [
                        { "model": "swarm-carrier",
                          "fleets": [ { "side-scan-drone": 2147483647, "hovering-drone": 1 } ] } ],
                      "searchPatterns": { "boids": [ {} ] } }
                    """)).containsExactly(
                    "droneCarriers[0].fleets[0]: has 2147483648 drones, but swarm-carrier"
                            + " carries 20");
        }

        @Test
        void fleetTooBigForItsDroneCarrier_isRefused() {
            assertThat(errorsOf("""
                    { "droneCarriers": [
                        { "model": "swarm-carrier",
                          "fleets": [ { "side-scan-drone": 20 },
                                      { "side-scan-drone": 20, "hovering-drone": 5 } ] },
                        { "model": "large-swarm-carrier", "fleets": [ { "side-scan-drone": 25 } ] } ],
                      "searchPatterns": { "boids": [ {} ] } }
                    """)).containsExactly(
                    "droneCarriers[0].fleets[1]: has 25 drones, but swarm-carrier carries 20");
        }
    }
}
