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
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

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
}
