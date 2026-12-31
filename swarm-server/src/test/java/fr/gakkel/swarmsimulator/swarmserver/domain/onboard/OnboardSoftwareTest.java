package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import static org.assertj.core.api.Assertions.assertThat;

import fr.gakkel.swarmsimulator.swarmserver.domain.Motion;
import fr.gakkel.swarmsimulator.swarmserver.domain.MovementLimits;
import fr.gakkel.swarmsimulator.swarmserver.domain.PlannedDrone;
import fr.gakkel.swarmsimulator.swarmserver.domain.RecoverySlot;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class OnboardSoftwareTest {

    private static final DroneKnowledge KNOWLEDGE = new DroneKnowledge(
            TestIdentities.of(0, 1, new MovementLimits(1.5, 10, 1, 1.5, 15, 6000)),
            new Motion(new Vector3D(50, -50, 25), Vector3D.ZERO), List.of(),
            new SearchArea(100, 50), 100, List.of(), Optional.empty(), 0, List.of());

    private final OnboardSoftware software =
            new OnboardSoftware(knowledge -> knowledge.estimatedPosition().scale(2),
                    (drone, depthMeters, nowSeconds, stepSeconds) -> nowSeconds > 100);

    @Test
    void steer_followsTheSearchPattern() {
        assertThat(software.steer(KNOWLEDGE)).isEqualTo(new Vector3D(100, -100, 50));
    }

    @Test
    void messageOf_patternThatSendsNothing_isEmpty() {
        assertThat(software.messageOf(KNOWLEDGE.identity())).isEmpty();
    }

    @Test
    void mustAscendNow_followsTheAscentDecision() {
        PlannedDrone plan = new PlannedDrone(0, TestDrones.scoringDetectionDrone(), 120,
                new RecoverySlot(0, 10_000), 985);

        assertThat(software.mustAscendNow(plan, 985, 100, 1.0)).isFalse();
        assertThat(software.mustAscendNow(plan, 985, 101, 1.0)).isTrue();
    }

    @Test
    void reportsContact_echo_isTrue() {
        assertThat(software.reportsContact(SensorMeasure.ECHO)).isTrue();
    }

    @Test
    void reportsContact_noEcho_isFalse() {
        assertThat(software.reportsContact(SensorMeasure.NO_ECHO)).isFalse();
    }
}
