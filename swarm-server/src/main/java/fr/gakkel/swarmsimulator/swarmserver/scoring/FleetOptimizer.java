package fr.gakkel.swarmsimulator.swarmserver.scoring;

import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.FleetsToTry;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.ProposedFleets;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.RatedFleet;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.ScenarioSet;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.Scoring;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * The optimizer (#83): scores each fleet to try on the same scenario set, then proposes the
 * safest, the fastest and the most economical one.
 *
 * <p>The fleets are scored one after the other; the simulations of one fleet run in parallel
 * ({@link ParallelScoring}). The results are kept in the order of the fleets and of the
 * scenarios, never in the order the threads finish: the same master seed gives the same proposals
 * (ADR-0010).
 */
public final class FleetOptimizer {

    private final ParallelScoring parallelScoring;

    public FleetOptimizer(ParallelScoring parallelScoring) {
        this.parallelScoring = Objects.requireNonNull(parallelScoring, "parallelScoring");
    }

    /** Same as {@link #optimize(FleetsToTry, Mission, ScenarioSet, double, Consumer)}. */
    public OptimizerResult optimize(FleetsToTry fleetsToTry, Mission mission,
                                    ScenarioSet scenarioSet, double successThresholdPercent) {
        return optimize(fleetsToTry, mission, scenarioSet, successThresholdPercent, rated -> { });
    }

    /**
     * Scores every fleet of {@code fleetsToTry} on {@code scenarioSet}.
     *
     * @param successThresholdPercent the lowest mission success probability the operator accepts
     * @param onFleetRated            called after each fleet, in order, to show the progress
     */
    public OptimizerResult optimize(FleetsToTry fleetsToTry, Mission mission,
                                    ScenarioSet scenarioSet, double successThresholdPercent,
                                    Consumer<RatedFleet> onFleetRated) {
        Objects.requireNonNull(onFleetRated, "onFleetRated");
        List<RatedFleet> ratedFleets = new ArrayList<>();
        for (FleetConfiguration fleet : fleetsToTry.fleets()) {
            Scoring scoring = new Scoring(fleet, mission, scenarioSet);
            RatedFleet rated = RatedFleet.of(fleet, mission, parallelScoring.simulate(scoring));
            ratedFleets.add(rated);
            onFleetRated.accept(rated);
        }
        return new OptimizerResult(ratedFleets,
                ProposedFleets.choose(ratedFleets, successThresholdPercent));
    }
}
