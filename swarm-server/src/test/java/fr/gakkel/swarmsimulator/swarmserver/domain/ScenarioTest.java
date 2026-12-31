package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScenarioTest {

    @Test
    void withWreckAt_keepsTheWreckPositionAndTheSeed() {
        Vector3D wreckPosition = new Vector3D(10, -20, 5);

        Scenario scenario = Scenario.withWreckAt(wreckPosition, 42L);

        assertThat(scenario.wreckPosition()).isEqualTo(Optional.of(wreckPosition));
        assertThat(scenario.seed()).isEqualTo(42L);
    }

    @Test
    void withoutWreck_hasNoWreckPosition() {
        Scenario scenario = Scenario.withoutWreck(7L);

        assertThat(scenario.wreckPosition()).isEmpty();
        assertThat(scenario.seed()).isEqualTo(7L);
    }

    @Test
    void sameWreckAndSameSeed_areTheSameScenario() {
        // A value object: no identity, two scenarios with the same values are equal.
        assertThat(Scenario.withWreckAt(new Vector3D(1, -2, 3), 5L))
                .isEqualTo(Scenario.withWreckAt(new Vector3D(1, -2, 3), 5L));
    }

    @Test
    void nullWreckPosition_throwsNullPointerException() {
        assertThatThrownBy(() -> new Scenario(null, 1L)).isInstanceOf(NullPointerException.class);
    }
}
