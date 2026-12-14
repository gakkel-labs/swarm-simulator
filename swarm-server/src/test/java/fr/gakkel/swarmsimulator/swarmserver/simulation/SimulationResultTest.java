package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.EndReason;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.RunEnded;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** When a scenario is a success (problem sheet, section 4, #133). */
class SimulationResultTest {

    private static SimulationResult result(EndReason reason, boolean wreckPresent,
                                           double coveragePercent) {
        RunEnded end = new RunEnded(reason, 3600);
        return new SimulationResult(end, List.of(end), wreckPresent, coveragePercent,
                OptionalDouble.empty(), Optional.empty());
    }

    @Test
    void isSuccess_wreckDetected_isTrue() {
        assertThat(result(EndReason.TARGET_DETECTED, true, 40).isSuccess()).isTrue();
    }

    @Test
    void isSuccess_noWreckAndCoverageReached_isTrue() {
        assertThat(result(EndReason.COVERAGE_REACHED, false, 95).isSuccess()).isTrue();
    }

    @Test
    void isSuccess_wreckMissedAndCoverageReached_isFalse() {
        // The operator concludes "no wreck here" and is wrong.
        assertThat(result(EndReason.COVERAGE_REACHED, true, 95).isSuccess()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(names = {"LIMIT_TIME_REACHED", "NO_DRONE_LEFT", "ALL_DRONES_BACK",
        "CONFIGURATION_NOT_POSSIBLE"})
    void isSuccess_anyOtherEnd_isFalse(EndReason reason) {
        assertThat(result(reason, true, 50).isSuccess()).isFalse();
        assertThat(result(reason, false, 50).isSuccess()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.1, 100.1, Double.NaN})
    void constructor_impossibleCoverage_throwsIllegalArgumentException(double coveragePercent) {
        assertThatThrownBy(() -> result(EndReason.ALL_DRONES_BACK, false, coveragePercent))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("coverage");
    }
}
