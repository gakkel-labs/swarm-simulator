package fr.gakkel.swarmsimulator.swarmserver.config;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCatalog;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan.PlannedFleet;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan;
import fr.gakkel.swarmsimulator.swarmserver.domain.ForcedLossProfile;
import fr.gakkel.swarmsimulator.swarmserver.domain.ForcedLossSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineDirection;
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
            "fleets": [
              { "groups": [ { "droneCarrier": "swarm-carrier",
                              "drones": { "side-scan-drone": 10 } } ] }
            ]""";

    /** A fleet of one group, as the file writes it. */
    private static String fleet(String droneCarrier, String drones) {
        return "{ \"groups\": [ { \"droneCarrier\": \"" + droneCarrier + "\", \"drones\": "
                + drones + " } ] }";
    }

    /** A plan with these fleets and one Boids version. */
    private static String withFleets(String... fleets) {
        return "{ \"fleets\": [ " + String.join(", ", fleets)
                + " ], \"searchPatterns\": { \"boids\": [ {} ] } }";
    }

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

            assertThat(plan.droneCarrierModels())
                    .containsExactly("swarm-carrier", "large-swarm-carrier");
            assertThat(plan.configurationCount()).isPositive();
        }

        @Test
        void requiredFieldsOnly_takeTheDefaultsForTheOthers() {
            EvaluationPlan plan = parse(withPatterns("{ \"boids\": [ {} ] }"));

            assertThat(plan).isEqualTo(new EvaluationPlan(
                    List.of(new PlannedFleet("swarm-carrier", Map.of("side-scan-drone", 10))),
                    List.of(new SearchPatternVersion.Boids(Optional.empty(), DEFAULT_BOIDS)),
                    EvaluationPlan.DEFAULT_SIMULATION_COUNT, EvaluationPlan.DEFAULT_SEED,
                    EvaluationPlan.DEFAULT_SUCCESS_THRESHOLD_PERCENT,
                    EvaluationPlan.DEFAULT_SAFE_DISTANCE_METERS));
        }

        @Test
        void forcedLosses_areTheOnesOfTheFile() {
            EvaluationPlan plan = parse("{ " + CARRIERS + """
                    , "searchPatterns": { "boids": [ {} ] },
                      "forcedLosses": { "minDrones": 2, "maxDrones": 5,
                                        "profiles": ["start", "spread"], "scenarioCount": 50 } }
                    """);

            assertThat(plan.forcedLosses()).isEqualTo(new ForcedLossSettings(2, 5,
                    List.of(ForcedLossProfile.START, ForcedLossProfile.SPREAD), 50));
        }

        @Test
        void forcedLossesNotWritten_areTheDefaults() {
            EvaluationPlan plan = parse(withPatterns("{ \"boids\": [ {} ] }"));

            assertThat(plan.forcedLosses()).isEqualTo(ForcedLossSettings.DEFAULT);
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
        void safeDistance_isTheOneOfTheFile() {
            EvaluationPlan plan = parse("{ " + CARRIERS + """
                    , "searchPatterns": { "boids": [ {} ] }, "safeDistanceMeters": 25 }
                    """);

            assertThat(plan.safeDistanceMeters()).isEqualTo(25);
        }

        @Test
        void eachFleet_namesItsDroneCarrier_mixedOnesInTheOrderWritten() {
            EvaluationPlan plan = parse("""
                    { "fleets": [
                        { "groups": [ { "droneCarrier": "swarm-carrier",
                                        "drones": { "side-scan-drone": 10 } } ] },
                        { "groups": [ { "droneCarrier": "large-swarm-carrier",
                                        "drones": { "side-scan-drone": 28, "hovering-drone": 2 } } ] } ],
                      "searchPatterns": { "boids": [ {} ] } }
                    """);

            Map<String, Integer> mixed = new LinkedHashMap<>();
            mixed.put("side-scan-drone", 28);
            mixed.put("hovering-drone", 2);
            assertThat(plan.fleets()).containsExactly(
                    new PlannedFleet("swarm-carrier", Map.of("side-scan-drone", 10)),
                    new PlannedFleet("large-swarm-carrier", mixed));
            assertThat(plan.fleets().get(1).dronesByModel().keySet())
                    .containsExactly("side-scan-drone", "hovering-drone");
        }

        @Test
        void boidsVersion_aMissingWeightKeepsItsDefault() {
            List<SearchPatternVersion> versions = versionsOf("""
                    { "boids": [ { "name": "spread-out", "separationWeight": 3.0,
                                   "cohesionWeight": 0.5, "boundaryRepulsionRadiusMeters": 30 } ] }
                    """);

            assertThat(versions).containsExactly(new SearchPatternVersion.Boids(
                    Optional.of("spread-out"), BoidsConfig.builder().separationWeight(3.0)
                            .cohesionWeight(0.5).boundaryRepulsionRadius(30).build()));
        }

        @Test
        void lawnmowerVersions_lineDirectionGivenOrChosenForEachMission() {
            List<SearchPatternVersion> versions = versionsOf("""
                    { "lawnmower": [ { "lineDirection": "southNorth" },
                                     { "lineDirection": "westEast" } ] }
                    """);

            assertThat(versions).containsExactly(
                    new SearchPatternVersion.Lawnmower(Optional.empty(), Optional.empty(),
                            Optional.of(LineDirection.SOUTH_NORTH)),
                    new SearchPatternVersion.Lawnmower(Optional.empty(), Optional.empty(),
                            Optional.of(LineDirection.WEST_EAST)));
        }

        @Test
        void spreadLawnmowerVersions_lineDirectionGivenOrChosenForEachMission() {
            List<SearchPatternVersion> versions = versionsOf("""
                    { "lawnmowerSpread": [ { "lineDirection": "westEast" }, {} ] }
                    """);

            assertThat(versions).containsExactly(
                    new SearchPatternVersion.SpreadLawnmower(Optional.empty(), Optional.empty(),
                            Optional.of(LineDirection.WEST_EAST)),
                    new SearchPatternVersion.SpreadLawnmower(Optional.empty(), Optional.empty(),
                            Optional.empty()));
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
                    "fleets: is missing",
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
            assertThat(errorsOf("{ \"fleets\": [], \"searchPatterns\": {} }"))
                    .containsExactly(
                            "fleets: is empty, expected at least one fleet",
                            "searchPatterns: is empty, expected at least one of: boids,"
                                    + " lawnmower, lawnmowerSpread, antColony, antColonyBoids");
            assertThat(errorsOf(withPatterns("{ \"boids\": [] }"))).containsExactly(
                    "searchPatterns.boids: is empty, expected at least one version");
        }

        @Test
        void wrongFleets_areAllReported() {
            assertThat(errorsOf(withFleets(
                    "{ \"group\": [] }",
                    "{ \"groups\": [] }",
                    "{ \"groups\": [ { \"droneCarrier\": \"swarm-carrier\" } ] }",
                    fleet("swarm-carrier", "{ \"side-scan-drone\": 0 }"),
                    fleet("swarm-carrier", "{}"),
                    fleet("swarm-carrier", "{ \"side-scan-drone\": 2.5 }")))).containsExactly(
                    "fleets[0].group: is not a field of the evaluation plan file, did you mean"
                            + " groups?",
                    "fleets[0].groups: is missing",
                    "fleets[1].groups: is empty, expected at least one group",
                    "fleets[2].groups[0].drones: is missing",
                    "fleets[3].groups[0].drones.side-scan-drone: 0 is not valid, expected a"
                            + " whole number of drones of at least 1",
                    "fleets[4].groups[0].drones: is empty, expected at least one drone model"
                            + " and its number of drones",
                    "fleets[5].groups[0].drones.side-scan-drone: 2.5 is not valid, expected a"
                            + " whole number of drones of at least 1");
        }

        @Test
        void sameFleetTwice_isRefused() {
            assertThat(errorsOf(withFleets(
                    fleet("swarm-carrier", "{ \"side-scan-drone\": 10 }"),
                    fleet("large-swarm-carrier", "{ \"side-scan-drone\": 10 }"),
                    fleet("swarm-carrier", "{ \"side-scan-drone\": 10 }")))).containsExactly(
                    "fleets[2]: is the same fleet as fleets[0], it would be scored twice");
        }

        @Test
        void fleetOfSeveralGroupsOrOfDronesFromTheShip_isRefusedUntilItIsHandled() {
            assertThat(errorsOf(withFleets("""
                    { "groups": [
                        { "droneCarrier": "swarm-carrier", "drones": { "side-scan-drone": 10 } },
                        { "droneCarrier": "large-swarm-carrier", "drones": { "side-scan-drone": 30 } } ] }
                    """, "{ \"groups\": [ { \"drones\": { \"hovering-drone\": 2 } } ] }")))
                    .containsExactly(
                            "fleets[0].groups: has 2 groups, expected one: a fleet of several"
                                    + " drone carriers comes with #243",
                            "fleets[1].groups[0].droneCarrier: is missing: drones launched from"
                                    + " the ship come with #243");
        }

        @Test
        void perceptionRadius_isRefusedWithWhereTheRadiiComeFromNow() {
            assertThat(errorsOf(withPatterns("""
                    { "boids": [ { "perceptionRadiusMeters": 30 } ],
                      "antColonyBoids": [ { "perceptionRadiusMeters": 30 } ] }
                    """))).containsExactly(
                    "searchPatterns.boids[0].perceptionRadiusMeters: was removed: Boids hears the"
                            + " drones in the range of the acoustic modem of each model, and keeps"
                            + " them apart by the swath of their search sensors, both from the"
                            + " drone catalog (#245)",
                    "searchPatterns.antColonyBoids[0].perceptionRadiusMeters: was removed: Boids"
                            + " hears the drones in the range of the acoustic modem of each model,"
                            + " and keeps them apart by the swath of their search sensors, both"
                            + " from the drone catalog (#245)");
        }

        @Test
        void wrongSettingsOfTheVersions_areAllReported() {
            assertThat(errorsOf(withPatterns("""
                    { "boids": [ { "separationWeight": -1, "boundaryRepulsionRadiusMeters": 0 } ],
                      "lawnmower": [ { "lineSpacingMeters": [85, 35] },
                                     { "lineSpacingMeters": [0.5] },
                                     { "lineSpacingMeters": [10, 20, 30] },
                                     { "lineDirection": "diagonal" } ],
                      "lawnmowerSpread": [ { "lineDirection": "up" } ],
                      "antColony": [ { "markHalfLifeHours": 0 } ],
                      "antColonyBoids": [ { "markWeight": -2 } ] }
                    """))).containsExactly(
                    "searchPatterns.boids[0].separationWeight: -1 is not valid, expected a"
                            + " weight of at least 0",
                    "searchPatterns.boids[0].boundaryRepulsionRadiusMeters: 0 is not valid,"
                            + " expected a radius in metres above 0",
                    "searchPatterns.lawnmower[0].lineSpacingMeters: [85,35] is not valid,"
                            + " expected one distance, or two with the shortest first, each of at"
                            + " least 1 m",
                    "searchPatterns.lawnmower[1].lineSpacingMeters: [0.5] is not valid,"
                            + " expected one distance, or two with the shortest first, each of at"
                            + " least 1 m",
                    "searchPatterns.lawnmower[2].lineSpacingMeters: [10,20,30] is not valid,"
                            + " expected one distance, or two with the shortest first, each of at"
                            + " least 1 m",
                    "searchPatterns.lawnmower[3].lineDirection: \"diagonal\" is not valid,"
                            + " expected \"southNorth\" or \"westEast\", or no field to choose"
                            + " it for each mission",
                    "searchPatterns.lawnmowerSpread[0].lineDirection: \"up\" is not valid,"
                            + " expected \"southNorth\" or \"westEast\", or no field to choose"
                            + " it for each mission",
                    "searchPatterns.antColony[0].markHalfLifeHours: 0 is not valid, expected a"
                            + " number of hours above 0, or no field for marks that never fade",
                    "searchPatterns.antColonyBoids[0].markWeight: -2 is not valid, expected a"
                            + " weight of at least 0");
        }

        @Test
        void sameVersionTwice_isRefused_evenWithAnotherName() {
            assertThat(errorsOf(withPatterns("""
                    { "boids": [ { "name": "a" }, { "name": "b" }, { "name": "a",
                                   "separationWeight": 4 } ] }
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
        void wrongForcedLosses_areAllReported() {
            assertThat(errorsOf("{ " + CARRIERS + """
                    , "searchPatterns": { "boids": [ {} ] },
                      "forcedLosses": { "minDrones": 0, "maxDrones": 2.5, "profiles": ["late"],
                                        "scenarioCount": 0, "when": 1 } }
                    """)).containsExactlyInAnyOrder(
                    "forcedLosses.when: is not a field of the evaluation plan file",
                    "forcedLosses.minDrones: 0 is not valid, expected a whole number of at"
                            + " least 1",
                    "forcedLosses.maxDrones: 2.5 is not valid, expected a whole number",
                    "forcedLosses.profiles[0]: forced loss profile 'late' is unknown; expected"
                            + " one of: start, middle, end, spread",
                    "forcedLosses.scenarioCount: 0 is not valid, expected a whole number of at"
                            + " least 1");
        }

        @Test
        void forcedLossesMaximumBelowTheMinimum_isReported() {
            assertThat(errorsOf("{ " + CARRIERS + """
                    , "searchPatterns": { "boids": [ {} ] },
                      "forcedLosses": { "minDrones": 3, "maxDrones": 2 } }
                    """)).containsExactly("forcedLosses.maxDrones: 2 is not valid, expected"
                    + " at least minDrones (3)");
        }

        @Test
        void safeDistanceNotAbove0_isReported() {
            assertThat(errorsOf("{ " + CARRIERS + """
                    , "searchPatterns": { "boids": [ {} ] }, "safeDistanceMeters": 0 }
                    """)).containsExactly("safeDistanceMeters: 0 is not valid, expected a"
                    + " distance in metres above 0");
        }

        @Test
        void notJson_isReported() {
            assertThat(errorsOf("{ \"fleets\": [ ")).singleElement().asString()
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
            assertThat(errorsOf("{ \"fleets\": [ "
                    + fleet("swarm-carier", "{ \"side-scan-drne\": 10 }") + ", "
                    + fleet("tanker", "{ \"submarine\": 1 }") + " ], "
                    + "\"searchPatterns\": { \"boids\": [ { \"separationWeight\": -1 } ] } }"))
                    .containsExactly(
                    "fleets[0].groups[0].droneCarrier: swarm-carier is not a drone carrier of the"
                            + " catalog, did you mean swarm-carrier?",
                    "fleets[0].groups[0].drones.side-scan-drne: is not a drone model of the"
                            + " catalog, did you mean side-scan-drone?",
                    "fleets[1].groups[0].droneCarrier: tanker is not a drone carrier of the"
                            + " catalog, expected one of: swarm-carrier, large-swarm-carrier",
                    "fleets[1].groups[0].drones.submarine: is not a drone model of the catalog,"
                            + " expected one of: side-scan-drone, hovering-drone",
                    "searchPatterns.boids[0].separationWeight: -1 is not valid, expected a"
                            + " weight of at least 0");
        }

        @Test
        void demoModel_isRefused() {
            assertThat(errorsOf(withFleets(
                    fleet("swarm-carrier", "{ \"demo-side-scan-drone\": 10 }")))).containsExactly(
                    "fleets[0].groups[0].drones.demo-side-scan-drone: is for the live demo only,"
                            + " expected one of: side-scan-drone, hovering-drone");
        }

        @Test
        void fleetOfMoreDronesThanAnIntHolds_isAnErrorNotACrash() {
            assertThat(errorsOf(withFleets(fleet("swarm-carrier",
                    "{ \"side-scan-drone\": 2147483647, \"hovering-drone\": 1 }"))))
                    .containsExactly("fleets[0].groups[0]: has 2147483648 drones, but"
                            + " swarm-carrier carries 20");
        }

        @Test
        void fleetTooBigForItsDroneCarrier_isRefused() {
            assertThat(errorsOf(withFleets(
                    fleet("swarm-carrier", "{ \"side-scan-drone\": 20 }"),
                    fleet("swarm-carrier", "{ \"side-scan-drone\": 20, \"hovering-drone\": 5 }"),
                    fleet("large-swarm-carrier", "{ \"side-scan-drone\": 25 }"))))
                    .containsExactly(
                            "fleets[1].groups[0]: has 25 drones, but swarm-carrier carries 20");
        }
    }
}
