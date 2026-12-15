package fr.gakkel.swarmsimulator.swarmserver.config;

import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCatalog;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import org.junit.jupiter.api.Test;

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
    void load_droneCountNotANumber_throwsNamingTheKey() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_OPTIMIZER_DRONE_COUNTS", "5,ten");

        assertThatThrownBy(() -> load(env))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SWARM_OPTIMIZER_DRONE_COUNTS");
    }

    @Test
    void load_thresholdAbove100_throwsNamingTheKey() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_OPTIMIZER_SUCCESS_THRESHOLD_PERCENT", "120");

        assertThatThrownBy(() -> load(env))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SWARM_OPTIMIZER_SUCCESS_THRESHOLD_PERCENT");
    }

    @Test
    void fleetsToTry_buildsTheFleetsFromTheCatalogWithItsDroneCarrier() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_OPTIMIZER_DRONE_COUNTS", "5");
        DroneCatalog catalog = JsonDroneCatalogRepository
                .fromLocation(Settings.DEFAULT_DRONE_CATALOG).load();

        List<FleetConfiguration> fleets = load(env).fleetsToTry(catalog).fleets();

        // side-scan-drone: Boids and two lawnmowers; hovering-drone: Boids and one lawnmower.
        assertThat(fleets).hasSize(5).allSatisfy(fleet -> {
            assertThat(fleet.droneCount()).isEqualTo(5);
            assertThat(fleet.droneCarrier()).contains(catalog.droneCarrier("swarm-carrier"));
        });
    }
}
