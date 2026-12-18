package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NearCollisionCounterTest {

    private static final double SAFE_DISTANCE_METERS = 10.0;
    private static final UUID FIRST = new UUID(0, 1);
    private static final UUID SECOND = new UUID(0, 2);
    private static final UUID THIRD = new UUID(0, 3);

    private static Map<UUID, Vector3D> twoDronesApart(double distanceMeters) {
        return Map.of(FIRST, new Vector3D(0, -50, 0),
                SECOND, new Vector3D(distanceMeters, -50, 0));
    }

    @Test
    void record_twoDronesThatCrossOnce_countsOneNearCollision() {
        // Arrange
        NearCollisionCounter counter = new NearCollisionCounter(SAFE_DISTANCE_METERS);

        // Act: they come closer, cross, then go apart.
        counter.record(twoDronesApart(30));
        counter.record(twoDronesApart(6));
        counter.record(twoDronesApart(-6));
        counter.record(twoDronesApart(-30));

        // Assert
        assertThat(counter.count()).isEqualTo(1);
    }

    @Test
    void record_twoDronesThatStayClose_countsOnlyWhenTheyEnter() {
        // Arrange
        NearCollisionCounter counter = new NearCollisionCounter(SAFE_DISTANCE_METERS);

        // Act
        for (int sample = 0; sample < 5; sample++) {
            counter.record(twoDronesApart(5));
        }

        // Assert
        assertThat(counter.count()).isEqualTo(1);
    }

    @Test
    void record_twoDronesThatComeBack_countsTwoNearCollisions() {
        // Arrange
        NearCollisionCounter counter = new NearCollisionCounter(SAFE_DISTANCE_METERS);

        // Act
        counter.record(twoDronesApart(5));
        counter.record(twoDronesApart(20));
        counter.record(twoDronesApart(5));

        // Assert
        assertThat(counter.count()).isEqualTo(2);
    }

    @Test
    void record_exactlyAtTheSafeDistance_isNotANearCollision() {
        // Arrange
        NearCollisionCounter counter = new NearCollisionCounter(SAFE_DISTANCE_METERS);

        // Act
        counter.record(twoDronesApart(SAFE_DISTANCE_METERS));

        // Assert
        assertThat(counter.count()).isZero();
    }

    @Test
    void record_threeDronesTogether_countsEachPair() {
        // Arrange
        NearCollisionCounter counter = new NearCollisionCounter(SAFE_DISTANCE_METERS);

        // Act
        counter.record(Map.of(FIRST, new Vector3D(0, -50, 0), SECOND, new Vector3D(3, -50, 0),
                THIRD, new Vector3D(0, -50, 3)));

        // Assert
        assertThat(counter.count()).isEqualTo(3);
    }

    @Test
    void constructor_safeDistanceNotAbove0_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new NearCollisionCounter(0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new NearCollisionCounter(Double.NaN))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
