package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class Vector3DTest {

    @Test
    void add_twoVectors_returnsSumComponentWise() {
        // Arrange
        var a = new Vector3D(1, 2, 3);
        var b = new Vector3D(4, 5, 6);

        // Act
        var result = a.add(b);

        // Assert
        assertThat(result).isEqualTo(new Vector3D(5, 7, 9));
    }

    @Test
    void subtract_twoVectors_returnsDifferenceComponentWise() {
        var a = new Vector3D(4, 5, 6);
        var b = new Vector3D(1, 2, 3);

        var result = a.subtract(b);

        assertThat(result).isEqualTo(new Vector3D(3, 3, 3));
    }

    @Test
    void scale_byFactor_returnsScaledVector() {
        var v = new Vector3D(1, 2, 3);

        var result = v.scale(2.0);

        assertThat(result).isEqualTo(new Vector3D(2, 4, 6));
    }

    @Test
    void magnitude_unitAlongX_returnsOne() {
        var v = new Vector3D(1, 0, 0);

        assertThat(v.magnitude()).isCloseTo(1.0, within(1e-9));
    }

    @Test
    void magnitude_pythagorean345_returnsFive() {
        var v = new Vector3D(3, 4, 0);

        assertThat(v.magnitude()).isCloseTo(5.0, within(1e-9));
    }

    @Test
    void normalize_nonZeroVector_resultHasMagnitudeOne() {
        var v = new Vector3D(3, 4, 0);

        var result = v.normalize();

        assertThat(result.magnitude()).isCloseTo(1.0, within(1e-9));
    }

    @Test
    void normalize_zeroVector_returnsZero() {
        var result = Vector3D.ZERO.normalize();

        assertThat(result).isEqualTo(Vector3D.ZERO);
    }

    @Test
    void distanceTo_samePoint_returnsZero() {
        var v = new Vector3D(1, 2, 3);

        assertThat(v.distanceTo(v)).isCloseTo(0.0, within(1e-9));
    }

    @Test
    void distanceTo_pythagorean345_returnsFive() {
        var a = new Vector3D(0, 0, 0);
        var b = new Vector3D(3, 4, 0);

        assertThat(a.distanceTo(b)).isCloseTo(5.0, within(1e-9));
    }

    @Test
    void dot_perpendicularVectors_returnsZero() {
        var a = new Vector3D(1, 0, 0);
        var b = new Vector3D(0, 1, 0);

        assertThat(a.dot(b)).isCloseTo(0.0, within(1e-9));
    }

    @Test
    void dot_parallelVectors_returnsProduct() {
        var a = new Vector3D(2, 0, 0);
        var b = new Vector3D(3, 0, 0);

        assertThat(a.dot(b)).isCloseTo(6.0, within(1e-9));
    }


    @Test
    void distanceSquaredTo_returnsTheSquareOfTheDistance() {
        var first = new Vector3D(1, 2, 3);
        var second = new Vector3D(4, 6, 3);

        assertThat(first.distanceSquaredTo(second)).isCloseTo(25.0, within(1e-9));
    }
}
