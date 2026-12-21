package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCarrierSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneGroup;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropPoint;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.EndReason;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import fr.gakkel.swarmsimulator.swarmserver.simulation.SimulationResult;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScoringTest {

    private static final SearchArea SEARCH_AREA = new SearchArea(3000, 5000);
    private static final DroneCarrierSpecification CARRIER =
            new DroneCarrierSpecification("swarm-carrier", 20, 1, 1);
    // Cohesion gathers the drones, so that some come closer than the safe distance (#246).
    private static final SearchPatternSettings BOIDS =
            new SearchPatternSettings.Boids(BoidsConfig.builder().cohesionWeight(1.5).build());
    private static final FleetConfiguration FLEET_WITHOUT_CARRIER =
            FleetConfiguration.ofOneModel(TestDrones.scoringDetectionDrone(), 3, BOIDS);
    private static final FleetConfiguration FLEET =
            FLEET_WITHOUT_CARRIER.withDroneCarrier(CARRIER);
    /**
     * A shallow seabed (100 m of working depth) and 2 hours: short runs. 3 drones need 1 hour of
     * recovery, so the first one searches until about 1 hour.
     */
    private static final Mission MISSION = new Mission(SEARCH_AREA, 115, LossRiskLevel.NONE,
            Optional.of(new DropPoint(1500, 2500)), Optional.of(Duration.ofHours(2)));

    private static final ScenarioSet SCENARIOS = ScenarioSet.draw(MISSION, 5, 42L);

    private static Scoring scoring() {
        return new Scoring(FLEET, MISSION, SCENARIOS);
    }

    @Test
    void simulate_largerSafeDistance_countsMoreNearCollisions() {
        // Arrange: the same runs, measured with two safe distances.
        Scoring strict = new Scoring(FLEET, MISSION, SCENARIOS, 100);
        Scoring lenient = new Scoring(FLEET, MISSION, SCENARIOS, 1);

        // Act
        int strictCount = strict.simulate(0).swarmBehaviour().orElseThrow().nearCollisions();
        int lenientCount = lenient.simulate(0).swarmBehaviour().orElseThrow().nearCollisions();

        // Assert
        assertThat(strictCount).isGreaterThan(lenientCount);
    }

    @Test
    void limitTime_isTheLimitTimeOfTheMission() {
        assertThat(scoring().limitTimeSeconds()).isEqualTo(7200.0);
    }

    @Nested
    class WhatAScoringNeeds {

        @Test
        void constructor_missionWithoutLimitTime_throwsIllegalArgumentException() {
            Mission noLimitTime = new Mission(SEARCH_AREA, 115, LossRiskLevel.NONE,
                    MISSION.dropPoint(), Optional.empty());

            assertThatThrownBy(() -> new Scoring(FLEET, noLimitTime, SCENARIOS))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("limit time");
        }

        @Test
        void constructor_missionWithoutDropPoint_throwsIllegalArgumentException() {
            Mission noDropPoint = new Mission(SEARCH_AREA, 115, LossRiskLevel.NONE,
                    Optional.empty(), MISSION.limitTime());

            assertThatThrownBy(() -> new Scoring(FLEET, noDropPoint, SCENARIOS))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("drop point");
        }

        @Test
        void constructor_fleetWithoutDroneCarrier_throwsIllegalArgumentException() {
            assertThatThrownBy(() -> new Scoring(FLEET_WITHOUT_CARRIER, MISSION, SCENARIOS))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("drone carrier");
        }

        @Test
        void constructor_demoOnlyModel_throwsNamingTheModel() {
            // A score of a demo drone would say nothing about a real drone (#204). The rule is
            // here, so no way of building a fleet (settings, optimizer, web) can skip it (#83).
            DroneSpecification demoDrone = TestDrones.builder(TestDrones.DEMO_DETECTION_DRONE)
                    .model("demo-side-scan-drone").demoOnly(true).build();
            FleetConfiguration mixed = new FleetConfiguration(List.of(
                    new DroneGroup(TestDrones.scoringDetectionDrone(), 2),
                    new DroneGroup(demoDrone, 1)), BOIDS).withDroneCarrier(CARRIER);

            assertThatThrownBy(() -> new Scoring(mixed, MISSION, SCENARIOS))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("'demo-side-scan-drone'")
                    .hasMessageContaining("live demo only");
        }
    }

    @Test
    void simulate_noWreck_endsWhenEveryDroneIsBackWithTheEstimatedEndOfTheMission() {
        SimulationResult result = scoring().simulate(4);

        assertThat(result.end().reason()).isEqualTo(EndReason.ALL_DRONES_BACK);
        assertThat(result.estimatedMissionEndSeconds()).isPresent();
        assertThat(result.estimatedMissionEndSeconds().getAsDouble())
                .isLessThanOrEqualTo(7200.0);
    }

    @Nested
    class ConfigurationNotPossible {

        // 10 drones need 10 x 20 min of recovery: more than the 2 hours of the mission.
        private final Scoring tooManyDrones = new Scoring(FleetConfiguration.ofOneModel(
                TestDrones.scoringDetectionDrone(), 10, BOIDS).withDroneCarrier(CARRIER),
                MISSION, SCENARIOS);

        @Test
        void whyNotPossible_saysWhichDroneHasNoTimeToSearch() {
            assertThat(tooManyDrones.whyNotPossible()).hasValueSatisfying(reason ->
                    assertThat(reason).contains("has no time to search"));
        }

        @Test
        void simulate_endsAtOnceWithoutSimulating() {
            SimulationResult result = tooManyDrones.simulate(0);

            assertThat(result.end().reason()).isEqualTo(EndReason.CONFIGURATION_NOT_POSSIBLE);
            assertThat(result.end().atSeconds()).isZero();
            assertThat(result.wreckDetectedAtSeconds()).isEmpty();
        }

        @Test
        void whyNotPossible_fleetThatFits_isEmpty() {
            assertThat(scoring().whyNotPossible()).isEmpty();
        }
    }

    @Test
    void simulationCount_isTheNumberOfScenarios() {
        assertThat(scoring().simulationCount()).isEqualTo(5);
    }

    @Test
    void simulate_sameScenario_givesTheSameResult() {
        assertThat(scoring().simulate(3)).isEqualTo(scoring().simulate(3));
    }

    @Test
    void simulate_wreckInTheScenario_isInTheResult() {
        // One scenario in five has no wreck: the third one.
        assertThat(scoring().simulate(0).wreckPresent()).isTrue();
        assertThat(scoring().simulate(2).wreckPresent()).isFalse();
    }

    @Test
    void simulate_noSuchScenario_throwsIndexOutOfBoundsException() {
        assertThatThrownBy(() -> scoring().simulate(5))
                .isInstanceOf(IndexOutOfBoundsException.class);
    }
}
