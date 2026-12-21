package fr.gakkel.swarmsimulator.swarmserver.scoring;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCarrierSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropPoint;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.ScenarioSet;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.Scoring;
import fr.gakkel.swarmsimulator.swarmserver.simulation.SimulationResult;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ParallelScoringTest {

    /**
     * A shallow seabed, 3 drones and 1.5 hours with a high loss risk: short runs (the first drone
     * searches until about 30 min) whose results differ by seed.
     */
    private static final Mission MISSION = new Mission(new SearchArea(2000, 2000), 115,
            LossRiskLevel.EXTREME, Optional.of(new DropPoint(1000, 1000)),
            Optional.of(Duration.ofMinutes(90)));

    private static Scoring scoring(int simulationCount) {
        FleetConfiguration fleet = FleetConfiguration.ofOneModel(
                        TestDrones.scoringDetectionDrone(), 3,
                        new SearchPatternSettings.Boids(BoidsConfig.builder().build()))
                .withDroneCarrier(new DroneCarrierSpecification("swarm-carrier", 20, 1, 1));
        return new Scoring(fleet, MISSION, ScenarioSet.draw(MISSION, simulationCount, 42L));
    }

    @Test
    void simulate_severalThreads_givesTheSameResultsInTheSameOrderAsOneByOne() {
        // Same seed, same result: the threads change the speed, never the results.
        Scoring scoring = scoring(8);
        List<SimulationResult> oneByOne = IntStream.range(0, 8).mapToObj(scoring::simulate)
                .toList();

        List<SimulationResult> parallel = new ParallelScoring(4).simulate(scoring);

        assertThat(parallel).isEqualTo(oneByOne);
    }

    @Test
    void simulate_withProgress_reportsEachEndedSimulationOnceUpToTheTotal() {
        List<Integer> doneCounts = Collections.synchronizedList(new ArrayList<>());

        new ParallelScoring(3).simulate(scoring(6), doneCounts::add);

        assertThat(doneCounts).containsExactlyInAnyOrder(1, 2, 3, 4, 5, 6);
    }

    @Test
    void simulate_progressThatFails_stillReturnsEveryResult() {
        List<SimulationResult> results = new ParallelScoring(2).simulate(scoring(3),
                doneSoFar -> {
                    throw new IllegalStateException("display closed");
                });

        assertThat(results).hasSize(3);
    }

    @Test
    void simulate_noProgress_throwsNullPointerExceptionBeforeAnySimulation() {
        assertThatThrownBy(() -> new ParallelScoring(2).simulate(scoring(3), null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void simulate_givesOneResultPerSimulation() {
        assertThat(new ParallelScoring(2).simulate(scoring(3))).hasSize(3);
    }

    @Test
    void run_anyTask_givesTheResultsInTheOrderOfTheIndexes() {
        List<Integer> squares = new ParallelScoring(3).run(5, index -> index * index,
                doneSoFar -> { });

        assertThat(squares).containsExactly(0, 1, 4, 9, 16);
    }

    @Test
    void constructor_noThread_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new ParallelScoring(0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void defaultThreadCount_leavesOneCoreForTheLiveDemo() {
        int cores = Runtime.getRuntime().availableProcessors();

        assertThat(ParallelScoring.defaultThreadCount()).isEqualTo(Math.max(1, cores - 1));
    }
}
