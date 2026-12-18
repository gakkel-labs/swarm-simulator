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
                                           double coveragePercent, boolean thresholdReached) {
        RunEnded end = new RunEnded(reason, 3600);
        return new SimulationResult(end, List.of(end), wreckPresent, coveragePercent,
                thresholdReached
                        ? Optional.of(new ThresholdReached(1800, OptionalDouble.empty()))
                        : Optional.empty(),
                OptionalDouble.empty(), Optional.empty(), Optional.empty());
    }

    @Test
    void isSuccess_wreckDetected_isTrue() {
        assertThat(result(EndReason.TARGET_DETECTED, true, 40, false).isSuccess()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(names = {"STOP_COVERAGE_REACHED", "LIMIT_TIME_REACHED", "NO_DRONE_LEFT",
        "ALL_DRONES_BACK"})
    void isSuccess_noWreckAndThresholdReached_isTrue(EndReason reason) {
        assertThat(result(reason, false, 97, true).isSuccess()).isTrue();
    }

    @Test
    void isSuccess_configurationNotPossible_isFalse() {
        assertThat(SimulationResult.configurationNotPossible(false).isSuccess()).isFalse();
        assertThat(result(EndReason.CONFIGURATION_NOT_POSSIBLE, false, 97, true).isSuccess())
                .isFalse();
    }

    @ParameterizedTest
    @EnumSource(names = {"STOP_COVERAGE_REACHED", "LIMIT_TIME_REACHED", "NO_DRONE_LEFT",
        "ALL_DRONES_BACK"})
    void isSuccess_wreckMissedAndThresholdReached_isFalse(EndReason reason) {
        // The operator concludes "no wreck here" and is wrong.
        assertThat(result(reason, true, 100, true).isSuccess()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(names = {"LIMIT_TIME_REACHED", "NO_DRONE_LEFT", "ALL_DRONES_BACK",
        "CONFIGURATION_NOT_POSSIBLE"})
    void isSuccess_thresholdNotReached_isFalse(EndReason reason) {
        assertThat(result(reason, true, 50, false).isSuccess()).isFalse();
        assertThat(result(reason, false, 50, false).isSuccess()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.1, 100.1, Double.NaN})
    void constructor_impossibleCoverage_throwsIllegalArgumentException(double coveragePercent) {
        assertThatThrownBy(() -> result(EndReason.ALL_DRONES_BACK, false, coveragePercent,
                false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("coverage");
    }
}
