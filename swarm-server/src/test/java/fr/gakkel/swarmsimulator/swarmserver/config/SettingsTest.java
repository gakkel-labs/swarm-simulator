package fr.gakkel.swarmsimulator.swarmserver.config;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCatalog;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneGroup;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.PredatorConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import fr.gakkel.swarmsimulator.swarmserver.domain.UnknownDroneModelException;
import fr.gakkel.swarmsimulator.swarmserver.simulation.DemoOptions;
import fr.gakkel.swarmsimulator.swarmserver.simulation.DiagnosticsConfig;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SettingsTest {

    private static Settings load(Map<String, String> env, Properties props) {
        return Settings.load(env, props);
    }

    private static Properties props(String... keyValues) {
        Properties p = new Properties();
        for (int i = 0; i < keyValues.length; i += 2) {
            p.setProperty(keyValues[i], keyValues[i + 1]);
        }
        return p;
    }

    @Test
    void defaults_reproduceHistoricalBehaviour() {
        Settings s = load(Map.of(), new Properties());

        assertThat(s.port()).isEqualTo(50051);
        assertThat(s.droneCount()).isEqualTo(20);
        assertThat(s.demoSearchArea()).isEqualTo(new SearchArea(100, 50));
        assertThat(s.demoSeabedDepthMeters()).isEqualTo(100);
        assertThat(s.seed()).isEqualTo(42L);
        assertThat(s.boids()).isEqualTo(BoidsConfig.builder().build());
        assertThat(s.diagnostics()).isEqualTo(DiagnosticsConfig.builder().build());
    }

    @Test
    void shippedPropertiesFile_givesTheBoidsWeightsOfTheLiveDemo() throws IOException {
        // The other tests build their own properties: this one reads the file inside the jar.
        Properties shippedProperties = new Properties();
        shippedProperties.load(new StringReader(shippedPropertiesFile()));

        Settings settings = load(Map.of(), shippedProperties);

        BoidsConfig expectedWeights = BoidsConfig.builder()
                .separationWeight(2.5).alignmentWeight(1.5).cohesionWeight(1.0).build();
        assertThat(settings.boids()).isEqualTo(expectedWeights);
    }

    @Test
    void shippedPropertiesFile_hasNoCommentAfterAValue() throws IOException {
        // Also the keys that are commented out: they must work once uncommented.
        assertThat(shippedPropertiesFile().lines())
                .noneMatch(line -> line.matches("(# *)?swarm\\.[\\w.-]+=.*#.*"));
    }

    private static String shippedPropertiesFile() throws IOException {
        try (InputStream input =
                     Settings.class.getClassLoader().getResourceAsStream("application.properties")) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static final DroneSpecification SIDE_SCAN =
            TestDrones.detectionDrone("side-scan-a", 1.5, 50.0);
    private static final DroneSpecification FAST = TestDrones.detectionDrone("fast-b", 2.5, 30.0);
    private static final DroneSpecification DEMO_SIDE_SCAN =
            TestDrones.detectionDrone(Settings.DEMO_DRONE_MODEL, 5.0, 10.0);
    private static final DroneCatalog CATALOG = new DroneCatalog(List.of(SIDE_SCAN, FAST));

    @Test
    void fleetConfiguration_noFleetSet_usesTheDemoModelTimesTheDroneCount() {
        // Without swarm.fleet the live demo keeps working as before: SWARM_DRONE_COUNT drones.
        // The demo model is named, not taken from its place in the catalog (#204).
        DroneCatalog catalog = new DroneCatalog(List.of(SIDE_SCAN, FAST, DEMO_SIDE_SCAN));
        Settings settings = load(Map.of(), props("swarm.drone-count", "8"));

        FleetConfiguration fleet = settings.fleetConfiguration(catalog);

        assertThat(fleet).isEqualTo(FleetConfiguration.ofOneModel(DEMO_SIDE_SCAN, 8,
                new SearchPatternSettings.Boids(settings.boids())));
    }

    @Test
    void fleetConfiguration_droneCountBelowOne_isRefusedByTheFleet() {
        DroneCatalog catalog = new DroneCatalog(List.of(DEMO_SIDE_SCAN));
        Settings settings = load(Map.of("SWARM_DRONE_COUNT", "0"), new Properties());

        assertThatThrownBy(() -> settings.fleetConfiguration(catalog))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("drone count of model 'demo-side-scan-drone' must be >= 1, got 0");
    }

    @Test
    void fleetConfiguration_noFleetSetAndNoDemoModel_throwsNamingTheDemoModel() {
        Settings settings = load(Map.of(), new Properties());

        assertThatThrownBy(() -> settings.fleetConfiguration(CATALOG))
                .isInstanceOf(UnknownDroneModelException.class)
                .hasMessageContaining("'" + Settings.DEMO_DRONE_MODEL + "'");
    }

    @Test
    void fleetConfiguration_twoModelsSet_mixesThemInTheGivenOrder() {
        Settings settings = load(Map.of("SWARM_FLEET", "fast-b:4, side-scan-a:6"),
                new Properties());

        FleetConfiguration fleet = settings.fleetConfiguration(CATALOG);

        assertThat(fleet.droneGroups())
                .containsExactly(new DroneGroup(FAST, 4), new DroneGroup(SIDE_SCAN, 6));
    }

    @Test
    void fleetConfiguration_fleetInPropertyFile_isRead() {
        Settings settings = load(Map.of(), props("swarm.fleet", "fast-b:3"));

        FleetConfiguration fleet = settings.fleetConfiguration(CATALOG);

        assertThat(fleet.droneGroups()).containsExactly(new DroneGroup(FAST, 3));
    }

    @Test
    void fleetConfiguration_modelMissingFromTheCatalog_throwsWithTheKnownModels() {
        Settings settings = load(Map.of("SWARM_FLEET", "mystery-drone:4"), new Properties());

        assertThatThrownBy(() -> settings.fleetConfiguration(CATALOG))
                .isInstanceOf(UnknownDroneModelException.class)
                .hasMessageContaining("'mystery-drone'")
                .hasMessageContaining("side-scan-a, fast-b");
    }

    @Test
    void load_fleetWithoutCount_throwsNamingTheExpectedFormat() {
        Map<String, String> env = Map.of("SWARM_FLEET", "side-scan-a");

        assertThatThrownBy(() -> load(env, new Properties()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SWARM_FLEET")
                .hasMessageContaining("model:count");
    }

    @Test
    void load_fleetWithTextCount_throwsNamingTheExpectedFormat() {
        Map<String, String> env = Map.of("SWARM_FLEET", "side-scan-a:six");

        assertThatThrownBy(() -> load(env, new Properties()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SWARM_FLEET")
                .hasMessageContaining("'six'");
    }

    @Test
    void load_fleetWithZeroDrones_throwsIllegalArgumentException() {
        Map<String, String> env = Map.of("SWARM_FLEET", "side-scan-a:0");

        assertThatThrownBy(() -> load(env, new Properties()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SWARM_FLEET");
    }

    @Test
    void load_noCatalogSet_usesTheOneCatalogOfTheJar() {
        Settings settings = load(Map.of(), new Properties());

        assertThat(settings.droneCatalogLocation()).isEqualTo("classpath:drone-catalog.json");
    }

    @Test
    void load_catalogFileSet_keepsItsPath() {
        Settings settings = load(Map.of("SWARM_DRONE_CATALOG", "C:/gakkel/my-drones.json"),
                new Properties());

        assertThat(settings.droneCatalogLocation()).isEqualTo("C:/gakkel/my-drones.json");
    }

    @Test
    void propertyFile_overridesDefaults() {
        Settings s = load(Map.of(), props(
                "swarm.port", "50060",
                "swarm.drone-count", "8",
                "swarm.demo.search-area.width", "200",
                "swarm.boids.cohesion-weight", "9.0"));

        assertThat(s.port()).isEqualTo(50060);
        assertThat(s.droneCount()).isEqualTo(8);
        assertThat(s.demoSearchArea()).isEqualTo(new SearchArea(200, 50));
        assertThat(s.boids().cohesionWeight()).isEqualTo(9.0);
        // untouched keys keep their builder default
        assertThat(s.boids().separationWeight())
                .isEqualTo(BoidsConfig.builder().build().separationWeight());
    }

    @Test
    void environmentVariable_winsOverPropertyFile() {
        Map<String, String> env = Map.of("SWARM_PORT", "50070");
        Properties props = props("swarm.port", "50060");

        assertThat(load(env, props).port()).isEqualTo(50070);
    }

    @Test
    void diagnostics_thresholdsAreConfigurable() {
        Settings s = load(Map.of("SWARM_DIAG_STABILITY_SAMPLES", "5"), new Properties());
        assertThat(s.diagnostics().stabilitySamples()).isEqualTo(5);
    }

    @Test
    void seed_numericIsParsed() {
        assertThat(load(Map.of("SWARM_SEED", "123"), new Properties()).seed()).isEqualTo(123L);
    }

    @Test
    void seed_randomKeywordsDrawAValueWithoutThrowing() {
        // Two random draws should (overwhelmingly) differ — guards against a constant being returned.
        long first = load(Map.of("SWARM_SEED", "random"), new Properties()).seed();
        long second = load(Map.of("SWARM_SEED", "none"), new Properties()).seed();
        assertThat(second).isNotEqualTo(first);
    }

    @Test
    void blankValueFallsBackToDefault() {
        // an empty env value must not shadow the default with a parse error
        Map<String, String> env = new HashMap<>();
        env.put("SWARM_PORT", "   ");
        assertThat(load(env, new Properties()).port()).isEqualTo(50051);
    }

    @Test
    void invalidInteger_throwsWithKeyInMessage() {
        assertThatThrownBy(() -> load(Map.of("SWARM_PORT", "abc"), new Properties()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("SWARM_PORT='abc' is not a valid integer");
    }

    @Test
    void invalidDouble_throwsWithKeyInMessage() {
        assertThatThrownBy(
                () -> load(Map.of("SWARM_DEMO_SEARCH_AREA_WIDTH", "wide"), new Properties()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("SWARM_DEMO_SEARCH_AREA_WIDTH='wide' is not a valid number");
    }

    @Test
    void invalidSeed_throwsWithGuidance() {
        assertThatThrownBy(() -> load(Map.of("SWARM_SEED", "later"), new Properties()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("SWARM_SEED='later' must be an integer, 'random', or 'none'");
    }

    @Test
    void predator_speedAndEatRadiusAreConfigurable() {
        Settings settings = load(Map.of("SWARM_PREDATOR_SPEED", "4.5"),
                props("swarm.predator.eat-radius", "2.5"));

        assertThat(settings.predator()).isEqualTo(new PredatorConfig(4.5, 2.5));
    }

    @Test
    void predator_zeroSpeed_throwsWithTheVariableName() {
        assertThatThrownBy(() -> load(Map.of("SWARM_PREDATOR_SPEED", "0"), new Properties()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SWARM_PREDATOR_SPEED");
    }

    @Test
    void predator_isOnByDefaultForTheLiveDemo() {
        assertThat(load(Map.of(), new Properties()).predatorEnabled()).isTrue();
    }

    @Test
    void predator_canBeSwitchedOff() {
        assertThat(load(Map.of("SWARM_PREDATOR_ENABLED", "false"), new Properties())
                .predatorEnabled())
                .isFalse();
        assertThat(load(Map.of(), props("swarm.predator.enabled", "false")).predatorEnabled())
                .isFalse();
    }

    @Test
    void predator_enabledNotTrueOrFalse_throwsWithTheVariableName() {
        assertThatThrownBy(() -> load(Map.of("SWARM_PREDATOR_ENABLED", "maybe"), new Properties()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("SWARM_PREDATOR_ENABLED='maybe' must be true or false");
    }

    @Test
    void predator_switchedOff_ignoresItsOtherSettings() {
        Settings settings = load(Map.of("SWARM_PREDATOR_ENABLED", "false",
                "SWARM_PREDATOR_SPEED", "fast"), new Properties());

        assertThat(settings.demoOptions()).isEqualTo(DemoOptions.withoutPredator());
    }

    @Test
    void constructor_nullLossRisk_throwsWithTheFieldName() {
        Settings defaults = load(Map.of(), new Properties());

        assertThatThrownBy(() -> new Settings(defaults.port(), defaults.droneCount(),
                defaults.demoSearchArea(), defaults.demoSeabedDepthMeters(), defaults.seed(),
                defaults.boids(), defaults.diagnostics(), defaults.predator(),
                defaults.predatorEnabled(), null, defaults.droneCatalogLocation(),
                defaults.requestedFleet()))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("lossRisk");
    }

    @Test
    void demoOptions_predatorOn_givesThePredatorAndTheRespawnOfTheLiveDemo() {
        assertThat(load(Map.of(), new Properties()).demoOptions())
                .isEqualTo(DemoOptions.withPredator(PredatorConfig.defaults()));
    }

    @Test
    void demoOptions_predatorOff_keepsTheObstaclesOfTheDemo() {
        assertThat(load(Map.of("SWARM_PREDATOR_ENABLED", "false"), new Properties()).demoOptions())
                .isEqualTo(DemoOptions.withoutPredator());
    }

    @Test
    void lossRisk_isNoneByDefaultSoTheLiveViewLosesNoDrone() {
        assertThat(load(Map.of(), new Properties()).lossRisk()).isEqualTo(LossRiskLevel.NONE);
    }

    @Test
    void lossRisk_isReadFromTheEnvironmentOrTheProperties() {
        assertThat(load(Map.of("SWARM_LOSS_RISK_LEVEL", "high"), new Properties()).lossRisk())
                .isEqualTo(LossRiskLevel.HIGH);
        assertThat(load(Map.of(), props("swarm.loss-risk.level", "low")).lossRisk())
                .isEqualTo(LossRiskLevel.LOW);
    }

    @Test
    void lossRisk_unknownLevel_throwsWithTheVariableName() {
        assertThatThrownBy(() -> load(Map.of("SWARM_LOSS_RISK_LEVEL", "huge"), new Properties()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("SWARM_LOSS_RISK_LEVEL: ");
    }

    @Test
    void predator_defaultsMatchTheHistoricalValues() {
        assertThat(load(Map.of(), new Properties()).predator())
                .isEqualTo(PredatorConfig.defaults());
    }

    @Nested
    class DemoMission {

        @Test
        void demoKeys_giveTheSearchAreaAndTheSeabedOfTheLiveDemo() {
            Settings settings = load(Map.of("SWARM_DEMO_SEARCH_AREA_LENGTH", "80"), props(
                    "swarm.demo.search-area.width", "120",
                    "swarm.demo.seabed.depth", "60",
                    "swarm.loss-risk.level", "low"));

            Mission mission = settings.demoMission();

            assertThat(mission)
                    .isEqualTo(new Mission(new SearchArea(120, 80), 60, LossRiskLevel.LOW));
        }

        @ParameterizedTest
        @ValueSource(strings = {"swarm.world.width", "swarm.world.height", "swarm.world.depth"})
        void oldWorldKey_stopsTheStartWithTheNewName(String oldKey) {
            // A renamed key must not be ignored without a word: the demo would not be the one
            // asked for.
            assertThatThrownBy(() -> load(Map.of(), props(oldKey, "200")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining(oldKey)
                    .hasMessageContaining("swarm.demo.");
        }

        @ParameterizedTest
        @ValueSource(strings = {"0", "-5", "NaN"})
        void badDemoSeabedDepth_stopsTheStart(String depth) {
            // Checked when the settings are read, not later when the demo is wired.
            assertThatThrownBy(() -> load(Map.of("SWARM_DEMO_SEABED_DEPTH", depth),
                    new Properties()))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("seabed depth");
        }

        @Test
        void perceptionRadius_stopsTheStartWithWhereTheRadiiComeFromNow() {
            // The radius would be ignored without a word: Boids reads the catalog now.
            assertThatThrownBy(() -> load(Map.of("SWARM_BOIDS_PERCEPTION_RADIUS", "30"),
                    props("swarm.boids.perception-radius", "30")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("SWARM_BOIDS_PERCEPTION_RADIUS / swarm.boids.perception-radius"
                            + " was removed: Boids hears the drones in the range of the acoustic"
                            + " modem of each model, and keeps them apart by the swath of their"
                            + " search sensors, both from the drone catalog (#245)");
        }

        @Test
        void oldDroneCountKeys_stopTheStartWithTheNewNames() {
            String expectedMessage = "SWARM_AGENT_COUNT / swarm.agent-count was renamed: use"
                    + " SWARM_DRONE_COUNT / swarm.drone-count (#170)";

            assertThatThrownBy(() -> load(Map.of("SWARM_AGENT_COUNT", "40"), new Properties()))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage(expectedMessage);
            assertThatThrownBy(() -> load(Map.of(), props("swarm.agent-count", "40")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage(expectedMessage);
        }

        @Test
        void oldWorldEnvironmentVariable_stopsTheStartWithTheNewName() {
            assertThatThrownBy(() -> load(Map.of("SWARM_WORLD_WIDTH", "200"), new Properties()))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("SWARM_DEMO_SEARCH_AREA_WIDTH");
        }
    }
}
