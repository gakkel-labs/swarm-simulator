package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Function;

/**
 * The three fleets that the optimizer proposes to the operator (#83, problem-find-a-wreck,
 * section 8): among the fleets that reach the success threshold, the safest (best mission success
 * probability), the fastest (shortest estimated time) and the most economical (fewest hours of
 * drones in the water). On a tie, the fleet that loses fewer detection drones, then the first one
 * tried. The same fleet can be proposed more than once.
 *
 * <p>When no fleet reaches the threshold, there is nothing to propose: only the safest fleet is
 * given, so the operator sees how far the mission is from the threshold.
 *
 * <p>A value object: no id, never changes.
 *
 * @param safest           the safest fleet, even when it does not reach the threshold
 * @param fastest          the fastest fleet, empty when no fleet reaches the threshold
 * @param mostEconomical   the most economical fleet, empty when no fleet reaches the threshold
 * @param thresholdReached true when at least one fleet reaches the threshold
 */
public record ProposedFleets(RatedFleet safest, Optional<RatedFleet> fastest,
                             Optional<RatedFleet> mostEconomical, boolean thresholdReached) {

    private static final Comparator<RatedFleet> FEWER_LOST_DRONES =
            Comparator.comparingDouble(rated -> rated.score().meanLostDrones());

    public ProposedFleets {
        Objects.requireNonNull(safest, "safest");
        Objects.requireNonNull(fastest, "fastest");
        Objects.requireNonNull(mostEconomical, "mostEconomical");
    }

    /**
     * Chooses among {@code fleets}, in the order they were tried.
     *
     * @param successThresholdPercent the lowest mission success probability the operator
     *                                accepts, above 0 and up to 100
     */
    public static ProposedFleets choose(List<RatedFleet> fleets, double successThresholdPercent) {
        Objects.requireNonNull(fleets, "fleets");
        if (fleets.isEmpty()) {
            throw new IllegalArgumentException("the optimizer needs at least one fleet");
        }
        // "!(x > 0)" also refuses NaN, which fails every comparison.
        if (!(successThresholdPercent > 0) || successThresholdPercent > 100) {
            throw new IllegalArgumentException("the success threshold must be above 0 and up to"
                    + " 100 %, got " + successThresholdPercent);
        }
        Comparator<RatedFleet> safestFirst = Comparator
                .comparingDouble((RatedFleet rated) -> -rated.score().successPercent())
                .thenComparing(FEWER_LOST_DRONES);
        List<RatedFleet> reachingThreshold = fleets.stream()
                .filter(rated -> rated.score().successPercent() >= successThresholdPercent)
                .toList();
        if (reachingThreshold.isEmpty()) {
            return new ProposedFleets(first(fleets, safestFirst).orElseThrow(), Optional.empty(),
                    Optional.empty(), false);
        }
        return new ProposedFleets(first(reachingThreshold, safestFirst).orElseThrow(),
                smallest(reachingThreshold, rated -> rated.score().estimatedTimeSeconds()),
                smallest(reachingThreshold, rated -> rated.score().meanHoursInWater()), true);
    }

    // A fleet with no value (no success, no drone launched) is never the smallest.
    private static Optional<RatedFleet> smallest(List<RatedFleet> fleets,
                                                 Function<RatedFleet, OptionalDouble> value) {
        Comparator<RatedFleet> smallestFirst = Comparator
                .comparingDouble((RatedFleet rated) -> value.apply(rated).getAsDouble())
                .thenComparing(FEWER_LOST_DRONES);
        return first(fleets.stream().filter(rated -> value.apply(rated).isPresent()).toList(),
                smallestFirst);
    }

    // Stream.min keeps the first of equal fleets, so a perfect tie goes to the first one tried.
    private static Optional<RatedFleet> first(List<RatedFleet> fleets,
                                              Comparator<RatedFleet> order) {
        return fleets.stream().min(order);
    }
}
