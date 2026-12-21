package fr.gakkel.swarmsimulator.swarmserver.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import org.junit.jupiter.api.Test;

class CoverageMapTest {

    @Test
    void percentAt_givesTheBlockOfTheColumnAndRow() {
        CoverageMap map = new CoverageMap(2, 2, List.of(10.0, 20.0, 30.0, 40.0));

        assertThat(map.percentAt(1, 0)).isEqualTo(20.0);
        assertThat(map.percentAt(0, 1)).isEqualTo(30.0);
    }

    @Test
    void mean_ofSeveralMaps_isTheMeanOfEachBlock() {
        CoverageMap first = new CoverageMap(2, 1, List.of(10.0, 100.0));
        CoverageMap second = new CoverageMap(2, 1, List.of(30.0, 50.0));

        CoverageMap mean = CoverageMap.mean(List.of(first, second));

        assertThat(mean.percents()).containsExactly(20.0, 75.0);
    }

    @Test
    void minus_givesTheDropOfEachBlock() {
        CoverageMap before = new CoverageMap(2, 1, List.of(90.0, 80.0));
        CoverageMap after = new CoverageMap(2, 1, List.of(90.0, 50.0));

        assertThat(before.minus(after).percents()).containsExactly(0.0, 30.0);
    }

    @Test
    void meanPercent_isTheMeanOfTheBlocks() {
        assertThat(new CoverageMap(2, 1, List.of(10.0, 30.0)).meanPercent())
                .isCloseTo(20.0, within(1e-9));
    }

    @Test
    void mean_mapsOfOtherSizes_isRefused() {
        CoverageMap twoBlocks = new CoverageMap(2, 1, List.of(10.0, 100.0));
        CoverageMap oneBlock = new CoverageMap(1, 1, List.of(10.0));

        assertThatThrownBy(() -> CoverageMap.mean(List.of(twoBlocks, oneBlock)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void newMap_wrongNumberOfBlocks_isRefused() {
        assertThatThrownBy(() -> new CoverageMap(2, 2, List.of(10.0)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
