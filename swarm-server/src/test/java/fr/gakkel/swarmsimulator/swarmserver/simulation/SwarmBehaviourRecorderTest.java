package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Agent;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class SwarmBehaviourRecorderTest {

    private static final double SAFE_DISTANCE_METERS = 10.0;

    /** Two side-scan drones of the scoring, at 1.5 m/s. */
    private static List<Agent> twoDronesApart(double distanceMeters) {
        return List.of(droneAt(new Vector3D(0, -50, 0)),
                droneAt(new Vector3D(distanceMeters, -50, 0)));
    }

    private static Agent droneAt(Vector3D position) {
        return TestDrones.droneAt(TestDrones.scoringDetectionDrone(), position);
    }

    @Test
    void observe_beforeTheFirstSampleInterval_takesNoSample() {
        // Arrange
        SwarmBehaviourRecorder recorder = new SwarmBehaviourRecorder(SAFE_DISTANCE_METERS);

        // Act
        recorder.observe(SwarmBehaviourRecorder.MAX_SAMPLE_INTERVAL_SECONDS / 2, twoDronesApart(5));

        // Assert
        SwarmBehaviour behaviour = recorder.behaviour(0);
        assertThat(behaviour.droneHours()).isZero();
        assertThat(behaviour.nearCollisions()).isZero();
        assertThat(behaviour.meanNeighbourDistanceMeters()).isEmpty();
    }

    @Test
    void observe_twoDronesCloseForOneHour_givesOneNearCollisionPerTwoDroneHours() {
        // Arrange
        SwarmBehaviourRecorder recorder = new SwarmBehaviourRecorder(SAFE_DISTANCE_METERS);
        List<Agent> drones = twoDronesApart(5);

        // Act: a step of 1 s, as fast as the sampling allows.
        for (int second = 1; second <= 3600; second++) {
            recorder.observe(second, drones);
        }

        // Assert
        SwarmBehaviour behaviour = recorder.behaviour(0);
        assertThat(behaviour.droneHours()).isCloseTo(2.0, within(1e-9));
        assertThat(behaviour.nearCollisions()).isEqualTo(1);
        assertThat(behaviour.nearCollisionsPerDroneHour().getAsDouble())
                .isCloseTo(0.5, within(1e-9));
    }

    @Test
    void observe_shortSafeDistance_samplesOftenEnoughNotToMissANearCollision() {
        // Arrange: at 1.5 m/s, two drones head on close 3 m each second. Under 1.5 m of safe
        // distance, a sample every 2 s could jump over them: one every 0.5 s cannot.
        SwarmBehaviourRecorder recorder = new SwarmBehaviourRecorder(1.5);

        // Act
        recorder.observe(0.5, twoDronesApart(1));

        // Assert
        assertThat(recorder.behaviour(0).nearCollisions()).isEqualTo(1);
    }

    @Test
    void observe_twoSamples_givesTheMeanOfTheSamples() {
        // Arrange
        SwarmBehaviourRecorder recorder = new SwarmBehaviourRecorder(SAFE_DISTANCE_METERS);

        // Act: 10 m apart, then 30 m apart.
        recorder.observe(SwarmBehaviourRecorder.MAX_SAMPLE_INTERVAL_SECONDS, twoDronesApart(10));
        recorder.observe(2 * SwarmBehaviourRecorder.MAX_SAMPLE_INTERVAL_SECONDS, twoDronesApart(30));

        // Assert
        SwarmBehaviour behaviour = recorder.behaviour(0);
        assertThat(behaviour.meanNeighbourDistanceMeters().getAsDouble())
                .isCloseTo(20.0, within(1e-9));
        assertThat(behaviour.meanSpreadMeters().getAsDouble()).isCloseTo(10.0, within(1e-9));
    }

    @Test
    void observe_oneDroneLeft_isNoSwarm() {
        // Arrange
        SwarmBehaviourRecorder recorder = new SwarmBehaviourRecorder(SAFE_DISTANCE_METERS);

        // Act
        recorder.observe(SwarmBehaviourRecorder.MAX_SAMPLE_INTERVAL_SECONDS,
                List.of(droneAt(new Vector3D(0, -50, 0))));

        // Assert: its hours count, but one drone has no neighbour and no spread.
        SwarmBehaviour behaviour = recorder.behaviour(0);
        assertThat(behaviour.droneHours()).isPositive();
        assertThat(behaviour.meanNeighbourDistanceMeters()).isEmpty();
        assertThat(behaviour.meanSpreadMeters()).isEmpty();
    }

    @Test
    void behaviour_noDroneEverCounted_hasNoNearCollisionRate() {
        // Arrange
        SwarmBehaviourRecorder recorder = new SwarmBehaviourRecorder(SAFE_DISTANCE_METERS);

        // Act
        recorder.observe(SwarmBehaviourRecorder.MAX_SAMPLE_INTERVAL_SECONDS, List.of());

        // Assert
        assertThat(recorder.behaviour(0).nearCollisionsPerDroneHour()).isEmpty();
    }
}
