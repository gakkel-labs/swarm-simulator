package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * What an evaluation tries on a mission, and how it scores it (ADR-0022, #239): the drone
 * carriers, each with its own fleets, the versions of the search patterns, the number of
 * simulations, the seed and the success threshold.
 *
 * <p>The candidate fleet configurations are every fleet of every drone carrier, each with every
 * version of the search patterns. A scoring is a plan with one drone carrier, one fleet and one
 * version. The scoring and the optimizer read the same plan, but this class only describes it:
 * {@link PlanFleets} builds the candidates, {@link Scoring} scores one, the optimizer ranks them.
 *
 * <p>A value object: no id, never changes, two plans with the same values are the same plan. The
 * models are only names here: they are checked against the drone catalog when the plan is read.
 *
 * @param droneCarriers           the drone carriers to try, each with the fleets it carries
 * @param searchPatternVersions   the versions of the search patterns to try with every fleet
 * @param simulationCount         the number of scenarios each fleet configuration is scored on
 * @param seed                    the master seed of the scenarios, to replay an evaluation
 * @param successThresholdPercent the lowest mission success probability the operator accepts
 */
public record EvaluationPlan(List<CarrierFleets> droneCarriers,
                             List<SearchPatternVersion> searchPatternVersions,
                             int simulationCount, long seed, double successThresholdPercent) {

    /** How many simulations each fleet configuration gets when none is set (Step 2). */
    public static final int DEFAULT_SIMULATION_COUNT = 300;

    /** The master seed when none is set, as for the live demo. */
    public static final long DEFAULT_SEED = 42;

    /** The success threshold when none is set (#83). */
    public static final double DEFAULT_SUCCESS_THRESHOLD_PERCENT = 80.0;

    private static final String ONE_CONFIGURATION =
            ": a scoring scores one fleet configuration, use the optimizer to compare them";

    public EvaluationPlan {
        droneCarriers = List.copyOf(Objects.requireNonNull(droneCarriers, "droneCarriers"));
        if (droneCarriers.isEmpty()) {
            throw new IllegalArgumentException("an evaluation plan needs a drone carrier");
        }
        searchPatternVersions = List.copyOf(
                Objects.requireNonNull(searchPatternVersions, "searchPatternVersions"));
        if (searchPatternVersions.isEmpty()) {
            throw new IllegalArgumentException("an evaluation plan needs a search pattern");
        }
        simulationCountProblem(simulationCount).ifPresent(problem -> {
            throw new IllegalArgumentException("simulationCount " + problem);
        });
        successThresholdProblem(successThresholdPercent).ifPresent(problem -> {
            throw new IllegalArgumentException("successThresholdPercent " + problem);
        });
    }

    /** Empty when {@code count} is a valid number of simulations, otherwise what is wrong. */
    public static Optional<String> simulationCountProblem(long count) {
        if (count < 1 || count > Integer.MAX_VALUE) {
            return Optional.of(count + " is not valid, expected a whole number of at least 1");
        }
        return Optional.empty();
    }

    /** Empty when {@code percent} is a valid success threshold, otherwise what is wrong. */
    public static Optional<String> successThresholdProblem(double percent) {
        // "!(x > 0)" also rejects NaN, which fails every comparison.
        if (!(percent > 0) || percent > 100) {
            return Optional.of(percent
                    + " is not valid, expected a percentage above 0 and up to 100");
        }
        return Optional.empty();
    }

    /** The number of candidate fleet configurations: every fleet with every version. */
    public int configurationCount() {
        int fleetCount = droneCarriers.stream().mapToInt(carrier -> carrier.fleets().size()).sum();
        return Math.multiplyExact(fleetCount, searchPatternVersions.size());
    }

    /** The number of simulations of the whole plan. */
    public long totalSimulationCount() {
        return (long) configurationCount() * simulationCount;
    }

    /**
     * Why this plan is not one fleet configuration, for a scoring: for each list with more than
     * one value, its field and what is wrong; empty when the plan is one configuration.
     */
    public Map<String, String> singleConfigurationProblems() {
        Map<String, String> problems = new LinkedHashMap<>();
        if (droneCarriers.size() > 1) {
            problems.put("droneCarriers", "has " + droneCarriers.size() + " drone carriers"
                    + ONE_CONFIGURATION);
        }
        for (int index = 0; index < droneCarriers.size(); index++) {
            int fleetCount = droneCarriers.get(index).fleets().size();
            if (fleetCount > 1) {
                problems.put("droneCarriers[" + index + "].fleets", "has " + fleetCount
                        + " fleets" + ONE_CONFIGURATION);
            }
        }
        if (searchPatternVersions.size() > 1) {
            problems.put("searchPatterns", "has " + searchPatternVersions.size() + " versions"
                    + ONE_CONFIGURATION);
        }
        return problems;
    }

    /**
     * A drone carrier and the fleets to try on it: each carrier has its own fleets, because a
     * bigger ship carries more drones.
     *
     * @param droneCarrierModel the drone carrier, by its name in the drone catalog
     * @param fleets            the fleets it carries, at least one
     */
    public record CarrierFleets(String droneCarrierModel, List<PlannedFleet> fleets) {

        public CarrierFleets {
            Objects.requireNonNull(droneCarrierModel, "droneCarrierModel");
            fleets = List.copyOf(Objects.requireNonNull(fleets, "fleets"));
            if (fleets.isEmpty()) {
                throw new IllegalArgumentException(
                        "drone carrier '" + droneCarrierModel + "' needs at least one fleet");
            }
        }
    }

    /**
     * The drones of one fleet: for each drone model, by its name, how many drones.
     *
     * @param dronesByModel the number of drones of each model, at least 1, in the order written
     */
    public record PlannedFleet(Map<String, Integer> dronesByModel) {

        public PlannedFleet {
            Objects.requireNonNull(dronesByModel, "dronesByModel");
            if (dronesByModel.isEmpty()) {
                throw new IllegalArgumentException("a fleet needs at least one drone model");
            }
            dronesByModel.forEach((model, count) -> {
                if (count < 1) {
                    throw new IllegalArgumentException("drone model '" + model
                            + "' needs at least 1 drone, got " + count);
                }
            });
            // A copy that keeps the order: drones are created model by model (ADR-0010).
            dronesByModel = Collections.unmodifiableMap(new LinkedHashMap<>(dronesByModel));
        }

        /** The number of drones of every model together. */
        public int droneCount() {
            return Math.toIntExact(dronesByModel.values().stream()
                    .mapToLong(Integer::longValue).sum());
        }
    }
}
