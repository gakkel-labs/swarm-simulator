package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class LossRiskLevelTest {

    private static final double SECONDS_PER_DAY = 24 * 3600;
    private static final double ONE_STEP_SECONDS = 1.0 / 30; // the simulation runs at 30 steps per second

    @Nested
    class LossProbabilityPerDay {

        @Test
        void levels_giveTheAgreedChanceOfLosingADroneInOneDayOfDiving() {
            assertThat(LossRiskLevel.NONE.lossProbabilityPerDay()).isEqualTo(0.0);
            assertThat(LossRiskLevel.LOW.lossProbabilityPerDay()).isEqualTo(0.002);
            assertThat(LossRiskLevel.MEDIUM.lossProbabilityPerDay()).isEqualTo(0.02);
            assertThat(LossRiskLevel.HIGH.lossProbabilityPerDay()).isEqualTo(0.05);
            assertThat(LossRiskLevel.EXTREME.lossProbabilityPerDay()).isEqualTo(0.15);
        }

        @Test
        void eachLevel_isRiskierThanThePreviousOne() {
            LossRiskLevel[] levels = LossRiskLevel.values();
            for (int index = 1; index < levels.length; index++) {
                assertThat(levels[index].lossProbabilityPerDay()
                        > levels[index - 1].lossProbabilityPerDay())
                        .as(levels[index].name())
                        .isTrue();
            }
        }
    }

    @Nested
    class LossProbabilityDuring {

        @ParameterizedTest
        @EnumSource(LossRiskLevel.class)
        void oneDay_givesTheProbabilityPerDay(LossRiskLevel level) {
            assertThat(level.lossProbabilityDuring(SECONDS_PER_DAY))
                    .isCloseTo(level.lossProbabilityPerDay(), within(1e-12));
        }

        @Test
        void twoDays_isTheChanceOfLosingTheDroneOnEitherDay() {
            // Surviving two days = surviving the first day and the second: 0.98 x 0.98.
            double survivalTwoDays = 0.98 * 0.98;

            assertThat(LossRiskLevel.MEDIUM.lossProbabilityDuring(2 * SECONDS_PER_DAY))
                    .isCloseTo(1 - survivalTwoDays, within(1e-12));
        }

        @Test
        void oneSimulationStep_isTinyButNotZero() {
            double probability = LossRiskLevel.LOW.lossProbabilityDuring(ONE_STEP_SECONDS);

            assertThat(probability > 0).as("the risk must not vanish in a short step").isTrue();
            assertThat(probability < 1e-7).as("got " + probability).isTrue();
        }

        @Test
        void none_neverLosesADrone() {
            assertThat(LossRiskLevel.NONE.lossProbabilityDuring(10 * SECONDS_PER_DAY))
                    .isEqualTo(0.0);
        }

        @Test
        void negativeDuration_throwsIllegalArgumentException() {
            assertThatThrownBy(() -> LossRiskLevel.LOW.lossProbabilityDuring(-1.0))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void notANumberDuration_throwsIllegalArgumentException() {
            assertThatThrownBy(() -> LossRiskLevel.LOW.lossProbabilityDuring(Double.NaN))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    class FromSetting {

        @Test
        void lowerCaseName_givesTheLevel() {
            assertThat(LossRiskLevel.fromSetting("extreme")).isEqualTo(LossRiskLevel.EXTREME);
        }

        @Test
        void spacesAndUpperCase_areAccepted() {
            assertThat(LossRiskLevel.fromSetting(" Medium ")).isEqualTo(LossRiskLevel.MEDIUM);
        }

        @Test
        void unknownName_throwsWithTheAllowedValues() {
            assertThatThrownBy(() -> LossRiskLevel.fromSetting("huge"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("loss risk level 'huge' is unknown; expected one of: "
                            + "none, low, medium, high, extreme");
        }
    }
}
