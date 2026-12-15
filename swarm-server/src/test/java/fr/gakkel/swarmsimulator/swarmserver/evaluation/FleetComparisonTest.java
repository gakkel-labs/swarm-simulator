package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FleetComparisonTest {

    @Nested
    class ScenarioByScenario {

        @Test
        void of_countsTheScenariosThatOnlyOneFleetSucceeds() {
            ScenarioSuccesses first = new ScenarioSuccesses(List.of(true, true, false, true));
            ScenarioSuccesses second = new ScenarioSuccesses(List.of(true, false, true, false));

            FleetComparison comparison = FleetComparison.of(first, second);

            // Scenarios succeeded by both fleets, or by none, say nothing about the difference.
            assertThat(comparison.onlyFirstSucceeds()).isEqualTo(2);
            assertThat(comparison.onlySecondSucceeds()).isEqualTo(1);
        }

        @Test
        void of_notTheSameScenarioCount_throwsIllegalArgumentException() {
            ScenarioSuccesses three = new ScenarioSuccesses(List.of(true, true, false));
            ScenarioSuccesses two = new ScenarioSuccesses(List.of(true, false));

            assertThatThrownBy(() -> FleetComparison.of(three, two))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("same scenarios");
        }
    }

    @Nested
    class RealDifferenceOrLuck {

        @Test
        void isRealDifference_12Against2_isReal() {
            assertThat(new FleetComparison(12, 2).isRealDifference()).isTrue();
        }

        @Test
        void isRealDifference_5Against4_isLuck() {
            assertThat(new FleetComparison(5, 4).isRealDifference()).isFalse();
        }

        @Test
        void isRealDifference_8Against1_isRealButNot7Against1() {
            // A fair coin gives 8 heads out of 9 less than 5 times in 100, 7 out of 8 more often.
            assertThat(new FleetComparison(8, 1).isRealDifference()).isTrue();
            assertThat(new FleetComparison(1, 8).isRealDifference()).isTrue();
            assertThat(new FleetComparison(7, 1).isRealDifference()).isFalse();
        }

        @Test
        void isRealDifference_sameScenariosSucceeded_isLuck() {
            assertThat(new FleetComparison(0, 0).isRealDifference()).isFalse();
        }

        @Test
        void isRealDifference_manyScenarios_staysComputable() {
            // 2 to the power 1,100 is too large for a double: the chance is added in logarithms.
            assertThat(new FleetComparison(560, 540).isRealDifference()).isFalse();
            assertThat(new FleetComparison(700, 400).isRealDifference()).isTrue();
        }

        @Test
        void constructor_negativeCount_throwsIllegalArgumentException() {
            assertThatThrownBy(() -> new FleetComparison(-1, 3))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void scenarioSuccesses_of_usesTheSuccessRuleOfTheScore() {
        // The second run finds the wreck after the limit time: a failure for the score too.
        ScenarioSuccesses successes = ScenarioSuccesses.of(ScoreTest.MISSION,
                List.of(ScoreTest.wreckFound(5), ScoreTest.wreckFound(13), ScoreTest.wreckMissed()));

        assertThat(successes.succeeded()).containsExactly(true, false, false);
    }
}
