package fr.gakkel.swarmsimulator.swarmserver.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import io.gakkel.swarm.contracts.v1.Vec3;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class CoordinateConversionsTest {

    private static final double FLOAT_TOLERANCE = 1e-4;

    @Test
    void serverToNed_pointUnderwater_mapsNorthEastDown() {
        // Arrange: 30 m east, 12 m below the surface, 40 m north
        Vector3D serverPosition = new Vector3D(30.0, -12.0, 40.0);

        // Act
        Vec3 nedPosition = CoordinateConversions.serverToNed(serverPosition);

        // Assert
        assertThat(nedPosition.getX()).as("NED North = server Z").isEqualTo(40.0f);
        assertThat(nedPosition.getY()).as("NED East = server X").isEqualTo(30.0f);
        assertThat(nedPosition.getZ()).as("NED Down = -server Y").isEqualTo(12.0f);
    }

    @Test
    void nedToServer_pointUnderwater_mapsEastUpNorth() {
        // Arrange: 40 m north, 30 m east, 12 m down
        Vec3 nedPosition = Vec3.newBuilder().setX(40.0f).setY(30.0f).setZ(12.0f).build();

        // Act
        Vector3D serverPosition = CoordinateConversions.nedToServer(nedPosition);

        // Assert
        assertThat(serverPosition).isEqualTo(new Vector3D(30.0, -12.0, 40.0));
    }

    @ParameterizedTest
    @MethodSource("representativeServerPoints")
    void nedToServer_afterServerToNed_returnsOriginalPoint(Vector3D serverPosition) {
        // Act
        Vector3D roundTripPosition =
                CoordinateConversions.nedToServer(CoordinateConversions.serverToNed(serverPosition));

        // Assert
        assertThat(roundTripPosition.x()).isCloseTo(serverPosition.x(), within(FLOAT_TOLERANCE));
        assertThat(roundTripPosition.y()).isCloseTo(serverPosition.y(), within(FLOAT_TOLERANCE));
        assertThat(roundTripPosition.z()).isCloseTo(serverPosition.z(), within(FLOAT_TOLERANCE));
    }

    static Stream<Vector3D> representativeServerPoints() {
        return Stream.of(
                new Vector3D(0.0, 0.0, 0.0), // origin, at the water surface
                new Vector3D(-25.5, -80.25, 13.75), // deep, south-west quadrant
                new Vector3D(100.0, 5.0, -60.0), // above the surface
                new Vector3D(1.125, -0.5, 999.0)); // far north, just below the surface
    }
}
