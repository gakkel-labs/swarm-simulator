package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DropPointTest {

    @Test
    void constructor_eastAndNorth_keepsThem() {
        DropPoint dropPoint = new DropPoint(3500, 2500);

        assertThat(dropPoint.eastMeters()).isEqualTo(3500);
        assertThat(dropPoint.northMeters()).isEqualTo(2500);
    }

    @Test
    void equals_samePosition_returnsTrue() {
        assertThat(new DropPoint(3500, 2500)).isEqualTo(new DropPoint(3500, 2500));
    }

    @Test
    void isIn_insideOrOnTheEdge_returnsTrue() {
        SearchArea searchArea = new SearchArea(7000, 5000);

        assertThat(new DropPoint(3500, 2500).isIn(searchArea)).isTrue();
        assertThat(new DropPoint(0, 0).isIn(searchArea)).isTrue();
        assertThat(new DropPoint(7000, 5000).isIn(searchArea)).isTrue();
    }

    @Test
    void isIn_outside_returnsFalse() {
        SearchArea searchArea = new SearchArea(7000, 5000);

        assertThat(new DropPoint(7001, 2500).isIn(searchArea)).isFalse();
        assertThat(new DropPoint(3500, -1).isIn(searchArea)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void constructor_notFiniteEast_throwsIllegalArgumentException(double east) {
        assertThatThrownBy(() -> new DropPoint(east, 2500))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("east");
    }

    @Test
    void constructor_notFiniteNorth_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new DropPoint(3500, Double.NaN))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("north");
    }

    @Test
    void toString_writesEastAndNorthPlainly() {
        assertThat(new DropPoint(3500, 2500.5)).hasToString("east 3500 m, north 2500.5 m");
    }
}
