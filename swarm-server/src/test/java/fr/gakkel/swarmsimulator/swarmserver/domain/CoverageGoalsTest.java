package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The coverage for a success and the one where the search stops (#133, #217). */
class CoverageGoalsTest {

    @Test
    void byDefault_succeedsAt95PercentAndStopsAt99Percent() {
        assertThat(CoverageGoals.DEFAULT.thresholdPercent()).isEqualTo(95.0);
        assertThat(CoverageGoals.DEFAULT.stopPercent()).isEqualTo(99.0);
    }

    @ParameterizedTest
    @CsvSource({"0.1, 99", "80, 90", "95, 95", "95, 100", "100, 100"})
    void constructor_stopAtTheThresholdOrAbove_keepsBoth(double thresholdPercent,
                                                         double stopPercent) {
        CoverageGoals goals = new CoverageGoals(thresholdPercent, stopPercent);

        assertThat(goals.thresholdPercent()).isEqualTo(thresholdPercent);
        assertThat(goals.stopPercent()).isEqualTo(stopPercent);
    }

    @Test
    void constructor_stopBelowTheThreshold_throwsIllegalArgumentException() {
        // The search would always stop before the success: a mission with no wreck never succeeds.
        assertThatThrownBy(() -> new CoverageGoals(99.5, 99))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("stop coverage 99 is not valid, expected at least the coverage"
                        + " threshold 99.5");
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, -1.0, 100.1, Double.NaN})
    void constructor_thresholdOutOfRange_throwsIllegalArgumentException(double thresholdPercent) {
        assertThatThrownBy(() -> new CoverageGoals(thresholdPercent, 100))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("coverage threshold");
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, -1.0, 100.1, Double.NaN})
    void constructor_stopOutOfRange_throwsIllegalArgumentException(double stopPercent) {
        assertThatThrownBy(() -> new CoverageGoals(95, stopPercent))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("stop coverage");
    }

    @Test
    void percentProblem_inRange_hasNoProblem() {
        assertThat(CoverageGoals.percentProblem(95)).isEmpty();
    }

    @Test
    void percentProblem_typingMistake_givesTheValueAndWhatIsExpected() {
        assertThat(CoverageGoals.percentProblem(950))
                .contains("950 is not valid, expected a percentage above 0 and up to 100");
    }
}
