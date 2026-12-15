package fr.gakkel.swarmsimulator.swarmserver.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class SeenBandTest {

    @Test
    void forSensor_sideScanSonar_skipsTheGapUnderTheDrone() {
        SearchSensor sonar = new SearchSensor.SideScanSonar(50, 15,
                new DetectionCurve(0.9, 35), 0);

        SeenBand band = SeenBand.forSensor(sonar);

        assertThat(band).isEqualTo(new SeenBand(15, 35));
    }

    @Test
    void forSensor_forwardImagingSonar_startsUnderTheDrone() {
        SearchSensor sonar = new SearchSensor.ForwardImagingSonar(120, 130,
                new DetectionCurve(0.9, 60), 0);

        SeenBand band = SeenBand.forSensor(sonar);

        assertThat(band.innerMeters()).isZero();
        assertThat(band.outerMeters())
                .isCloseTo(60 * Math.sin(Math.toRadians(65)), within(1e-9));
    }

    @Test
    void widthMeters_isTheDistanceFromInnerToOuter() {
        assertThat(new SeenBand(15, 35).widthMeters()).isEqualTo(20);
    }

    @Test
    void create_innerNotBeforeOuter_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new SeenBand(35, 35))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("inner");
    }

    @Test
    void create_negativeInner_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new SeenBand(-1, 35))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("inner");
    }

    @Test
    void closest_twoBands_keepsTheNarrowestPartSeenByBoth() {
        SeenBand closest = new SeenBand(15, 35).closest(new SeenBand(0, 54));

        assertThat(closest).isEqualTo(new SeenBand(15, 35));
    }
}
