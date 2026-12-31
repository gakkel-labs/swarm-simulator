package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ObstacleTest {

    @Test
    void constructor_validArguments_buildsRecord() {
        var pos = new Vector3D(10, 20, 5);

        var obstacle = new Obstacle(pos, 3.5);

        assertThat(obstacle.position()).isEqualTo(pos);
        assertThat(obstacle.radius()).isEqualTo(3.5);
    }

    @Test
    void constructor_nullPosition_throwsNullPointerException() {
        assertThatThrownBy(() -> new Obstacle(null, 1.0)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void constructor_zeroRadius_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new Obstacle(Vector3D.ZERO, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void constructor_negativeRadius_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new Obstacle(Vector3D.ZERO, -1.5))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
