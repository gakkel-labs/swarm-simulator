package fr.gakkel.swarmsimulator.swarmserver.scoring;

import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.FleetsToTry;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.ProposedFleets;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.RatedFleet;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.ScenarioSet;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.Scoring;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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

    private static final Logger LOG = LoggerFactory.getLogger(FleetOptimizer.class);

    private final ParallelScoring parallelScoring;
    private final double safeDistanceMeters;

    /** An optimizer that measures the near-collisions with the default safe distance. */
    public FleetOptimizer(ParallelScoring parallelScoring) {
        this(parallelScoring, EvaluationPlan.DEFAULT_SAFE_DISTANCE_METERS);
    }

    /**
     * An optimizer that measures the near-collisions of every fleet with the safe distance of the
     * evaluation plan (#195).
     *
     * @throws IllegalArgumentException if the safe distance is not a distance above 0
     */
    public FleetOptimizer(ParallelScoring parallelScoring, double safeDistanceMeters) {
        this.parallelScoring = Objects.requireNonNull(parallelScoring, "parallelScoring");
        EvaluationPlan.safeDistanceProblem(safeDistanceMeters).ifPresent(problem -> {
            throw new IllegalArgumentException("safe distance " + problem);
        });
        this.safeDistanceMeters = safeDistanceMeters;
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
        return optimize(fleetsToTry, mission, scenarioSet, successThresholdPercent,
                new OptimizerProgress() {
                    @Override
                    public void fleetRated(int fleetNumber, RatedFleet rated) {
                        onFleetRated.accept(rated);
                    }
                });
    }

    /**
     * Scores every fleet of {@code fleetsToTry} on {@code scenarioSet}, and tells
     * {@code progress} each fleet and each simulation as they come (#231).
     *
     * @param successThresholdPercent the lowest mission success probability the operator accepts
     */
    public OptimizerResult optimize(FleetsToTry fleetsToTry, Mission mission,
                                    ScenarioSet scenarioSet, double successThresholdPercent,
                                    OptimizerProgress progress) {
        Objects.requireNonNull(progress, "progress");
        List<FleetConfiguration> fleets = fleetsToTry.fleets();
        int simulationCount = fleets.size() * scenarioSet.size();
        List<RatedFleet> ratedFleets = new ArrayList<>();
        for (FleetConfiguration fleet : fleets) {
            int fleetNumber = ratedFleets.size() + 1;
            // The simulations of the fleets before this one: the count goes on from there.
            int doneBefore = ratedFleets.size() * scenarioSet.size();
            showProgress(() -> progress.fleetStarted(fleetNumber, fleets.size(), fleet));
            RatedFleet rated;
            try {
                Scoring scoring = new Scoring(fleet, mission, scenarioSet, safeDistanceMeters);
                rated = RatedFleet.of(fleet, mission, parallelScoring.simulate(scoring,
                        doneInFleet -> progress.simulationsDone(doneBefore + doneInFleet,
                                simulationCount)));
            } catch (RuntimeException cause) {
                List<RatedFleet> ratedSoFar = List.copyOf(ratedFleets);
                showProgress(() -> progress.stopped(fleetNumber, fleets.size(), fleet,
                        ratedSoFar, cause));
                throw cause;
            }
            ratedFleets.add(rated);
            showProgress(() -> progress.fleetRated(fleetNumber, rated));
        }
        return new OptimizerResult(ratedFleets,
                ProposedFleets.choose(ratedFleets, successThresholdPercent));
    }

    // Showing the progress must never cost a result, as in ParallelScoring.
    private static void showProgress(Runnable showing) {
        try {
            showing.run();
        } catch (RuntimeException progressError) {
            LOG.warn("Progress of the optimizer not shown: {}", progressError.toString());
        }
    }
}
