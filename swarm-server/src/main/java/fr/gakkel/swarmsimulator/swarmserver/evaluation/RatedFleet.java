package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.simulation.SimulationResult;

import java.util.List;
import java.util.Objects;

/**
 * A fleet tried by the optimizer, with its score, the scenarios it succeeded (#83) and how its
 * swarm behaved (#195). Only these are kept, not every simulation result: the optimizer tries
 * many fleets.
 *
 * <p>A value object: no id, never changes.
 *
 * @param fleet     the fleet tried
 * @param score     its score on the scenario set
 * @param successes      which scenarios it succeeded, to compare it with another fleet
 * @param swarmBehaviour how its swarm behaved, next to the score: it never changes it
 */
public record RatedFleet(FleetConfiguration fleet, Score score, ScenarioSuccesses successes,
                         SwarmBehaviourSummary swarmBehaviour) {

    public RatedFleet {
        Objects.requireNonNull(fleet, "fleet");
        Objects.requireNonNull(score, "score");
        Objects.requireNonNull(successes, "successes");
        Objects.requireNonNull(swarmBehaviour, "swarmBehaviour");
    }

    /** Rates {@code fleet} from the results of its scoring on {@code mission}. */
    public static RatedFleet of(FleetConfiguration fleet, Mission mission,
                                List<SimulationResult> results) {
        return new RatedFleet(fleet, Score.of(mission, results),
                ScenarioSuccesses.of(mission, results), SwarmBehaviourSummary.of(results));
    }

    /** This fleet compared with {@code other}, scenario by scenario. */
    public FleetComparison comparedWith(RatedFleet other) {
        return FleetComparison.of(successes, other.successes);
    }
}
