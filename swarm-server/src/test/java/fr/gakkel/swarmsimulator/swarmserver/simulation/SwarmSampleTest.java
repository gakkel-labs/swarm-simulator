package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class SwarmSampleTest {

    @Test
    void of_dronesInALine_givesTheMeanDistanceToTheClosestNeighbour() {
        // Arrange: 0, 10 and 30 m along east. Closest neighbours: 10, 10 and 20 m.
        List<Vector3D> positions = List.of(new Vector3D(0, -50, 0), new Vector3D(10, -50, 0),
                new Vector3D(30, -50, 0));

        // Act
        SwarmSample sample = SwarmSample.of(positions);

        // Assert
        assertThat(sample.droneCount()).isEqualTo(3);
        assertThat(sample.meanNeighbourDistanceMeters().getAsDouble())
                .isCloseTo(40.0 / 3, within(1e-9));
    }

    @Test
    void of_twoDrones_givesTheSpreadAroundTheCentreOfTheSwarm() {
        // Arrange: 20 m apart, each 10 m from the centre.
        List<Vector3D> positions = List.of(new Vector3D(0, -50, 0), new Vector3D(0, -50, 20));

        // Act
        SwarmSample sample = SwarmSample.of(positions);

        // Assert
        assertThat(sample.spreadMeters().getAsDouble()).isCloseTo(10.0, within(1e-9));
    }

    @Test
    void of_oneDrone_hasNoNeighbourAndNoSpread() {
        // Act
        SwarmSample sample = SwarmSample.of(List.of(new Vector3D(5, -50, 5)));

        // Assert
        assertThat(sample.meanNeighbourDistanceMeters()).isEmpty();
        assertThat(sample.spreadMeters().getAsDouble()).isZero();
    }

    @Test
    void of_noDrone_isEmpty() {
        // Act
        SwarmSample sample = SwarmSample.of(List.of());

        // Assert
        assertThat(sample.droneCount()).isZero();
        assertThat(sample.meanNeighbourDistanceMeters()).isEmpty();
        assertThat(sample.spreadMeters()).isEmpty();
    }
}
