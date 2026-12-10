package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class DetectionCurveTest {

    // ADR-0011: 0.9 from the nadir edge (15 m) to 35 m, then down to 0 at 50 m.
    private static final DetectionCurve ADR_CURVE = new DetectionCurve(0.9, 35.0);
    private static final double NADIR_METERS = 15.0;
    private static final double RANGE_METERS = 50.0;

    @Nested
    class ChanceAt {

        @Test
        void chanceAt_beforeTheStart_isZero() {
            double chance = ADR_CURVE.chanceAt(10.0, NADIR_METERS, RANGE_METERS);

            assertThat(chance).isZero();
        }

        @Test
        void chanceAt_exactlyAtTheStart_isTheFullProbability() {
            double chance = ADR_CURVE.chanceAt(15.0, NADIR_METERS, RANGE_METERS);

            assertThat(chance).isEqualTo(0.9);
        }

        @Test
        void chanceAt_inTheFlatPart_isTheFullProbability() {
            double chance = ADR_CURVE.chanceAt(25.0, NADIR_METERS, RANGE_METERS);

            assertThat(chance).isEqualTo(0.9);
        }

        @Test
        void chanceAt_endOfTheFlatPart_isTheFullProbability() {
            double chance = ADR_CURVE.chanceAt(35.0, NADIR_METERS, RANGE_METERS);

            assertThat(chance).isEqualTo(0.9);
        }

        @Test
        void chanceAt_halfwayDownTheSlope_isHalfTheProbability() {
            double chance = ADR_CURVE.chanceAt(42.5, NADIR_METERS, RANGE_METERS);

            assertThat(chance).isCloseTo(0.45, within(1e-12));
        }

        @Test
        void chanceAt_exactlyAtTheRange_isZero() {
            double chance = ADR_CURVE.chanceAt(50.0, NADIR_METERS, RANGE_METERS);

            assertThat(chance).isZero();
        }

        @Test
        void chanceAt_beyondTheRange_isZero() {
            double chance = ADR_CURVE.chanceAt(80.0, NADIR_METERS, RANGE_METERS);

            assertThat(chance).isZero();
        }

        @Test
        void chanceAt_flatUntilTheRange_isFullUpToTheRange() {
            // The demo catalog: 1 from the drone to 10 m, with no slope.
            DetectionCurve flat = new DetectionCurve(1.0, 10.0);

            assertThat(flat.chanceAt(10.0, 0.0, 10.0)).isEqualTo(1.0);
            assertThat(flat.chanceAt(10.001, 0.0, 10.0)).isZero();
        }
    }
}
