package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * What an evaluation tries on a mission, and how it scores it (ADR-0022, #239): the fleets,
 * each on its drone carrier, the versions of the search patterns, the number of simulations, the
 * seed and the success threshold.
 *
 * <p>The candidate fleet configurations are every fleet with every version of the search
 * patterns. A scoring is a plan with one fleet and one version. The scoring and the optimizer read the same plan, but this class only describes it:
 * {@code PlanFleets} builds the candidates, {@code Scoring} scores one, the optimizer ranks them.
 *
 * <p>A value object: no id, never changes, two plans with the same values are the same plan. The
 * models are only names here: they are checked against the drone catalog when the plan is read.
 *
 * @param fleets                  the fleets to try, each on its drone carrier
 * @param searchPatternVersions   the versions of the search patterns to try with every fleet
 * @param simulationCount         the number of scenarios each fleet configuration is scored on
 * @param seed                    the master seed of the scenarios, to replay an evaluation
 * @param successThresholdPercent the lowest mission success probability the operator accepts
 * @param safeDistanceMeters      two drones closer than this are a near-collision (#195): the
 *                                same for every fleet tried, so their swarms compare fairly
 * @param forcedLosses            the resilience test: the drones each fleet loses on purpose
 *                                (#234)
 */
public record EvaluationPlan(List<PlannedFleet> fleets,
                             List<SearchPatternVersion> searchPatternVersions,
                             int simulationCount, long seed, double successThresholdPercent,
                             double safeDistanceMeters, ForcedLossSettings forcedLosses) {

    /** How many simulations each fleet configuration gets when none is set (Step 2). */
    public static final int DEFAULT_SIMULATION_COUNT = 300;

    /** The master seed when none is set, as for the live demo. */
    public static final long DEFAULT_SEED = 42;

    /** The success threshold when none is set (#83). */
    public static final double DEFAULT_SUCCESS_THRESHOLD_PERCENT = 80.0;

    /**
     * The safe distance when none is set (#195). Our own choice, with no real source: a few
     * lengths of a drone, well under the swath that keeps two Boids drones apart (100 m for the
     * side-scan drone, #245).
     */
    public static final double DEFAULT_SAFE_DISTANCE_METERS = 10.0;

    private static final String ONE_CONFIGURATION =
            ": a scoring scores one fleet configuration, use the optimizer to compare them";

    public EvaluationPlan {
        fleets = List.copyOf(Objects.requireNonNull(fleets, "fleets"));
        if (fleets.isEmpty()) {
            throw new IllegalArgumentException("an evaluation plan needs a fleet");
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
        safeDistanceProblem(safeDistanceMeters).ifPresent(problem -> {
            throw new IllegalArgumentException("safeDistanceMeters " + problem);
        });
        Objects.requireNonNull(forcedLosses, "forcedLosses");
    }

    /** A plan with the default resilience test. */
    public EvaluationPlan(List<PlannedFleet> fleets,
                          List<SearchPatternVersion> searchPatternVersions,
                          int simulationCount, long seed, double successThresholdPercent,
                          double safeDistanceMeters) {
        this(fleets, searchPatternVersions, simulationCount, seed, successThresholdPercent,
                safeDistanceMeters, ForcedLossSettings.DEFAULT);
    }

    /** A plan with the default safe distance. */
    public EvaluationPlan(List<PlannedFleet> fleets,
                          List<SearchPatternVersion> searchPatternVersions,
                          int simulationCount, long seed, double successThresholdPercent) {
        this(fleets, searchPatternVersions, simulationCount, seed, successThresholdPercent,
                DEFAULT_SAFE_DISTANCE_METERS);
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

    /** Empty when {@code meters} is a valid safe distance, otherwise what is wrong (#195). */
    public static Optional<String> safeDistanceProblem(double meters) {
        // "!(x > 0)" also rejects NaN, which fails every comparison.
        if (!(meters > 0) || Double.isInfinite(meters)) {
            return Optional.of(PlainNumbers.of(meters)
                    + " is not valid, expected a distance in metres above 0");
        }
        return Optional.empty();
    }

    /** The number of candidate fleet configurations: every fleet with every version. */
    /**
     * Why the resilience test of this plan cannot run, or empty: a fleet must be able to lose the
     * fewest drones and keep one. A fleet too small for some cases only skips them (#234).
     */
    public Optional<String> forcedLossesProblem() {
        int minDrones = forcedLosses.minDrones();
        if (fleets.stream().anyMatch(fleet -> fleet.droneCount() > minDrones)) {
            return Optional.empty();
        }
        return Optional.of("no fleet of the plan can lose " + minDrones
                + (minDrones == 1 ? " drone" : " drones") + " and keep one: lower minDrones"
                + " or add drones");
    }

    public int configurationCount() {
        return Math.multiplyExact(fleets.size(), searchPatternVersions.size());
    }

    /** The drone carriers of the fleets, each once, in the order written. */
    public List<String> droneCarrierModels() {
        return fleets.stream().map(PlannedFleet::droneCarrierModel).distinct().toList();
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
        if (fleets.size() > 1) {
            problems.put("fleets", "has " + fleets.size() + " fleets" + ONE_CONFIGURATION);
        }
        if (searchPatternVersions.size() > 1) {
            problems.put("searchPatterns", "has " + searchPatternVersions.size() + " versions"
                    + ONE_CONFIGURATION);
        }
        return problems;
    }

    /**
     * One fleet to try: a drone carrier and the drones it carries. Each fleet names its drone
     * carrier, because a bigger ship carries more drones. A fleet of several drone carriers, or
     * of drones launched from the ship, comes with #243.
     *
     * @param droneCarrierModel the drone carrier, by its name in the drone catalog
     * @param dronesByModel     the number of drones of each model, at least 1, in the order written
     */
    public record PlannedFleet(String droneCarrierModel, Map<String, Integer> dronesByModel) {

        public PlannedFleet {
            Objects.requireNonNull(droneCarrierModel, "droneCarrierModel");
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
