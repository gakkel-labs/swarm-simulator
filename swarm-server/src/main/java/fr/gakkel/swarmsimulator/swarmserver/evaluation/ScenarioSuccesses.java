package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.simulation.SimulationResult;

import java.util.List;
import java.util.Objects;

/**
 * Which scenarios of a scoring a fleet succeeded, in the order of the scenario set (#83). Two
 * fleets scored on the same scenario set can then be compared scenario by scenario
 * ({@link FleetComparison}).
 *
 * <p>A value object: no id, never changes.
 *
 * @param succeeded one value per scenario, true when the mission succeeded
 */
public record ScenarioSuccesses(List<Boolean> succeeded) {

    public ScenarioSuccesses {
        succeeded = List.copyOf(Objects.requireNonNull(succeeded, "succeeded"));
    }

    /** The successes of {@code results}, with the same rule as the score. */
    public static ScenarioSuccesses of(Mission mission, List<SimulationResult> results) {
        double limitTimeSeconds = mission.limitTime()
                .orElseThrow(() -> new IllegalArgumentException(
                        "a scoring needs a mission with a limit time"))
                .toMillis() / 1000.0;
        return new ScenarioSuccesses(results.stream()
                .map(result -> Score.isSuccess(result, limitTimeSeconds))
                .toList());
    }

    public int scenarioCount() {
        return succeeded.size();
    }
}
