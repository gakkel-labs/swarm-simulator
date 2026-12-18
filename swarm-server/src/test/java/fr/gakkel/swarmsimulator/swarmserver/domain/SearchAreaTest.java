package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class SearchAreaTest {

    @Test
    void equals_sameSizes_returnsTrue() {
        // A value object: two search areas of 7 x 7 km are the same search area.
        assertThat(new SearchArea(7000, 7000)).isEqualTo(new SearchArea(7000, 7000));
    }

    @Test
    void areaSquareKilometers_sevenBySevenKilometers_returnsFortyNine() {
        SearchArea searchArea = new SearchArea(7000, 7000);

        double area = searchArea.areaSquareKilometers();

        assertThat(area).isCloseTo(49.0, within(1e-9));
    }

    @Test
    void toString_wholeMeters_readsLikeTheOperatorWritesIt() {
        assertThat(new SearchArea(7000, 5000)).hasToString("7000 x 5000 m");
    }

    @Test
    void toString_largeSizes_neverUsesScientificNotation() {
        assertThat(new SearchArea(12_345_678.5, 1e20))
                .hasToString("12345678.5 x 100000000000000000000 m");
    }

    @Test
    void toString_partOfAMeter_keepsTheDecimals() {
        assertThat(new SearchArea(100.5, 50)).hasToString("100.5 x 50 m");
    }

    @Nested
    class Constructor {

        @ParameterizedTest
        @ValueSource(doubles = {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY})
        void badWidth_throwsIllegalArgumentException(double width) {
            assertThatThrownBy(() -> new SearchArea(width, 100))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("width");
        }

        @ParameterizedTest
        @ValueSource(doubles = {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY})
        void badLength_throwsIllegalArgumentException(double length) {
            assertThatThrownBy(() -> new SearchArea(100, length))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("length");
        }
    }

    /** The rule of one size, also used to name the field of the mission file in error (#161). */
    @Nested
    class SizeProblem {

        @Test
        void positiveSize_hasNoProblem() {
            assertThat(SearchArea.sizeProblem(7000)).isEmpty();
        }

        @Test
        void negativeSize_givesTheValueAndWhatIsExpected() {
            assertThat(SearchArea.sizeProblem(-7000))
                    .contains("-7000 is not valid, expected a length in metres above 0");
        }

        @Test
        void constructor_twoBadSizes_namesBothInOneError() {
            assertThatThrownBy(() -> new SearchArea(0, -5))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("width 0 is not valid")
                    .hasMessageContaining("length -5 is not valid");
        }
    }
}
