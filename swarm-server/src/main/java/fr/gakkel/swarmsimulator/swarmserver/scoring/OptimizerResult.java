package fr.gakkel.swarmsimulator.swarmserver.scoring;

import fr.gakkel.swarmsimulator.swarmserver.evaluation.ProposedFleets;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.RatedFleet;

import java.util.List;
import java.util.Objects;

/**
 * What a run of the optimizer gives (#83): every fleet tried with its score, in the order tried,
 * and the fleets proposed to the operator.
 *
 * @param ratedFleets every fleet tried, in the order tried
 * @param proposed    the safest, the fastest and the most economical fleet
 */
public record OptimizerResult(List<RatedFleet> ratedFleets, ProposedFleets proposed) {

    public OptimizerResult {
        ratedFleets = List.copyOf(Objects.requireNonNull(ratedFleets, "ratedFleets"));
        Objects.requireNonNull(proposed, "proposed");
    }
}
