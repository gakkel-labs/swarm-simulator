package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCarrierSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropPoint;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.EndReason;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import fr.gakkel.swarmsimulator.swarmserver.simulation.SimulationResult;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScoringTest {

    private static final SearchArea SEARCH_AREA = new SearchArea(3000, 5000);
    private static final DroneCarrierSpecification CARRIER =
            new DroneCarrierSpecification("swarm-carrier", 20, 1, 1);
    private static final SearchPatternSettings BOIDS =
            new SearchPatternSettings.Boids(BoidsConfig.builder().build());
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

    private static Scoring scoring(long masterSeed) {
        return new Scoring(FLEET, MISSION, Optional.empty(), masterSeed);
    }

    @Test
    void limitTime_isTheLimitTimeOfTheMission() {
        assertThat(scoring(42L).limitTimeSeconds()).isEqualTo(7200.0);
    }

    @Nested
    class WhatAScoringNeeds {

        @Test
        void constructor_missionWithoutLimitTime_throwsIllegalArgumentException() {
            Mission noLimitTime = new Mission(SEARCH_AREA, 115, LossRiskLevel.NONE,
                    MISSION.dropPoint(), Optional.empty());

            assertThatThrownBy(() -> new Scoring(FLEET, noLimitTime, Optional.empty(), 42L))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("limit time");
        }

        @Test
        void constructor_missionWithoutDropPoint_throwsIllegalArgumentException() {
            Mission noDropPoint = new Mission(SEARCH_AREA, 115, LossRiskLevel.NONE,
                    Optional.empty(), MISSION.limitTime());

            assertThatThrownBy(() -> new Scoring(FLEET, noDropPoint, Optional.empty(), 42L))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("drop point");
        }

        @Test
        void constructor_fleetWithoutDroneCarrier_throwsIllegalArgumentException() {
            assertThatThrownBy(() -> new Scoring(FLEET_WITHOUT_CARRIER, MISSION, Optional.empty(),
                    42L))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("drone carrier");
        }
    }

    @Test
    void simulate_noWreck_endsWhenEveryDroneIsBackWithTheEstimatedEndOfTheMission() {
        SimulationResult result = scoring(42L).simulate(0);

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
                MISSION, Optional.empty(), 42L);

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
            assertThat(scoring(42L).whyNotPossible()).isEmpty();
        }
    }

    @Nested
    class Seeds {

        @Test
        void sameMasterSeedAndIndex_givesTheSameResult() {
            assertThat(scoring(42L).simulate(3)).isEqualTo(scoring(42L).simulate(3));
        }

        @Test
        void eachSimulationOfAScoring_hasItsOwnSeed() {
            Scoring scoring = scoring(42L);

            long distinctSeeds = IntStream.range(0, 300).mapToLong(scoring::seedOf).distinct()
                    .count();

            assertThat(distinctSeeds).isEqualTo(300);
        }

        @Test
        void anotherMasterSeed_givesOtherSeeds() {
            assertThat(scoring(42L).seedOf(0)).isNotEqualTo(scoring(43L).seedOf(0));
        }

        @Test
        void negativeIndex_throwsIllegalArgumentException() {
            assertThatThrownBy(() -> scoring(42L).seedOf(-1))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void constructor_wreckOutsideTheSearchArea_throwsIllegalArgumentException() {
        Optional<Vector3D> outside = Optional.of(new Vector3D(4000, -1000, 100));

        assertThatThrownBy(() -> new Scoring(FLEET, MISSION, outside, 42L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("wreck");
    }
}
