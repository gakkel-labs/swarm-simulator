package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.EndReason;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.RunEnded;
import fr.gakkel.swarmsimulator.swarmserver.simulation.SimulationResult;
import fr.gakkel.swarmsimulator.swarmserver.simulation.SwarmBehaviour;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class SwarmBehaviourSummaryTest {

    private static SimulationResult runWith(SwarmBehaviour behaviour) {
        RunEnded end = new RunEnded(EndReason.ALL_DRONES_BACK, 3600);
        return new SimulationResult(end, List.of(end), false, 90, Optional.empty(),
                OptionalDouble.empty(), Optional.empty(), Optional.of(behaviour));
    }

    private static SwarmBehaviour behaviour(double neighbourMeters, int nearCollisions,
                                            double droneHours, double spreadMeters,
                                            double overlapPercent) {
        return new SwarmBehaviour(OptionalDouble.of(neighbourMeters), nearCollisions,
                droneHours, OptionalDouble.of(spreadMeters), overlapPercent);
    }

    @Test
    void of_twoRuns_givesTheMeanOfEachValue() {
        // Arrange
        List<SimulationResult> results = List.of(runWith(behaviour(20, 2, 10, 100, 10)),
                runWith(behaviour(40, 4, 30, 300, 30)));

        // Act
        SwarmBehaviourSummary summary = SwarmBehaviourSummary.of(results);

        // Assert
        assertThat(summary.runCount()).isEqualTo(2);
        assertThat(summary.meanNeighbourDistanceMeters().getAsDouble())
                .isCloseTo(30, within(1e-9));
        assertThat(summary.meanNearCollisions().getAsDouble()).isCloseTo(3, within(1e-9));
        assertThat(summary.meanSpreadMeters().getAsDouble()).isCloseTo(200, within(1e-9));
        assertThat(summary.meanOverlapPercent().getAsDouble()).isCloseTo(20, within(1e-9));
    }

    @Test
    void of_twoRuns_givesTheNearCollisionsOfAllTheDroneHoursTogether() {
        // Arrange: 6 near-collisions in 40 drone-hours, not the mean of 0.2 and 0.13.
        List<SimulationResult> results = List.of(runWith(behaviour(20, 2, 10, 100, 10)),
                runWith(behaviour(40, 4, 30, 300, 30)));

        // Act
        SwarmBehaviourSummary summary = SwarmBehaviourSummary.of(results);

        // Assert
        assertThat(summary.nearCollisionsPerDroneHour().getAsDouble())
                .isCloseTo(6.0 / 40, within(1e-9));
    }

    @Test
    void of_configurationNotPossible_countsNoRun() {
        // Act
        SwarmBehaviourSummary summary =
                SwarmBehaviourSummary.of(List.of(SimulationResult.configurationNotPossible(true)));

        // Assert
        assertThat(summary.runCount()).isZero();
        assertThat(summary.meanNearCollisions()).isEmpty();
        assertThat(summary.nearCollisionsPerDroneHour()).isEmpty();
        assertThat(summary.describe()).contains("no simulation ran");
    }

    @Test
    void describe_givesEachValueWithItsUnit() {
        // Arrange
        SwarmBehaviourSummary summary =
                SwarmBehaviourSummary.of(List.of(runWith(behaviour(23.45, 3, 10, 120, 12.5))));

        // Act
        String line = summary.describe();

        // Assert
        assertThat(line).contains("1 simulations", "closest neighbour 23.5 m",
                "near-collisions 3.0 per simulation, 0.30 per drone-hour", "spread 120.0 m",
                "overlap 12.5 %");
    }

    @Test
    void of_noResult_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> SwarmBehaviourSummary.of(List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
