package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.domain.CoverageGoals;
import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.Scenario;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScenarioSetTest {

    private static final double SEABED_DEPTH = 1000;
    private static final Mission MISSION = missionWithNoWreckShare(20);

    private static Mission missionWithNoWreckShare(double sharePercent) {
        return new Mission(new SearchArea(3000, 5000), SEABED_DEPTH, LossRiskLevel.NONE,
                Optional.empty(), Optional.empty(), CoverageGoals.DEFAULT, sharePercent);
    }

    private static List<Vector3D> wreckPositions(ScenarioSet scenarioSet) {
        return scenarioSet.scenarios().stream()
                .flatMap(scenario -> scenario.wreckPosition().stream())
                .toList();
    }

    @Nested
    class SameScenariosForEveryFleet {

        @Test
        void draw_sameMissionAndMasterSeed_givesTheSameScenarios() {
            assertThat(ScenarioSet.draw(MISSION, 300, 42L))
                    .isEqualTo(ScenarioSet.draw(MISSION, 300, 42L));
        }

        @Test
        void draw_anotherMasterSeed_givesOtherScenarios() {
            assertThat(ScenarioSet.draw(MISSION, 300, 43L).scenarios())
                    .doesNotContainAnyElementsOf(ScenarioSet.draw(MISSION, 300, 42L).scenarios());
        }

        @Test
        void draw_moreScenarios_keepsTheFirstOnes() {
            List<Scenario> small = ScenarioSet.draw(MISSION, 50, 42L).scenarios();
            List<Scenario> large = ScenarioSet.draw(MISSION, 300, 42L).scenarios();

            assertThat(large).startsWith(small.toArray(new Scenario[0]));
        }

        @Test
        void draw_eachScenario_hasItsOwnSeed() {
            List<Scenario> scenarios = ScenarioSet.draw(MISSION, 300, 42L).scenarios();

            assertThat(scenarios).extracting(Scenario::seed).doesNotHaveDuplicates();
        }
    }

    @Nested
    class NoWreckScenarios {

        @ParameterizedTest
        @CsvSource({"20, 300, 60", "0, 300, 0", "35, 100, 35", "20, 4, 1", "20, 2, 0",
                "0.3, 300, 1", "12.5, 80, 10", "32.3, 1000, 323", "64.6, 500, 323"})
        void draw_shareOfTheMission_isTheShareOfTheScenariosWithNoWreck(
                double sharePercent, int scenarioCount, int expectedNoWreckCount) {
            ScenarioSet scenarioSet = ScenarioSet.draw(
                    missionWithNoWreckShare(sharePercent), scenarioCount, 42L);

            assertThat(scenarioSet.noWreckCount()).isEqualTo(expectedNoWreckCount);
        }

        @Test
        void draw_twentyPercent_putsOneInEveryFiveScenarios() {
            List<Scenario> scenarios = ScenarioSet.draw(MISSION, 10, 42L).scenarios();

            assertThat(scenarios).extracting(scenario -> scenario.wreckPosition().isEmpty())
                    .containsExactly(false, false, true, false, false,
                            false, false, true, false, false);
        }
    }

    @Nested
    class WreckPositions {

        @Test
        void draw_eachWreck_liesOnTheSeabedOfTheSearchArea() {
            assertThat(wreckPositions(ScenarioSet.draw(MISSION, 300, 42L)))
                    .hasSize(240)
                    .allSatisfy(position -> {
                        assertThat(position.x()).isBetween(0.0, 3000.0);
                        assertThat(position.y()).isEqualTo(-SEABED_DEPTH);
                        assertThat(position.z()).isBetween(0.0, 5000.0);
                    });
        }

        @Test
        void draw_everyWreck_liesAtAnotherPlace() {
            assertThat(wreckPositions(ScenarioSet.draw(MISSION, 300, 42L)))
                    .doesNotHaveDuplicates();
        }

        @Test
        void draw_wrecks_areSpreadOverTheWholeSearchArea() {
            // 240 wrecks over 4 quarters: about 60 in each, far from empty.
            List<Vector3D> positions = wreckPositions(ScenarioSet.draw(MISSION, 300, 42L));

            for (boolean east : new boolean[] {false, true}) {
                for (boolean north : new boolean[] {false, true}) {
                    assertThat(positions)
                            .filteredOn(position -> position.x() > 1500 == east
                                    && position.z() > 2500 == north)
                            .hasSizeBetween(40, 80);
                }
            }
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void draw_noScenario_throwsIllegalArgumentException(int scenarioCount) {
        assertThatThrownBy(() -> ScenarioSet.draw(MISSION, scenarioCount, 42L))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void constructor_noScenario_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new ScenarioSet(List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
