package fr.gakkel.swarmsimulator.swarmserver.scoring;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCarrierSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCatalog;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropPoint;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan.PlannedFleet;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternVersion;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.FleetsToTry;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.PlanFleets;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.RatedFleet;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.ScenarioSet;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FleetOptimizerTest {

    /** A shallow seabed and 1.5 hours with a loss risk: short runs whose results differ. */
    private static final Mission MISSION = new Mission(new SearchArea(1000, 1000), 115,
            LossRiskLevel.HIGH, Optional.of(new DropPoint(500, 500)),
            Optional.of(Duration.ofMinutes(90)));
    private static final DroneCarrierSpecification CARRIER =
            new DroneCarrierSpecification("swarm-carrier", 20, 1, 1);

    /** 2 and 3 side-scan drones, each with Boids and two lawnmowers: 6 fleets. */
    private static final FleetsToTry FLEETS = new PlanFleets(new EvaluationPlan(
            List.of(new PlannedFleet(CARRIER.model(),
                            Map.of(TestDrones.scoringDetectionDrone().model(), 2)),
                    new PlannedFleet(CARRIER.model(),
                            Map.of(TestDrones.scoringDetectionDrone().model(), 3))),
            List.of(new SearchPatternVersion.Boids(Optional.empty(),
                            // Cohesion gathers the drones, so some come close (#246).
                            BoidsConfig.builder().cohesionWeight(1.5).build()),
                    new SearchPatternVersion.Lawnmower(Optional.empty(), Optional.empty()),
                    new SearchPatternVersion.Lawnmower(Optional.empty(), Optional.of(
                            LineSpacing.seenTwice(TestDrones.scoringDetectionDrone()
                                    .searchSensor()).orElseThrow()))),
            6, 42, 50),
            new DroneCatalog(List.of(TestDrones.scoringDetectionDrone()), List.of(CARRIER)));

    private static OptimizerResult optimize(long masterSeed) {
        return new FleetOptimizer(new ParallelScoring(4)).optimize(FLEETS, MISSION,
                ScenarioSet.draw(MISSION, 6, masterSeed), 50);
    }

    @Test
    void optimize_ratesEveryFleetInTheOrderTried() {
        OptimizerResult result = optimize(42L);

        assertThat(result.ratedFleets()).extracting(RatedFleet::fleet)
                .containsExactlyElementsOf(FLEETS.fleets());
        assertThat(result.ratedFleets()).allSatisfy(rated ->
                assertThat(rated.score().scenarioCount()).isEqualTo(6));
    }

    @Test
    void optimize_givesTheSwarmBehaviourOfEveryFleet() {
        OptimizerResult result = optimize(42L);

        // Every search pattern, not only Boids: the lawnmower is the baseline (#195).
        assertThat(result.ratedFleets()).allSatisfy(rated ->
                assertThat(rated.swarmBehaviour().runCount()).isEqualTo(6));
    }

    @Test
    void optimize_safeDistanceOfThePlan_measuresTheNearCollisions() {
        FleetsToTry boidsOnly = () -> List.of(FLEETS.fleets().getFirst());
        ScenarioSet scenarios = ScenarioSet.draw(MISSION, 2, 42L);

        RatedFleet strict = new FleetOptimizer(new ParallelScoring(2), 100)
                .optimize(boidsOnly, MISSION, scenarios, 50).ratedFleets().getFirst();
        RatedFleet lenient = new FleetOptimizer(new ParallelScoring(2), 1)
                .optimize(boidsOnly, MISSION, scenarios, 50).ratedFleets().getFirst();

        assertThat(strict.swarmBehaviour().meanNearCollisions().orElseThrow())
                .isGreaterThan(lenient.swarmBehaviour().meanNearCollisions().orElseThrow());
        assertThat(strict.score()).isEqualTo(lenient.score());
    }

    @Test
    void optimize_sameMasterSeedTwice_givesTheSameProposedFleetsAndScores() {
        // The whole run of the optimizer can be replayed (ADR-0010).
        assertThat(optimize(42L)).isEqualTo(optimize(42L));
    }

    @Test
    void optimize_fleetNotPossible_isRatedWithoutStoppingTheOthers() {
        // 10 drones need 10 x 20 min of recovery: more than the 1.5 hours of the mission.
        FleetConfiguration tooManyDrones = FleetConfiguration.ofOneModel(
                TestDrones.scoringDetectionDrone(), 10,
                FLEETS.fleets().getFirst().searchPattern()).withDroneCarrier(CARRIER);
        FleetsToTry fleets = () -> List.of(tooManyDrones, FLEETS.fleets().getFirst());

        OptimizerResult result = new FleetOptimizer(new ParallelScoring(2)).optimize(fleets,
                MISSION, ScenarioSet.draw(MISSION, 4, 42L), 50);

        assertThat(result.ratedFleets().getFirst().score().successPercent()).isZero();
        assertThat(result.ratedFleets()).hasSize(2);
    }

    @Test
    void optimize_reportsEachRatedFleetOnce() {
        List<RatedFleet> reported = new ArrayList<>();

        OptimizerResult result = new FleetOptimizer(new ParallelScoring(2)).optimize(FLEETS,
                MISSION, ScenarioSet.draw(MISSION, 2, 42L), 50, reported::add);

        assertThat(reported).isEqualTo(result.ratedFleets());
    }

    @Test
    void optimize_reportsEachFleetBeforeItsSimulationsAndCountsTheSimulationsOfAllFleets() {
        List<String> events = Collections.synchronizedList(new ArrayList<>());
        AtomicInteger mostSimulationsDone = new AtomicInteger();
        OptimizerProgress progress = new OptimizerProgress() {
            @Override
            public void fleetStarted(int fleetNumber, int fleetCount, FleetConfiguration fleet) {
                events.add("started " + fleetNumber + "/" + fleetCount);
            }

            @Override
            public void simulationsDone(int doneSoFar, int simulationCount) {
                mostSimulationsDone.accumulateAndGet(doneSoFar, Math::max);
                assertThat(simulationCount).isEqualTo(12);
            }

            @Override
            public void fleetRated(int fleetNumber, RatedFleet rated) {
                events.add("rated " + fleetNumber);
            }
        };

        new FleetOptimizer(new ParallelScoring(2)).optimize(FLEETS, MISSION,
                ScenarioSet.draw(MISSION, 2, 42L), 50, progress);

        // 6 fleets x 2 scenarios: the count goes on from one fleet to the next.
        assertThat(mostSimulationsDone).hasValue(12);
        assertThat(events).containsExactly("started 1/6", "rated 1", "started 2/6", "rated 2",
                "started 3/6", "rated 3", "started 4/6", "rated 4", "started 5/6", "rated 5",
                "started 6/6", "rated 6");
    }

    @Test
    void optimize_progressFails_ratesEveryFleetAnyway() {
        // Showing the progress must never cost a result: hours of simulations would be lost.
        OptimizerProgress failingProgress = new OptimizerProgress() {
            @Override
            public void fleetStarted(int fleetNumber, int fleetCount, FleetConfiguration fleet) {
                throw new IllegalStateException("no terminal");
            }

            @Override
            public void fleetRated(int fleetNumber, RatedFleet rated) {
                throw new IllegalStateException("no terminal");
            }
        };

        OptimizerResult result = new FleetOptimizer(new ParallelScoring(2)).optimize(FLEETS,
                MISSION, ScenarioSet.draw(MISSION, 2, 42L), 50, failingProgress);

        assertThat(result.ratedFleets()).hasSize(6);
    }

    @Test
    void optimize_fleetFails_tellsWhereItStoppedAndThrowsTheCause() {
        // A demo-only drone model cannot be scored: the second fleet stops the optimizer.
        FleetConfiguration demoFleet = FleetConfiguration.ofOneModel(
                TestDrones.builder(TestDrones.DEMO_DETECTION_DRONE).demoOnly(true).build(), 2,
                FLEETS.fleets().getFirst().searchPattern()).withDroneCarrier(CARRIER);
        FleetConfiguration goodFleet = FLEETS.fleets().getFirst();
        FleetsToTry fleets = () -> List.of(goodFleet, demoFleet, goodFleet);
        List<String> stops = new ArrayList<>();
        OptimizerProgress progress = new OptimizerProgress() {
            @Override
            public void stopped(int fleetNumber, int fleetCount, FleetConfiguration fleet,
                                List<RatedFleet> ratedSoFar, RuntimeException cause) {
                stops.add(fleetNumber + "/" + fleetCount + " " + (fleet == demoFleet) + " "
                        + ratedSoFar.size() + " " + cause.getClass().getSimpleName());
            }
        };

        assertThatThrownBy(() -> new FleetOptimizer(new ParallelScoring(2)).optimize(fleets,
                MISSION, ScenarioSet.draw(MISSION, 2, 42L), 50, progress))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("live demo");
        assertThat(stops).containsExactly("2/3 true 1 IllegalArgumentException");
    }
}
