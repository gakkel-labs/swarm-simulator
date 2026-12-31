package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EndConditionsTest {

    @ParameterizedTest
    @ValueSource(doubles = {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY})
    void missionEnd_limitTimeNotPositiveAndFinite_throwsIllegalArgumentException(
            double limitTimeSeconds) {
        assertThatThrownBy(() -> new EndConditions.MissionEnd(limitTimeSeconds,
                CoverageGoals.DEFAULT))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
