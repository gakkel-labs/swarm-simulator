package fr.gakkel.swarmsimulator.swarmserver.config;

import fr.gakkel.swarmsimulator.swarmserver.domain.CoverageGoals;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropPoint;
import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class JsonMissionFileTest {

    /** The example of the repository, the one the README shows to the operator. */
    private static final Path EXAMPLE = Path.of("..", "examples", "mission.json");

    /** The required fields only. */
    private static final String MINIMAL = """
            {
              "searchArea": { "widthMeters": 7000, "lengthMeters": 5000 },
              "seabedDepthMeters": 3900,
              "dropPoint": { "eastMeters": 3500, "northMeters": 2500 },
              "limitTimeHours": 12
            }
            """;

    @Nested
    class ValidFile {

        @Test
        void exampleOfTheRepository_givesItsMission() {
            Mission mission = JsonMissionFile.read(EXAMPLE);

            assertThat(mission).isEqualTo(new Mission(new SearchArea(7000, 7000), 1000,
                    LossRiskLevel.NONE, Optional.of(new DropPoint(3500, 3500)),
                    Optional.of(Duration.ofHours(12)), new CoverageGoals(95, 99), 20));
        }

        @Test
        void requiredFieldsOnly_takeTheDefaultsForTheOthers() {
            Mission mission = JsonMissionFile.parse(MINIMAL, "mission.json");

            assertThat(mission).isEqualTo(new Mission(new SearchArea(7000, 5000), 3900,
                    LossRiskLevel.NONE, Optional.of(new DropPoint(3500, 2500)),
                    Optional.of(Duration.ofHours(12)), CoverageGoals.DEFAULT,
                    Mission.DEFAULT_NO_WRECK_SHARE_PERCENT));
        }

        @Test
        void optionalFields_areTheOnesOfTheMission() {
            Mission mission = JsonMissionFile.parse("""
                    {
                      "searchArea": { "widthMeters": 7000, "lengthMeters": 5000 },
                      "seabedDepthMeters": 3900,
                      "dropPoint": { "eastMeters": 3500, "northMeters": 2500 },
                      "limitTimeHours": 1.5,
                      "lossRisk": "Medium",
                      "coverageThresholdPercent": 90,
                      "stopCoveragePercent": 97.5,
                      "noWreckSharePercent": 0
                    }
                    """, "mission.json");

            assertThat(mission.limitTime()).contains(Duration.ofMinutes(90));
            assertThat(mission.lossRisk()).isEqualTo(LossRiskLevel.MEDIUM);
            assertThat(mission.coverageGoals()).isEqualTo(new CoverageGoals(90, 97.5));
            assertThat(mission.noWreckSharePercent()).isZero();
        }
    }

    /** The value of each required field in {@link #MINIMAL}, as written there. */
    private static final Map<String, String> MINIMAL_VALUES = Map.of(
            "searchArea", "{ \"widthMeters\": 7000, \"lengthMeters\": 5000 }",
            "seabedDepthMeters", "3900",
            "dropPoint", "{ \"eastMeters\": 3500, \"northMeters\": 2500 }",
            "limitTimeHours", "12");

    /** The required fields with one of them replaced: {@code "seabedDepthMeters": -5}. */
    private static String minimalWith(String field, String json) {
        return MINIMAL.replace("\"" + field + "\": " + MINIMAL_VALUES.get(field),
                "\"" + field + "\": " + json);
    }

    /** The errors of an invalid mission file, one "field: problem" each. */
    private static List<String> errorsOf(String json) {
        Throwable thrown = catchThrowable(() -> JsonMissionFile.parse(json, "mission.json"));
        assertThat(thrown).isInstanceOf(InvalidInputException.class);
        return ((InvalidInputException) thrown).errors().stream().map(InputError::toString)
                .toList();
    }

    @Nested
    class RefusedValue {

        @Test
        void searchAreaWidthNotPositive_namesTheField() {
            assertThat(errorsOf(minimalWith("searchArea",
                    "{ \"widthMeters\": -7000, \"lengthMeters\": 5000 }")))
                    .containsExactly("searchArea.widthMeters: -7000 is not valid, expected a"
                            + " length in metres above 0");
        }

        @Test
        void searchAreaLengthZero_namesTheField() {
            assertThat(errorsOf(minimalWith("searchArea",
                    "{ \"widthMeters\": 7000, \"lengthMeters\": 0 }")))
                    .containsExactly("searchArea.lengthMeters: 0 is not valid, expected a"
                            + " length in metres above 0");
        }

        @Test
        void searchAreaTooLargeForTheCoverage_isRefused() {
            assertThat(errorsOf(minimalWith("searchArea",
                    "{ \"widthMeters\": 200000, \"lengthMeters\": 100000 }")))
                    .singleElement().asString()
                    .startsWith("searchArea: 200000 x 100000 m is not valid, expected");
        }

        @Test
        void seabedDepthNotPositive_isRefused() {
            assertThat(errorsOf(minimalWith("seabedDepthMeters", "-5")))
                    .containsExactly("seabedDepthMeters: -5 is not valid, expected a depth in"
                            + " metres above 0");
        }

        @Test
        void dropPointOutsideTheSearchArea_isRefused() {
            assertThat(errorsOf(minimalWith("dropPoint",
                    "{ \"eastMeters\": 8000, \"northMeters\": 2500 }")))
                    .containsExactly("dropPoint: east 8000 m, north 2500 m is not valid,"
                            + " expected a point inside the search area 7000 x 5000 m");
        }

        @Test
        void limitTimeOfZero_isRefused() {
            assertThat(errorsOf(minimalWith("limitTimeHours", "0")))
                    .containsExactly("limitTimeHours: 0 is not valid, expected from 1 s to"
                            + " one year");
        }

        @Test
        void limitTimeOverOneYear_isRefused() {
            assertThat(errorsOf(minimalWith("limitTimeHours", "9000")))
                    .containsExactly("limitTimeHours: 9000 is not valid, expected from 1 s to"
                            + " one year");
        }

        @Test
        void unknownLossRisk_listsTheKnownLevels() {
            assertThat(errorsOf(MINIMAL.replace("\"limitTimeHours\": 12",
                    "\"limitTimeHours\": 12, \"lossRisk\": \"medum\"")))
                    .containsExactly("lossRisk: \"medum\" is not valid, expected one of: none,"
                            + " low, medium, high, extreme");
        }

        @Test
        void coverageThresholdOf950_isTheExampleOfTheIssue() {
            assertThat(errorsOf(MINIMAL.replace("\"limitTimeHours\": 12",
                    "\"limitTimeHours\": 12, \"coverageThresholdPercent\": 950")))
                    .containsExactly("coverageThresholdPercent: 950 is not valid, expected a"
                            + " percentage above 0 and up to 100");
        }

        @Test
        void stopCoverageBelowTheThreshold_isRefused() {
            assertThat(errorsOf(MINIMAL.replace("\"limitTimeHours\": 12",
                    "\"limitTimeHours\": 12, \"coverageThresholdPercent\": 99.5")))
                    .containsExactly("stopCoveragePercent: 99 is not valid, expected at least"
                            + " the coverage threshold 99.5");
        }

        @Test
        void noWreckShareOfHundredPercent_isRefused() {
            assertThat(errorsOf(MINIMAL.replace("\"limitTimeHours\": 12",
                    "\"limitTimeHours\": 12, \"noWreckSharePercent\": 100")))
                    .containsExactly("noWreckSharePercent: 100 is not valid, expected a"
                            + " percentage from 0 to less than 100");
        }
    }

    @Nested
    class RefusedFile {

        @Test
        void missingRequiredField_isRefused() {
            assertThat(errorsOf(MINIMAL.replace(",\n  \"limitTimeHours\": 12", "")))
                    .containsExactly("limitTimeHours: is missing");
        }

        @Test
        void missingObject_isRefused() {
            assertThat(errorsOf(MINIMAL.replaceFirst(
                    "\"dropPoint\": \\{[^}]*},\n", "")))
                    .containsExactly("dropPoint: is missing");
        }

        @Test
        void unknownField_suggestsTheClosestOne() {
            assertThat(errorsOf(MINIMAL.replace("limitTimeHours", "limitTimeHour")))
                    .containsExactlyInAnyOrder(
                            "limitTimeHour: is not a field of the mission file, did you mean"
                                    + " limitTimeHours?",
                            "limitTimeHours: is missing");
        }

        @Test
        void unknownFieldInAnObject_namesItsPath() {
            assertThat(errorsOf(minimalWith("searchArea", "{ \"widthMeters\": 7000,"
                    + " \"lengthMeters\": 5000, \"depthMeters\": 10 }")))
                    .containsExactly("searchArea.depthMeters: is not a field of the mission"
                            + " file");
        }

        @Test
        void textInsteadOfANumber_isRefused() {
            assertThat(errorsOf(minimalWith("seabedDepthMeters", "\"deep\"")))
                    .containsExactly("seabedDepthMeters: \"deep\" is not valid, expected a"
                            + " number");
        }

        @Test
        void notJson_isRefused() {
            assertThat(errorsOf("{ \"searchArea\": "))
                    .singleElement().asString().startsWith("file: is not valid JSON");
        }

        @Test
        void notAnObject_isRefused() {
            assertThat(errorsOf("[1, 2]"))
                    .containsExactly("file: [1,2] is not valid, expected a JSON object");
        }

        @Test
        void missingFile_isRefused() {
            Throwable thrown = catchThrowable(() ->
                    JsonMissionFile.read(Path.of("no-such-mission.json")));

            assertThat(thrown).isInstanceOf(InvalidInputException.class)
                    .hasMessageContaining("file: cannot be read");
        }

        @Test
        void numberTooLargeForADouble_isRefusedWithTheOtherErrors() {
            assertThat(errorsOf(minimalWith("dropPoint",
                    "{ \"eastMeters\": 1e999, \"northMeters\": 2500 }")
                    .replace("\"seabedDepthMeters\": 3900", "\"seabedDepthMeters\": -5")))
                    .hasSize(2)
                    .anySatisfy(error -> assertThat(error)
                            .startsWith("dropPoint.eastMeters: ")
                            .endsWith("is not valid, expected a finite number"));
        }

        @Test
        void sameFieldTwice_isRefused() {
            assertThat(errorsOf(MINIMAL.replace("\"limitTimeHours\": 12",
                    "\"limitTimeHours\": 12, \"limitTimeHours\": 1200")))
                    .singleElement().asString().startsWith("file: is not valid JSON")
                    .contains("limitTimeHours");
        }

        @Test
        void severalErrors_areAllReportedAtOnce() {
            assertThat(errorsOf("""
                    {
                      "searchArea": { "widthMeters": -1, "lengthMeters": 5000 },
                      "seabedDepthMeters": 0,
                      "dropPoint": { "eastMeters": 3500, "northMeters": 2500 },
                      "limitTimeHours": 12,
                      "coverageThresholdPercent": 950
                    }
                    """)).hasSize(3);
        }
    }
}
