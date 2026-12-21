package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class SearchSensorTest {

    private static final DetectionCurve ADR_CURVE = new DetectionCurve(0.9, 35.0);

    @Test
    void maxRangeMeters_sideScanSonar_returnsRangeOfOneSide() {
        SearchSensor sonar = new SearchSensor.SideScanSonar(50.0, 15.0, ADR_CURVE, 0.5);

        double range = sonar.maxRangeMeters();

        assertThat(range).isEqualTo(50.0);
    }

    @Test
    void swathWidthMeters_sideScanSonar_isBothSidesWithTheGapUnderTheDrone() {
        SearchSensor sonar = new SearchSensor.SideScanSonar(50.0, 15.0, ADR_CURVE, 0.5);

        double width = sonar.swathWidthMeters();

        assertThat(width).isEqualTo(100.0);
    }

    @Test
    void swathWidthMeters_forwardImagingSonar_isTheWidthOfTheFanAtItsRange() {
        SearchSensor sonar = new SearchSensor.ForwardImagingSonar(120.0, 130.0,
                new DetectionCurve(0.9, 60.0), 0.5);

        double width = sonar.swathWidthMeters();

        // 2 x 120 x sin(65 degrees)
        assertThat(width).isCloseTo(217.5, within(0.1));
    }

    @Test
    void swathWidthMeters_forwardImagingSonarWiderThanAHalfTurn_isTwiceItsRange() {
        SearchSensor sonar = new SearchSensor.ForwardImagingSonar(120.0, 360.0,
                new DetectionCurve(0.9, 60.0), 0.5);

        double width = sonar.swathWidthMeters();

        assertThat(width).isEqualTo(240.0);
    }

    @Test
    void sideScanSonar_negativeRange_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new SearchSensor.SideScanSonar(-50.0, 15.0, ADR_CURVE, 0.5))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("rangePerSideMeters");
    }

    @Test
    void sideScanSonar_nadirWiderThanRange_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new SearchSensor.SideScanSonar(50.0, 60.0, ADR_CURVE, 0.5))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("nadirHalfWidthMeters");
    }

    @Test
    void sideScanSonar_negativeNadir_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new SearchSensor.SideScanSonar(50.0, -1.0, ADR_CURVE, 0.5))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("nadirHalfWidthMeters");
    }

    @Test
    void sideScanSonar_fullProbabilityBeyondRange_throwsIllegalArgumentException() {
        DetectionCurve tooFar = new DetectionCurve(0.9, 70.0);

        assertThatThrownBy(() -> new SearchSensor.SideScanSonar(50.0, 15.0, tooFar, 0.5))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("fullProbabilityUntilMeters");
    }

    @Test
    void sideScanSonar_fullProbabilityInsideNadir_throwsIllegalArgumentException() {
        DetectionCurve insideNadir = new DetectionCurve(0.9, 10.0);

        assertThatThrownBy(() -> new SearchSensor.SideScanSonar(50.0, 15.0, insideNadir, 0.5))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("fullProbabilityUntilMeters");
    }

    @Test
    void sideScanSonar_negativeFalseContacts_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new SearchSensor.SideScanSonar(50.0, 15.0, ADR_CURVE, -0.5))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("falseContactsPerSquareKilometer");
    }

    @Test
    void sideScanSonar_noCurve_throwsNullPointerException() {
        assertThatThrownBy(() -> new SearchSensor.SideScanSonar(50.0, 15.0, null, 0.5))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void detectionCurve_probabilityAboveOne_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new DetectionCurve(1.2, 35.0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("detectionProbability");
    }

    @Test
    void detectionCurve_nanProbability_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new DetectionCurve(Double.NaN, 35.0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("detectionProbability");
    }

    @Test
    void detectionCurve_zeroProbability_throwsIllegalArgumentException() {
        // A sensor that never detects anything is a mistake in the catalog, not a sensor.
        assertThatThrownBy(() -> new DetectionCurve(0.0, 35.0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("detectionProbability");
    }

    @Nested
    class ForwardImagingSonar {

        // Oculus M750d: 130 degrees wide, up to 120 m (#196).
        private static final DetectionCurve CURVE = new DetectionCurve(0.9, 60.0);

        @Test
        void maxRangeMeters_forwardImagingSonar_returnsItsRange() {
            SearchSensor sonar = new SearchSensor.ForwardImagingSonar(120.0, 130.0, CURVE, 0.5);

            double range = sonar.maxRangeMeters();

            assertThat(range).isEqualTo(120.0);
        }

        @Test
        void forwardImagingSonar_zeroRange_throwsIllegalArgumentException() {
            assertThatThrownBy(() -> new SearchSensor.ForwardImagingSonar(0.0, 130.0, CURVE, 0.5))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("rangeMeters");
        }

        @Test
        void forwardImagingSonar_zeroFieldOfView_throwsIllegalArgumentException() {
            assertThatThrownBy(() -> new SearchSensor.ForwardImagingSonar(120.0, 0.0, CURVE, 0.5))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("fieldOfViewDegrees");
        }

        @Test
        void forwardImagingSonar_fieldOfViewAboveAFullTurn_throwsIllegalArgumentException() {
            assertThatThrownBy(
                    () -> new SearchSensor.ForwardImagingSonar(120.0, 400.0, CURVE, 0.5))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("fieldOfViewDegrees");
        }

        @Test
        void forwardImagingSonar_fullProbabilityBeyondRange_throwsIllegalArgumentException() {
            DetectionCurve tooFar = new DetectionCurve(0.9, 150.0);

            assertThatThrownBy(
                    () -> new SearchSensor.ForwardImagingSonar(120.0, 130.0, tooFar, 0.5))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("fullProbabilityUntilMeters");
        }

        @Test
        void forwardImagingSonar_negativeFalseContacts_throwsIllegalArgumentException() {
            assertThatThrownBy(
                    () -> new SearchSensor.ForwardImagingSonar(120.0, 130.0, CURVE, -0.5))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("falseContactsPerSquareKilometer");
        }

        @Test
        void forwardImagingSonar_noCurve_throwsNullPointerException() {
            assertThatThrownBy(() -> new SearchSensor.ForwardImagingSonar(120.0, 130.0, null, 0.5))
                    .isInstanceOf(NullPointerException.class);
        }
    }
}
