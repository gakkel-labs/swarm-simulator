package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SearchPatternsToTryTest {

    @Test
    void create_antColonyOnly_isEnough() {
        SearchPatternsToTry patterns =
                new SearchPatternsToTry(Optional.empty(), false, Map.of(), false, true);

        assertThat(patterns.antColony()).isTrue();
    }

    @Test
    void create_noPattern_throwsIllegalArgumentException() {
        assertThatThrownBy(() ->
                new SearchPatternsToTry(Optional.empty(), false, Map.of(), false, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at least one search pattern");
    }

    @Test
    void antColonyBoids_negativeMarkWeight_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new SearchPatternsToTry.AntColonyBoids(
                BoidsConfig.builder().build(), -1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("mark weight");
    }
}
