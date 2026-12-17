package fr.gakkel.swarmsimulator.swarmserver.config;

import fr.gakkel.swarmsimulator.swarmserver.domain.CoverageGoals;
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
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScoringSettingsTest {

    /** The keys a scoring cannot do without, with the values of ADR-0011 and ADR-0014. */
    private static Map<String, String> requiredKeys() {
        Map<String, String> keys = new HashMap<>();
        keys.put("SWARM_SCORING_SEARCH_AREA_WIDTH", "7000");
        keys.put("SWARM_SCORING_SEARCH_AREA_LENGTH", "7000");
        keys.put("SWARM_SCORING_SEABED_DEPTH", "1000");
        keys.put("SWARM_SCORING_FLEET", "side-scan-drone:10");
        keys.put("SWARM_SCORING_DRONE_CARRIER", "swarm-carrier");
        keys.put("SWARM_SCORING_DROP_POINT", "3500,3500");
        keys.put("SWARM_SCORING_LIMIT_TIME_HOURS", "12");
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
    class CoverageThreshold {

        @Test
        void searchAreaTooLargeForTheCoverage_namesTheKeysToFix() {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_SEARCH_AREA_WIDTH", "200000");
            env.put("SWARM_SCORING_SEARCH_AREA_LENGTH", "100000");

            assertThatThrownBy(() -> load(env))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("SWARM_SCORING_SEARCH_AREA_WIDTH")
                    .hasMessageContaining("SWARM_SCORING_SEARCH_AREA_LENGTH")
                    .hasMessageContaining("too large");
        }

        @Test
        void noThreshold_takesTheDefaultOf95Percent() {
            assertThat(load(requiredKeys()).mission().coverageGoals().thresholdPercent())
                    .isEqualTo(95.0);
        }

        @Test
        void thresholdOfTheOperator_isTheOneOfTheMission() {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_COVERAGE_THRESHOLD_PERCENT", "80");

            assertThat(load(env).mission().coverageGoals().thresholdPercent()).isEqualTo(80.0);
        }

        @Test
        void thresholdInThePropertiesFile_isTheOneOfTheMission() {
            Properties props = new Properties();
            props.setProperty("swarm.scoring.coverage-threshold-percent", "90");

            ScoringSettings settings = ScoringSettings.load(requiredKeys(), props);

            assertThat(settings.mission().coverageGoals().thresholdPercent()).isEqualTo(90.0);
        }

        @ParameterizedTest
        @ValueSource(strings = {"0", "-1", "120", "NaN"})
        void thresholdOutOfRange_throwsNamingTheKeyAndTheValue(String threshold) {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_COVERAGE_THRESHOLD_PERCENT", threshold);

            assertThatThrownBy(() -> load(env)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("SWARM_SCORING_COVERAGE_THRESHOLD_PERCENT")
                    .hasMessageContaining(threshold);
        }
    }

    @Nested
    class NoWreckShare {

        @Test
        void noShare_takesTheDefaultOf20Percent() {
            assertThat(load(requiredKeys()).mission().noWreckSharePercent()).isEqualTo(20.0);
        }

        @Test
        void shareOfTheOperator_isTheOneOfTheMission() {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_NO_WRECK_SHARE_PERCENT", "0");

            assertThat(load(env).mission().noWreckSharePercent()).isZero();
        }

        @Test
        void shareInThePropertiesFile_isTheOneOfTheMission() {
            Properties props = new Properties();
            props.setProperty("swarm.scoring.no-wreck-share-percent", "35");

            ScoringSettings settings = ScoringSettings.load(requiredKeys(), props);

            assertThat(settings.mission().noWreckSharePercent()).isEqualTo(35.0);
        }

        @ParameterizedTest
        @ValueSource(strings = {"-1", "100", "NaN"})
        void shareOutOfRange_throwsNamingTheKeyAndTheValue(String share) {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_NO_WRECK_SHARE_PERCENT", share);

            assertThatThrownBy(() -> load(env)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("SWARM_SCORING_NO_WRECK_SHARE_PERCENT")
                    .hasMessageContaining("swarm.scoring.no-wreck-share-percent")
                    .hasMessageContaining(share);
        }
    }

    @Nested
    class StopCoverage {

        @Test
        void noStopCoverage_takesTheDefaultOf99Percent() {
            assertThat(load(requiredKeys()).mission().coverageGoals().stopPercent())
                    .isEqualTo(99.0);
        }

        @Test
        void stopCoverageOfTheOperator_isTheOneOfTheMission() {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_STOP_COVERAGE_PERCENT", "97.5");

            assertThat(load(env).mission().coverageGoals()).isEqualTo(new CoverageGoals(95, 97.5));
        }

        @Test
        void stopCoverageInThePropertiesFile_isTheOneOfTheMission() {
            Properties props = new Properties();
            props.setProperty("swarm.scoring.stop-coverage-percent", "100");

            ScoringSettings settings = ScoringSettings.load(requiredKeys(), props);

            assertThat(settings.mission().coverageGoals().stopPercent()).isEqualTo(100.0);
        }

        @ParameterizedTest
        @ValueSource(strings = {"0", "-1", "120", "NaN"})
        void stopCoverageOutOfRange_throwsNamingTheKeyAndTheValue(String stopCoverage) {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_STOP_COVERAGE_PERCENT", stopCoverage);

            assertThatThrownBy(() -> load(env)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("SWARM_SCORING_STOP_COVERAGE_PERCENT")
                    .hasMessageContaining(stopCoverage);
        }

        @Test
        void thresholdAboveTheDefaultStopCoverage_throwsNamingBothKeys() {
            // Never corrected in silence: the operator must set both.
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_COVERAGE_THRESHOLD_PERCENT", "99.5");

            assertThatThrownBy(() -> load(env)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("SWARM_SCORING_COVERAGE_THRESHOLD_PERCENT")
                    .hasMessageContaining("swarm.scoring.coverage-threshold-percent")
                    .hasMessageContaining("SWARM_SCORING_STOP_COVERAGE_PERCENT")
                    .hasMessageContaining("swarm.scoring.stop-coverage-percent")
                    .hasMessageContaining(
                            "stop coverage 99.0 % is lower than the coverage threshold 99.5 %");
        }
    }

    @Nested
    class DropPointLimitTimeAndDroneCarrier {

        @Test
        void fractionalLimitTime_keepsTheMinutes() {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_LIMIT_TIME_HOURS", "1.5");

            ScoringSettings settings = load(env);

            assertThat(settings.mission().limitTime()).contains(Duration.ofMinutes(90));
        }

        @ParameterizedTest
        @ValueSource(strings = {"0", "-2", "0.0001", "8761", "1e16", "NaN"})
        void limitTimeOutOfRange_throwsNamingTheKeyAndTheValue(String hours) {
            // Under one second it would round to 0; over a year it is surely a typing mistake,
            // and a huge value would overflow the durations.
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_LIMIT_TIME_HOURS", hours);

            assertThatThrownBy(() -> load(env)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("SWARM_SCORING_LIMIT_TIME_HOURS")
                    .hasMessageContaining(hours);
        }

        @Test
        void limitTimeOfOneYear_isAccepted() {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_LIMIT_TIME_HOURS", "8760");

            assertThat(load(env).mission().limitTime()).contains(Duration.ofHours(8760));
        }

        @ParameterizedTest
        @ValueSource(strings = {"3500", "a,b", "1,2,3"})
        void badDropPoint_throwsIllegalArgumentExceptionNamingTheKey(String dropPoint) {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_DROP_POINT", dropPoint);

            assertThatThrownBy(() -> load(env)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("SWARM_SCORING_DROP_POINT");
        }

        @Test
        void dropPointOutsideTheSearchArea_throwsIllegalArgumentException() {
            Map<String, String> env = requiredKeys();
            env.put("SWARM_SCORING_DROP_POINT", "8000,3500");

            assertThatThrownBy(() -> load(env)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("SWARM_SCORING_DROP_POINT")
                    .hasMessageContaining("outside the search area 7000 x 7000 m");
        }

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
    void sharedKeys_lossRiskAndSeedAreTheSameAsForTheServer() {
        Map<String, String> env = requiredKeys();
        env.put("SWARM_LOSS_RISK_LEVEL", "high");
        env.put("SWARM_SEED", "7");

        ScoringSettings settings = load(env);

        assertThat(settings.mission().lossRisk()).isEqualTo(LossRiskLevel.HIGH);
        assertThat(settings.seed()).isEqualTo(7L);
    }

    @Nested
    class NoHiddenDefault {

        // A score computed on a search area, a seabed or a limit time nobody chose would
        // mislead the operator: the scoring stops and names the missing key.
        @ParameterizedTest
        @ValueSource(strings = {"SWARM_SCORING_SEARCH_AREA_WIDTH",
            "SWARM_SCORING_SEARCH_AREA_LENGTH", "SWARM_SCORING_SEABED_DEPTH",
            "SWARM_SCORING_FLEET", "SWARM_SCORING_DRONE_CARRIER", "SWARM_SCORING_DROP_POINT",
            "SWARM_SCORING_LIMIT_TIME_HOURS"})
        void missingKey_throwsIllegalArgumentExceptionNamingIt(String missingKey) {
            Map<String, String> env = requiredKeys();
            env.remove(missingKey);

            assertThatThrownBy(() -> load(env))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining(missingKey);
        }

        @Test
        void propertyFile_canGiveTheRequiredKeys() {
            Properties props = new Properties();
            props.setProperty("swarm.scoring.search-area.width", "3000");
            props.setProperty("swarm.scoring.search-area.length", "5000");
            props.setProperty("swarm.scoring.seabed.depth", "800");
            props.setProperty("swarm.scoring.fleet", "side-scan-drone:4");
            props.setProperty("swarm.scoring.drone-carrier", "swarm-carrier");
            props.setProperty("swarm.scoring.drop-point", "1500,2500");
            props.setProperty("swarm.scoring.limit-time-hours", "8");

            ScoringSettings settings = ScoringSettings.load(Map.of(), props);

            assertThat(settings.mission().searchArea()).isEqualTo(new SearchArea(3000, 5000));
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
