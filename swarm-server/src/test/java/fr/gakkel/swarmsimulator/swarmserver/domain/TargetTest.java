package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TargetTest {

    @Test
    void constructor_storesPosition() {
        Vector3D position = new Vector3D(10, -20, 5);

        Target target = new Target(position, new SimulationClock());

        assertThat(target.position()).isEqualTo(position);
    }

    @Test
    void constructor_nullPosition_throwsNullPointerException() {
        assertThatThrownBy(() -> new Target(null, new SimulationClock()))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void isFound_initiallyFalse() {
        Target target = new Target(new Vector3D(0, 0, 0), new SimulationClock());

        assertThat(target.isFound()).isFalse();
    }

    @Test
    void markFound_setsFoundTrueAndStoresAgentId() {
        Target target = new Target(new Vector3D(0, 0, 0), new SimulationClock());

        target.markFound("agent-42");

        assertThat(target.isFound()).isTrue();
        assertThat(target.foundByAgentId()).isEqualTo("agent-42");
    }

    @Test
    void markFound_idempotent_secondCallIgnored() {
        Target target = new Target(new Vector3D(0, 0, 0), new SimulationClock());
        target.markFound("agent-first");
        target.markFound("agent-second");

        assertThat(target.foundByAgentId()).isEqualTo("agent-first");
    }

    @Test
    void constructor_nullClock_throwsNullPointerException() {
        assertThatThrownBy(() -> new Target(new Vector3D(0, 0, 0), null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void elapsedSeconds_countsSimulationTimeSinceTheTargetWasPlaced() {
        SimulationClock clock = new SimulationClock();
        clock.advance(2.0);
        Target target = new Target(new Vector3D(0, 0, 0), clock);

        clock.advance(3.0);

        assertThat(target.elapsedSeconds()).isEqualTo(3.0);
    }

    @Test
    void markFound_recordsTheSimulationTimeOfTheDiscovery() {
        SimulationClock clock = new SimulationClock();
        clock.advance(1.0);
        Target target = new Target(new Vector3D(0, 0, 0), clock);
        clock.advance(4.5);

        target.markFound("agent-42");
        clock.advance(10.0);

        assertThat(target.foundAtElapsedS()).isEqualTo(4.5);
    }
}
