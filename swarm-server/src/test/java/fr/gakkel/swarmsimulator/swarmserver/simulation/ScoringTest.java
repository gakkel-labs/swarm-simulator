package fr.gakkel.swarmsimulator.swarmserver.simulation;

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
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScoringTest {

    private static final SearchArea SEARCH_AREA = new SearchArea(3000, 5000);
    private static final FleetConfiguration FLEET_WITHOUT_CARRIER = FleetConfiguration.ofOneModel(
            TestDrones.scoringDetectionDrone(), 10,
            new SearchPatternSettings.Boids(BoidsConfig.builder().build()));
    private static final FleetConfiguration FLEET = FLEET_WITHOUT_CARRIER.withDroneCarrier(
            new DroneCarrierSpecification("swarm-carrier", 20, 1, 1));
    /** A 10-minute limit time, so a simulation takes 600 steps. */
    private static final Mission MISSION = new Mission(SEARCH_AREA, 1000, LossRiskLevel.NONE,
            Optional.of(new DropPoint(1500, 2500)), Optional.of(Duration.ofMinutes(10)));

    private static Scoring scoring(long masterSeed) {
        return new Scoring(FLEET, MISSION, Optional.empty(), masterSeed);
    }

    @Test
    void limitTime_shorterThanTheEnergyOfTheDrones_isTheLimitTimeOfTheMission() {
        assertThat(scoring(42L).limitTimeSeconds()).isEqualTo(600.0);
    }

    @Test
    void limitTime_longerThanTheEnergyOfTheDrones_stopsWhenTheReserveIsReached() {
        // Until the drones come back up on their own (second part of #178), a simulation must
        // not search longer than the energy allows: 16 h less the 15 % reserve = 13.6 h.
        Mission oneDay = new Mission(SEARCH_AREA, 1000, LossRiskLevel.NONE, MISSION.dropPoint(),
                Optional.of(Duration.ofHours(24)));

        Scoring scoring = new Scoring(FLEET, oneDay, Optional.empty(), 42L);

        assertThat(scoring.limitTimeSeconds()).isEqualTo(13.6 * 3600);
    }

    @Nested
    class WhatAScoringNeeds {

        @Test
        void constructor_missionWithoutLimitTime_throwsIllegalArgumentException() {
            Mission noLimitTime = new Mission(SEARCH_AREA, 1000, LossRiskLevel.NONE,
                    MISSION.dropPoint(), Optional.empty());

            assertThatThrownBy(() -> new Scoring(FLEET, noLimitTime, Optional.empty(), 42L))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("limit time");
        }

        @Test
        void constructor_missionWithoutDropPoint_throwsIllegalArgumentException() {
            Mission noDropPoint = new Mission(SEARCH_AREA, 1000, LossRiskLevel.NONE,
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
    void simulate_noWreck_endsAtTheLimitTimeWithScoringSteps() {
        SimulationResult result = scoring(42L).simulate(0);

        assertThat(result.end().reason()).isEqualTo(EndReason.LIMIT_TIME_REACHED);
        assertThat(result.end().atSeconds()).isEqualTo(600.0);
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
