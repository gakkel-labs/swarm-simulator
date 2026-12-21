package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The resilience test of an evaluation plan (#234, ADR-0027): how many drones each fleet loses
 * on purpose, when, and on how many scenarios.
 *
 * @param minDrones     the fewest drones lost, at least 1
 * @param maxDrones     the most drones lost, at least minDrones
 * @param profiles      when the losses happen, each profile once
 * @param scenarioCount the scenarios of the test: fewer than a scoring, because each run with
 *                      losses is compared with its twin without loss
 */
public record ForcedLossSettings(int minDrones, int maxDrones, List<ForcedLossProfile> profiles,
                                 int scenarioCount) {

    /** 1 to 3 drones lost one after the other, on 100 scenarios. */
    public static final ForcedLossSettings DEFAULT =
            new ForcedLossSettings(1, 3, List.of(ForcedLossProfile.SPREAD), 100);

    public ForcedLossSettings {
        minDronesProblem(minDrones).ifPresent(problem -> {
            throw new IllegalArgumentException("minDrones " + problem);
        });
        maxDronesProblem(minDrones, maxDrones).ifPresent(problem -> {
            throw new IllegalArgumentException("maxDrones " + problem);
        });
        profiles = List.copyOf(Objects.requireNonNull(profiles, "profiles"));
        if (profiles.isEmpty() || new HashSet<>(profiles).size() != profiles.size()) {
            throw new IllegalArgumentException(
                    "the forced loss profiles must be one or more, each once, got " + profiles);
        }
        EvaluationPlan.simulationCountProblem(scenarioCount).ifPresent(problem -> {
            throw new IllegalArgumentException("scenarioCount " + problem);
        });
    }

    public static Optional<String> minDronesProblem(long minDrones) {
        if (minDrones < 1 || minDrones > Integer.MAX_VALUE) {
            return Optional.of(minDrones
                    + " is not valid, expected a whole number of at least 1");
        }
        return Optional.empty();
    }

    public static Optional<String> maxDronesProblem(long minDrones, long maxDrones) {
        if (maxDrones < minDrones || maxDrones > Integer.MAX_VALUE) {
            return Optional.of(maxDrones + " is not valid, expected at least minDrones ("
                    + minDrones + ")");
        }
        return Optional.empty();
    }
}
