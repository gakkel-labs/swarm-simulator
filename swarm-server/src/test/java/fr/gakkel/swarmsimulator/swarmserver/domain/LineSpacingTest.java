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
    void seenTwice_sideScanSonarOfTheCatalog_givesRegularLinesAtTheRangeMinusHalfTheGap() {
        // 50 m of range, 15 m of blind gap on each side: lines every 35 m. Each line then sees
        // the gaps under its two neighbours, and every point of the seabed is seen twice (#227).
        LineSpacing spacing = LineSpacing
                .seenTwice(TestDrones.scoringDetectionDrone().searchSensor()).orElseThrow();

        assertThat(spacing).isEqualTo(LineSpacing.regular(35));
    }

    @Test
    void seenTwice_otherSideScanSonar_dependsOnItsRangeAndItsGap() {
        assertThat(LineSpacing.seenTwice(sideScan(80, 10, 50)))
                .contains(LineSpacing.regular(70));
        assertThat(LineSpacing.seenTwice(sideScan(50, 0, 35)))
                .contains(LineSpacing.regular(50));
    }

    @Test
    void seenTwice_sonarWhoseDefaultLinesAreAlreadyRegular_isEmpty() {
        // A blind gap of 2 x 20 m on a range of 50 m: forSensor already gives lines every 30 m.
        assertThat(LineSpacing.seenTwice(sideScan(50, 20, 35))).isEmpty();
    }

    @Test
    void seenTwice_forwardImagingSonar_isEmpty() {
        // Its default lines are already regular: there is no other spacing to try yet.
        assertThat(LineSpacing.seenTwice(forwardSonar(130))).isEmpty();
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
