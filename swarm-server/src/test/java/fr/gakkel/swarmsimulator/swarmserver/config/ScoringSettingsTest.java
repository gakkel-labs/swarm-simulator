package fr.gakkel.swarmsimulator.swarmserver.config;

import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCarrierSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCatalog;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropPoint;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.UnknownDroneCarrierModelException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScoringSettingsTest {

    /** The mission file of the repository (ADR-0022), with the values of ADR-0011. */
    static final String EXAMPLE_MISSION = "../examples/mission.json";

    /** The keys a scoring cannot do without: the mission file, the fleet and its carrier. */
    private static Map<String, String> requiredKeys() {
        Map<String, String> keys = new HashMap<>();
        keys.put("SWARM_MISSION_FILE", EXAMPLE_MISSION);
        keys.put("SWARM_SCORING_FLEET", "side-scan-drone:10");
        keys.put("SWARM_SCORING_DRONE_CARRIER", "swarm-carrier");
        return keys;
    }

    private static ScoringSettings load(Map<String, String> env) {
        return ScoringSettings.load(env, new Properties());
    }

    @Test
    void requiredKeys_giveTheMissionAndTheFleet() {
        ScoringSettings settings = load(requiredKeys());

        assertThat(settings.mission()).isEqualTo(new Mission(new SearchArea(7000, 7000), 1000,
                LossRiskLevel.NONE, Optional.of(new DropPoint(3500, 3500)),
                Optional.of(Duration.ofHours(12))));
        assertThat(settings.requestedFleet())
                .containsExactly(new Settings.RequestedDrones("side-scan-drone", 10));
        assertThat(settings.droneCarrierModel()).isEqualTo("swarm-carrier");
    }

    @Nested
    class MissionFile {

        @Test
        void noMissionFile_namesTheVariable() {
            Map<String, String> env = requiredKeys();
            env.remove("SWARM_MISSION_FILE");

            assertThatThrownBy(() -> load(env))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("SWARM_MISSION_FILE")
                    .hasMessageContaining("examples/mission.json");
        }

        @Test
        void propertyFile_canGiveTheMissionFile() {
            Properties props = new Properties();
            props.setProperty("swarm.mission-file", EXAMPLE_MISSION);
            props.setProperty("swarm.scoring.fleet", "side-scan-drone:4");
            props.setProperty("swarm.scoring.drone-carrier", "swarm-carrier");

            ScoringSettings settings = ScoringSettings.load(Map.of(), props);

            assertThat(settings.mission().searchArea()).isEqualTo(new SearchArea(7000, 7000));
        }

        @Test
        void wrongMissionFile_givesEveryErrorOfTheFile() {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_MISSION_FILE", "no-such-mission.json");

            assertThatThrownBy(() -> load(env))
                    .isInstanceOf(InvalidInputException.class)
                    .hasMessageContaining("no-such-mission.json");
        }

        // A key of the mission left in the environment must not be ignored without a word: the
        // operator would think the scoring used it (ADR-0022).
        @ParameterizedTest
        @CsvSource({
            "SWARM_SCORING_SEARCH_AREA_WIDTH, searchArea.widthMeters",
            "SWARM_SCORING_SEARCH_AREA_LENGTH, searchArea.lengthMeters",
            "SWARM_SCORING_SEABED_DEPTH, seabedDepthMeters",
            "SWARM_SCORING_DROP_POINT, dropPoint",
            "SWARM_SCORING_LIMIT_TIME_HOURS, limitTimeHours",
            "SWARM_SCORING_COVERAGE_THRESHOLD_PERCENT, coverageThresholdPercent",
            "SWARM_SCORING_STOP_COVERAGE_PERCENT, stopCoveragePercent",
            "SWARM_SCORING_NO_WRECK_SHARE_PERCENT, noWreckSharePercent"})
        void oldMissionVariable_namesTheFieldOfTheMissionFile(String oldKey, String field) {
            Map<String, String> env = requiredKeys();
            env.put(oldKey, "1");

            assertThatThrownBy(() -> load(env))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining(oldKey)
                    .hasMessageContaining(field);
        }

        @Test
        void oldMissionProperty_namesTheFieldOfTheMissionFile() {
            Properties props = new Properties();
            props.setProperty("swarm.scoring.limit-time-hours", "8");

            assertThatThrownBy(() -> ScoringSettings.load(requiredKeys(), props))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("swarm.scoring.limit-time-hours")
                    .hasMessageContaining("limitTimeHours");
        }
    }

    @Nested
    class DroneCarrier {

        @Test
        void fleetConfiguration_takesTheDroneCarrierFromTheCatalog() {
            DroneCatalog catalog = JsonDroneCatalogRepository
                    .fromLocation(Settings.DEFAULT_DRONE_CATALOG).load();

            FleetConfiguration fleet = load(requiredKeys()).fleetConfiguration(catalog);

            assertThat(fleet.droneCarrier())
                    .contains(new DroneCarrierSpecification("swarm-carrier", 20, 1, 1));
            assertThat(fleet.droneCount()).isEqualTo(10);
        }

        @Test
        void fleetConfiguration_unknownDroneCarrier_throwsListingTheKnownOnes() {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_DRONE_CARRIER", "mystery-ship");
            DroneCatalog catalog = JsonDroneCatalogRepository
                    .fromLocation(Settings.DEFAULT_DRONE_CATALOG).load();

            assertThatThrownBy(() -> load(env).fleetConfiguration(catalog))
                    .isInstanceOf(UnknownDroneCarrierModelException.class)
                    .hasMessageContaining("'mystery-ship'")
                    .hasMessageContaining("swarm-carrier");
        }

        @Test
        void fleetConfiguration_moreDronesThanTheCarrierHolds_throwsNamingTheCapacity() {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_FLEET", "side-scan-drone:21");
            DroneCatalog catalog = JsonDroneCatalogRepository
                    .fromLocation(Settings.DEFAULT_DRONE_CATALOG).load();

            assertThatThrownBy(() -> load(env).fleetConfiguration(catalog))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("'swarm-carrier' carries 20 drones");
        }
    }

    @Test
    void load_catalogFileSet_isTheSameKeyAsTheDemo() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_DRONE_CATALOG", "C:/gakkel/my-drones.json");

        ScoringSettings settings = load(env);

        assertThat(settings.droneCatalogLocation()).isEqualTo("C:/gakkel/my-drones.json");
    }

    @Test
    void oldScoringCatalogVariable_throwsNamingTheOneCatalogKey() {
        // A catalog set for the scoring alone must not be ignored without a word (#204).
        Map<String, String> env = requiredKeys();
        env.put("SWARM_SCORING_DRONE_CATALOG", "C:/gakkel/my-drones.json");

        assertThatThrownBy(() -> load(env)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SWARM_SCORING_DRONE_CATALOG")
                .hasMessageContaining("SWARM_DRONE_CATALOG / swarm.drone-catalog");
    }

    @Test
    void oldScoringCatalogProperty_throwsNamingTheOneCatalogKey() {
        Properties props = new Properties();
        props.setProperty("swarm.scoring.drone-catalog", "C:/gakkel/my-drones.json");

        assertThatThrownBy(() -> ScoringSettings.load(requiredKeys(), props))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("swarm.scoring.drone-catalog");
    }

    @Test
    void defaults_threeHundredSimulationsWithTheOneCatalog() {
        ScoringSettings settings = load(requiredKeys());

        assertThat(settings.simulationCount()).isEqualTo(300);
        // The demo and the scoring read the same catalog (#204).
        assertThat(settings.droneCatalogLocation()).isEqualTo("classpath:drone-catalog.json");
        assertThat(settings.seed()).isEqualTo(42L);
    }

    @Test
    void sharedKeys_seedIsTheSameAsForTheServer() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_SEED", "7");

        assertThat(load(env).seed()).isEqualTo(7L);
    }

    @Test
    void lossRiskOfTheDemo_isNotTheOneOfTheMission() {
        // The loss risk is in the mission file; the key of the live demo is not read (ADR-0022).
        Map<String, String> env = requiredKeys();
        env.put("SWARM_LOSS_RISK_LEVEL", "high");

        assertThat(load(env).mission().lossRisk()).isEqualTo(LossRiskLevel.NONE);
    }

    @Nested
    class NoHiddenDefault {

        // A score computed on a mission or a fleet nobody chose would mislead the operator: the
        // scoring stops and names the missing key.
        @ParameterizedTest
        @ValueSource(strings = {"SWARM_MISSION_FILE", "SWARM_SCORING_FLEET",
            "SWARM_SCORING_DRONE_CARRIER"})
        void missingKey_throwsIllegalArgumentExceptionNamingIt(String missingKey) {
            Map<String, String> env = requiredKeys();
            env.remove(missingKey);

            assertThatThrownBy(() -> load(env))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining(missingKey);
        }
    }

    @Nested
    class SearchPattern {

        private static SearchPatternSettings searchPattern(Map<String, String> env) {
            DroneCatalog catalog = JsonDroneCatalogRepository
                    .fromLocation(Settings.DEFAULT_DRONE_CATALOG).load();
            return load(env).fleetConfiguration(catalog).searchPattern();
        }

        @Test
        void noSearchPattern_isBoids() {
            assertThat(searchPattern(requiredKeys()))
                    .isInstanceOf(SearchPatternSettings.Boids.class);
        }

        @Test
        void lawnmower_takesTheSpacingOfTheSonarOfTheFleet() {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_SEARCH_PATTERN", "Lawnmower");

            assertThat(searchPattern(env)).isEqualTo(
                    new SearchPatternSettings.Lawnmower(new LineSpacing(35, 85)));
        }

        @Test
        void lawnmowerWithTwoDistances_takesThemAsAPair() {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_SEARCH_PATTERN", "lawnmower");
            env.put("SWARM_SCORING_LAWNMOWER_LINE_SPACING", "30, 70.5");

            assertThat(searchPattern(env)).isEqualTo(
                    new SearchPatternSettings.Lawnmower(new LineSpacing(30, 70.5)));
        }

        @Test
        void lawnmowerWithOneDistance_givesRegularLines() {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_SEARCH_PATTERN", "lawnmower");
            env.put("SWARM_SCORING_LAWNMOWER_LINE_SPACING", "50");

            assertThat(searchPattern(env)).isEqualTo(
                    new SearchPatternSettings.Lawnmower(LineSpacing.regular(50)));
        }

        @Test
        void spreadLawnmower_takesTheSpacingOfTheSonarAndWaits30Minutes() {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_SEARCH_PATTERN", "lawnmower-spread");

            assertThat(searchPattern(env)).isEqualTo(new SearchPatternSettings.SpreadLawnmower(
                    new LineSpacing(35, 85), Duration.ofMinutes(30)));
        }

        @Test
        void spreadLawnmowerWithOneDistance_givesRegularLines() {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_SEARCH_PATTERN", "lawnmower-spread");
            env.put("SWARM_SCORING_LAWNMOWER_LINE_SPACING", "50");

            assertThat(searchPattern(env)).isEqualTo(new SearchPatternSettings.SpreadLawnmower(
                    LineSpacing.regular(50),
                    SearchPatternSettings.SpreadLawnmower.DEFAULT_SILENCE));
        }

        @Test
        void antColony_isFittedToTheSonar() {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_SEARCH_PATTERN", "ant-colony");

            assertThat(searchPattern(env)).isInstanceOf(SearchPatternSettings.AntColony.class);
        }

        @Test
        void antColonyBoids_takesTheMarkWeightSet() {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_SEARCH_PATTERN", "ant-colony-boids");
            env.put("SWARM_ANT_COLONY_BOIDS_MARK_WEIGHT", "5");

            assertThat(searchPattern(env))
                    .isInstanceOfSatisfying(SearchPatternSettings.AntColonyBoids.class,
                            antColonyBoids -> assertThat(antColonyBoids.markWeight())
                                    .isEqualTo(5));
        }

        @ParameterizedTest
        @ValueSource(strings = {"-1", "heavy", "NaN", "Infinity"})
        void badMarkWeight_throwsNamingTheKey(String weight) {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_SEARCH_PATTERN", "ant-colony-boids");
            env.put("SWARM_ANT_COLONY_BOIDS_MARK_WEIGHT", weight);

            assertThatThrownBy(() -> load(env)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("SWARM_ANT_COLONY_BOIDS_MARK_WEIGHT");
        }

        @Test
        void antColonyWithAHalfLife_marksFade() {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_SEARCH_PATTERN", "ant-colony");
            env.put("SWARM_ANT_COLONY_MARK_HALF_LIFE_HOURS", "6");

            assertThat(searchPattern(env))
                    .isInstanceOfSatisfying(SearchPatternSettings.AntColony.class,
                            antColony -> assertThat(antColony.markHalfLife())
                                    .contains(Duration.ofHours(6)));
        }

        @Test
        void antColonyBoidsWithoutHalfLife_marksLast() {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_SEARCH_PATTERN", "ant-colony-boids");

            assertThat(searchPattern(env))
                    .isInstanceOfSatisfying(SearchPatternSettings.AntColonyBoids.class,
                            antColonyBoids -> assertThat(antColonyBoids.markHalfLife())
                                    .isEmpty());
        }

        @ParameterizedTest
        @ValueSource(strings = {"0", "-6", "long", "NaN"})
        void badHalfLife_throwsNamingTheKey(String hours) {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_SEARCH_PATTERN", "ant-colony");
            env.put("SWARM_ANT_COLONY_MARK_HALF_LIFE_HOURS", hours);

            assertThatThrownBy(() -> load(env)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("SWARM_ANT_COLONY_MARK_HALF_LIFE_HOURS");
        }

        @Test
        void badMarkWeightWithAnotherPattern_isNotRead() {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_SEARCH_PATTERN", "lawnmower");
            env.put("SWARM_ANT_COLONY_BOIDS_MARK_WEIGHT", "-1");

            assertThat(searchPattern(env)).isInstanceOf(SearchPatternSettings.Lawnmower.class);
        }

        @Test
        void lineSpacingWithTheAntColony_throwsNamingTheLawnmowers() {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_SEARCH_PATTERN", "ant-colony");
            env.put("SWARM_SCORING_LAWNMOWER_LINE_SPACING", "50");

            assertThatThrownBy(() -> load(env)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("only for the lawnmowers");
        }

        @Test
        void unknownSearchPattern_throwsNamingTheKeyAndTheKnownOnes() {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_SEARCH_PATTERN", "ants");

            assertThatThrownBy(() -> load(env)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("SWARM_SCORING_SEARCH_PATTERN")
                    .hasMessageContaining("'ants'")
                    .hasMessageContaining(
                            "boids, lawnmower, lawnmower-spread, ant-colony, ant-colony-boids");
        }

        @ParameterizedTest
        @ValueSource(strings = {"35,85,35", "85,35", "wide", "0", "35,-1", "0.5", "NaN", "35,"})
        void badLineSpacing_throwsNamingTheKey(String spacing) {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_SEARCH_PATTERN", "lawnmower");
            env.put("SWARM_SCORING_LAWNMOWER_LINE_SPACING", spacing);

            assertThatThrownBy(() -> load(env)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("SWARM_SCORING_LAWNMOWER_LINE_SPACING");
        }

        @Test
        void lineSpacingWithBoids_isNotIgnoredWithoutAWord() {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_LAWNMOWER_LINE_SPACING", "35,85");

            assertThatThrownBy(() -> load(env)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("SWARM_SCORING_LAWNMOWER_LINE_SPACING")
                    .hasMessageContaining("SWARM_SCORING_SEARCH_PATTERN");
        }
    }

    @Test
    void simulationCount_lessThanOne_throwsIllegalArgumentException() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_SCORING_SIMULATION_COUNT", "0");

        assertThatThrownBy(() -> load(env)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("simulation count");
    }
}
