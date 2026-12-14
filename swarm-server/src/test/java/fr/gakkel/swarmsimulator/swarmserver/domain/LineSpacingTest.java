package fr.gakkel.swarmsimulator.swarmserver.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LineSpacingTest {

    private static SearchSensor sideScan(double range, double nadir, double fullUntil) {
        return new SearchSensor.SideScanSonar(range, nadir, new DetectionCurve(0.9, fullUntil), 0);
    }

    private static SearchSensor forwardSonar(double fieldOfViewDegrees) {
        return new SearchSensor.ForwardImagingSonar(120, fieldOfViewDegrees,
                new DetectionCurve(0.9, 60), 0);
    }

    @Test
    void forSensor_sideScanSonarOfTheCatalog_givesPairsOf35And85Meters() {
        LineSpacing spacing =
                LineSpacing.forSensor(TestDrones.scoringDetectionDrone().searchSensor());

        assertThat(spacing).isEqualTo(new LineSpacing(35, 85));
    }

    @Test
    void forSensor_fullChanceNearTheRange_keepsTheGapUnderTheOtherLineInSight() {
        // At 45 m, the beam of one line (15 to 50 m) would miss the far side of the other gap.
        assertThat(LineSpacing.forSensor(sideScan(50, 15, 45)))
                .isEqualTo(new LineSpacing(35, 95));
    }

    @Test
    void forSensor_fullChanceVeryShort_keepsTheLinesOfAPairOutOfEachOthersGap() {
        assertThat(LineSpacing.forSensor(sideScan(50, 15, 20)))
                .isEqualTo(new LineSpacing(30, 70));
    }

    @Test
    void forSensor_gapTooWideForAPair_givesRegularLines() {
        assertThat(LineSpacing.forSensor(sideScan(50, 20, 35))).isEqualTo(LineSpacing.regular(30));
    }

    @Test
    void forSensor_sideScanSonarWithNoGap_givesRegularLines() {
        assertThat(LineSpacing.forSensor(sideScan(50, 0, 35))).isEqualTo(LineSpacing.regular(85));
    }

    @Test
    void forSensor_forwardImagingSonar_givesRegularLinesAsWideAsItsFan() {
        LineSpacing spacing = LineSpacing.forSensor(forwardSonar(60));

        // Half the fan is 30 degrees: 60 m ahead at full chance is 30 m to each side.
        assertThat(spacing.withinPairMeters()).isCloseTo(60, within(1e-9));
        assertThat(spacing.betweenPairsMeters()).isEqualTo(spacing.withinPairMeters());
    }

    @Test
    void forSensor_forwardImagingSonarSeeingAllAround_neverGoesBeyondItsFullChance() {
        assertThat(LineSpacing.forSensor(forwardSonar(360))).isEqualTo(LineSpacing.regular(120));
    }

    @Test
    void create_pairsWiderThanTheSpaceBetweenThem_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new LineSpacing(85, 35))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("85.0").hasMessageContaining("35.0");
    }

    @ParameterizedTest
    @ValueSource(doubles = {0, -1, Double.NaN, Double.POSITIVE_INFINITY})
    void create_notAPositiveDistance_throwsIllegalArgumentException(double meters) {
        assertThatThrownBy(() -> new LineSpacing(meters, 85))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LineSpacing(35, meters))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
