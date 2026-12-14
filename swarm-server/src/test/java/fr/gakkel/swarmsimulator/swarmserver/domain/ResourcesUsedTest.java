package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResourcesUsedTest {

    @Test
    void equals_sameValues_areTheSameResources() {
        assertThat(new ResourcesUsed(10, 85.0)).isEqualTo(new ResourcesUsed(10, 85.0));
    }

    @ParameterizedTest
    @CsvSource({"-1, 0", "1, -0.5", "1, NaN", "1, Infinity"})
    void constructor_impossibleValue_throwsIllegalArgumentException(int dronesLaunched,
                                                                    double hoursInWater) {
        assertThatThrownBy(() -> new ResourcesUsed(dronesLaunched, hoursInWater))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
