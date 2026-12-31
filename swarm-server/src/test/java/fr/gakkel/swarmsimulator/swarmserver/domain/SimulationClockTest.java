package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class SimulationClockTest {

    @Test
    void newClock_startsAtZeroSeconds() {
        SimulationClock clock = new SimulationClock();

        assertThat(clock.elapsedSeconds()).isEqualTo(0.0);
    }

    @Test
    void advance_addsTheStepDurationToTheElapsedTime() {
        SimulationClock clock = new SimulationClock();

        clock.advance(0.5);
        clock.advance(0.25);

        assertThat(clock.elapsedSeconds()).isEqualTo(0.75);
    }

    @Test
    void advance_thirtyStepsOfOneThirtieth_makeOneSecond() {
        SimulationClock clock = new SimulationClock();

        for (int step = 0; step < 30; step++) {
            clock.advance(1.0 / 30);
        }

        assertThat(clock.elapsedSeconds()).isCloseTo(1.0, within(1e-9));
    }

    @Test
    void advance_zeroDuration_throwsIllegalArgumentException() {
        SimulationClock clock = new SimulationClock();

        assertThatThrownBy(() -> clock.advance(0.0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void advance_negativeDuration_throwsIllegalArgumentException() {
        SimulationClock clock = new SimulationClock();

        assertThatThrownBy(() -> clock.advance(-0.1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void advance_notANumber_throwsIllegalArgumentException() {
        SimulationClock clock = new SimulationClock();

        assertThatThrownBy(() -> clock.advance(Double.NaN))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
