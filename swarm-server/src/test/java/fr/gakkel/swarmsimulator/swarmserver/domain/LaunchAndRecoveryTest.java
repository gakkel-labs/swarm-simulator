package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LaunchAndRecoveryTest {

    @Test
    void constructor_adr14Values_keepsThem() {
        LaunchAndRecovery times =
                new LaunchAndRecovery(Duration.ofSeconds(120), Duration.ofMinutes(20));

        assertThat(times.launchTime()).isEqualTo(Duration.ofSeconds(120));
        assertThat(times.recoveryTime()).isEqualTo(Duration.ofMinutes(20));
    }

    @Test
    void equals_sameTimes_returnsTrue() {
        // A value object: two launch and recovery times with the same values are the same.
        assertThat(new LaunchAndRecovery(Duration.ofSeconds(120), Duration.ofMinutes(20)))
                .isEqualTo(new LaunchAndRecovery(Duration.ofSeconds(120), Duration.ofMinutes(20)));
    }

    @Test
    void constructor_zeroLaunchTime_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new LaunchAndRecovery(Duration.ZERO, Duration.ofMinutes(20)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("launch time");
    }

    @Test
    void constructor_negativeRecoveryTime_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new LaunchAndRecovery(Duration.ofSeconds(120),
                Duration.ofMinutes(-20)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("recovery time");
    }

    @Test
    void constructor_noLaunchTime_throwsNullPointerException() {
        assertThatThrownBy(() -> new LaunchAndRecovery(null, Duration.ofMinutes(20)))
                .isInstanceOf(NullPointerException.class);
    }
}
