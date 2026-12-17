package fr.gakkel.swarmsimulator.swarmserver.config;

import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OptimizerSettingsTest {

    /** The mission of a scoring and its drone carrier: no fleet, the optimizer builds them. */
    private static Map<String, String> requiredKeys() {
        Map<String, String> keys = new HashMap<>();
        keys.put("SWARM_SCORING_SEARCH_AREA_WIDTH", "4000");
        keys.put("SWARM_SCORING_SEARCH_AREA_LENGTH", "4000");
        keys.put("SWARM_SCORING_SEABED_DEPTH", "1000");
        keys.put("SWARM_SCORING_DRONE_CARRIER", "swarm-carrier");
        keys.put("SWARM_SCORING_DROP_POINT", "2000,2000");
        keys.put("SWARM_SCORING_LIMIT_TIME_HOURS", "12");
        return keys;
    }

    private static OptimizerSettings load(Map<String, String> env) {
        return OptimizerSettings.load(env, new Properties());
    }

    @Test
    void requiredKeys_giveTheMissionOfTheScoring() {
        Map<String, String> scoringKeys = requiredKeys();
        scoringKeys.put("SWARM_SCORING_FLEET", "side-scan-drone:10");

        OptimizerSettings settings = load(requiredKeys());

        assertThat(settings.mission())
                .isEqualTo(ScoringSettings.load(scoringKeys, new Properties()).mission());
        assertThat(settings.droneCarrierModel()).isEqualTo("swarm-carrier");
    }

    @Test
    void defaults_fourDroneCountsA80PercentThresholdAnd300Simulations() {
        OptimizerSettings settings = load(requiredKeys());

        assertThat(settings.droneCounts()).containsExactly(5, 10, 15, 20);
        assertThat(settings.successThresholdPercent()).isEqualTo(80.0);
        assertThat(settings.simulationCount()).isEqualTo(300);
        assertThat(settings.seed()).isEqualTo(42L);
    }

    @Test
    void load_droneCountsAndThresholdSet_areRead() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_OPTIMIZER_DRONE_COUNTS", "4, 8");
        env.put("SWARM_OPTIMIZER_SUCCESS_THRESHOLD_PERCENT", "90");

        OptimizerSettings settings = load(env);

        assertThat(settings.droneCounts()).containsExactly(4, 8);
        assertThat(settings.successThresholdPercent()).isEqualTo(90.0);
    }

    @Test
    void searchPatterns_default_areBoidsAndTheLawnmower() {
        assertThat(load(requiredKeys()).searchPatterns())
                .containsExactly(SearchPatternName.BOIDS, SearchPatternName.LAWNMOWER);
    }

    @Test
    void load_searchPatternsSet_areRead() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_OPTIMIZER_SEARCH_PATTERNS", " lawnmower ");

        assertThat(load(env).searchPatterns()).containsExactly(SearchPatternName.LAWNMOWER);
    }

    @Test
    void load_spreadLawnmowerSet_isRead() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_OPTIMIZER_SEARCH_PATTERNS", "lawnmower,lawnmower-spread");

        assertThat(load(env).searchPatterns()).containsExactly(SearchPatternName.LAWNMOWER,
                SearchPatternName.LAWNMOWER_SPREAD);
    }

    @Test
    void load_antColonySet_isRead() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_OPTIMIZER_SEARCH_PATTERNS", "lawnmower,ant-colony");

        assertThat(load(env).searchPatterns()).containsExactly(SearchPatternName.LAWNMOWER,
                SearchPatternName.ANT_COLONY);
    }

    @Test
    void load_antColonyBoidsAndItsMarkWeight_areRead() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_OPTIMIZER_SEARCH_PATTERNS", "ant-colony,ant-colony-boids");
        env.put("SWARM_ANT_COLONY_BOIDS_MARK_WEIGHT", "0.5");

        OptimizerSettings settings = load(env);

        assertThat(settings.searchPatterns()).containsExactly(SearchPatternName.ANT_COLONY,
                SearchPatternName.ANT_COLONY_BOIDS);
        assertThat(settings.markWeight()).isEqualTo(0.5);
    }

    @Test
    void load_badMarkWeightWithoutTheAntColonyBoids_isNotRead() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_ANT_COLONY_BOIDS_MARK_WEIGHT", "-1");

        assertThat(load(env).markWeight())
                .isEqualTo(SearchPatternSettings.AntColonyBoids.DEFAULT_MARK_WEIGHT);
    }

    @Test
    void load_halfLife_isRead() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_OPTIMIZER_SEARCH_PATTERNS", "ant-colony");
        env.put("SWARM_ANT_COLONY_MARK_HALF_LIFE_HOURS", "1.5");

        assertThat(load(env).markHalfLife()).contains(Duration.ofMinutes(90));
    }

    @Test
    void load_noMarkWeight_takesTheDefault() {
        assertThat(load(requiredKeys()).markWeight())
                .isEqualTo(SearchPatternSettings.AntColonyBoids.DEFAULT_MARK_WEIGHT);
    }

    @Test
    void load_lineSpacingsWithTheSpreadLawnmowerOnly_areRead() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_OPTIMIZER_SEARCH_PATTERNS", "lawnmower-spread");
        env.put("SWARM_OPTIMIZER_LINE_SPACINGS", "side-scan-drone=35");

        assertThat(load(env).lineSpacingsByModel()).containsKey("side-scan-drone");
    }

    @Test
    void load_unknownSearchPattern_throwsNamingTheKey() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_OPTIMIZER_SEARCH_PATTERNS", "boids,spiral");

        assertThatThrownBy(() -> load(env))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SWARM_OPTIMIZER_SEARCH_PATTERNS")
                .hasMessageContaining("spiral");
    }

    @Test
    void lineSpacings_default_isEmpty() {
        assertThat(load(requiredKeys()).lineSpacingsByModel()).isEmpty();
    }

    @Test
    void load_lineSpacingsSet_givesTheSpacingsOfEachModel() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_OPTIMIZER_LINE_SPACINGS",
                "side-scan-drone=35,85;35;40,70 | hovering-drone=100");

        assertThat(load(env).lineSpacingsByModel()).isEqualTo(Map.of(
                "side-scan-drone", List.of(new LineSpacing(35, 85), LineSpacing.regular(35),
                        new LineSpacing(40, 70)),
                "hovering-drone", List.of(LineSpacing.regular(100))));
    }

    @Test
    void load_lineSpacingWithoutModel_throwsNamingTheKey() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_OPTIMIZER_LINE_SPACINGS", "35,85");

        assertThatThrownBy(() -> load(env))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SWARM_OPTIMIZER_LINE_SPACINGS")
                .hasMessageContaining("model=");
    }

    @Test
    void load_badLineSpacing_throwsNamingTheKey() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_OPTIMIZER_LINE_SPACINGS", "side-scan-drone=85,35");

        assertThatThrownBy(() -> load(env))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SWARM_OPTIMIZER_LINE_SPACINGS");
    }

    @Test
    void load_sameModelTwice_throwsNamingTheModel() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_OPTIMIZER_LINE_SPACINGS", "side-scan-drone=35 | side-scan-drone=40");

        assertThatThrownBy(() -> load(env))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("'side-scan-drone'");
    }

    @Test
    void load_lineSpacingsWithoutTheLawnmower_throwsNamingBothKeys() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_OPTIMIZER_SEARCH_PATTERNS", "boids");
        env.put("SWARM_OPTIMIZER_LINE_SPACINGS", "side-scan-drone=35");

        assertThatThrownBy(() -> load(env))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SWARM_OPTIMIZER_LINE_SPACINGS")
                .hasMessageContaining("SWARM_OPTIMIZER_SEARCH_PATTERNS");
    }

    @Test
    void load_droneCountNotANumber_throwsNamingTheKey() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_OPTIMIZER_DRONE_COUNTS", "5,ten");

        assertThatThrownBy(() -> load(env))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SWARM_OPTIMIZER_DRONE_COUNTS");
    }

    @Test
    void load_sameDroneCountTwice_throwsNamingTheKey() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_OPTIMIZER_DRONE_COUNTS", "10,10,20");

        assertThatThrownBy(() -> load(env))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SWARM_OPTIMIZER_DRONE_COUNTS")
                .hasMessageContaining("twice");
    }

    @Test
    void load_thresholdAbove100_throwsNamingTheKey() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_OPTIMIZER_SUCCESS_THRESHOLD_PERCENT", "120");

        assertThatThrownBy(() -> load(env))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SWARM_OPTIMIZER_SUCCESS_THRESHOLD_PERCENT");
    }
}
