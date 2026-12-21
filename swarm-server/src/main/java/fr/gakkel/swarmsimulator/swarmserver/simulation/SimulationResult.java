package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.CoverageMap;
import fr.gakkel.swarmsimulator.swarmserver.domain.ResourcesUsed;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.DroneLost;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.EndReason;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.LossCause;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.RunEnded;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * What one simulation of a mission gives once it has ended: how and when it ended, every event
 * of the run, in order, the coverage reached, when the mission ends, what the fleet used and how
 * the swarm behaved. The
 * score (#82) is computed from many of them.
 *
 * <p>A run keeps two times (ADR-0014): when the wreck is detected (the step Detect), and when the
 * mission ends, once the drones are back up and the drone carrier recovered them.
 *
 * @param end                        how and when the run ended
 * @param events                     every event of the run, in the order they happened (the last
 *                                   one is {@code end})
 * @param wreckPresent               whether the scenario had a wreck in the search area
 * @param coveragePercent            the share of the search area covered at the end, from 0 to
 *                                   100 (#133)
 * @param thresholdReached           when the coverage reached the threshold of the mission
 *                                   (#217), or empty if it never did
 * @param estimatedMissionEndSeconds when the drone carrier has recovered the last drone, in
 *                                   seconds of simulation time, or empty for a run without drone
 *                                   carrier
 * @param resourcesUsed              the drones launched and their hours in the water (#133), or
 *                                   empty for a run without drone carrier
 * @param swarmBehaviour             how the swarm behaved (#195), or empty for a fleet the drone
 *                                   carrier cannot run
 */
public record SimulationResult(RunEnded end, List<SimulationEvent> events,
                               boolean wreckPresent, double coveragePercent,
                               Optional<ThresholdReached> thresholdReached,
                               OptionalDouble estimatedMissionEndSeconds,
                               Optional<ResourcesUsed> resourcesUsed,
                               Optional<SwarmBehaviour> swarmBehaviour,
                               Optional<CoverageMap> coverageMap) {

    public SimulationResult {
        Objects.requireNonNull(end, "end");
        events = List.copyOf(Objects.requireNonNull(events, "events"));
        requireCoverage(coveragePercent);
        Objects.requireNonNull(thresholdReached, "thresholdReached");
        Objects.requireNonNull(estimatedMissionEndSeconds, "estimatedMissionEndSeconds");
        Objects.requireNonNull(resourcesUsed, "resourcesUsed");
        Objects.requireNonNull(swarmBehaviour, "swarmBehaviour");
        Objects.requireNonNull(coverageMap, "coverageMap");
    }

    /** A result without coverage map, as before #234. */
    public SimulationResult(RunEnded end, List<SimulationEvent> events, boolean wreckPresent,
                            double coveragePercent, Optional<ThresholdReached> thresholdReached,
                            OptionalDouble estimatedMissionEndSeconds,
                            Optional<ResourcesUsed> resourcesUsed,
                            Optional<SwarmBehaviour> swarmBehaviour) {
        this(end, events, wreckPresent, coveragePercent, thresholdReached,
                estimatedMissionEndSeconds, resourcesUsed, swarmBehaviour, Optional.empty());
    }

    /**
     * The result of a fleet the drone carrier cannot run within the limit time: no simulation,
     * a run that ends at once (ADR-0014).
     */
    public static SimulationResult configurationNotPossible(boolean wreckPresent) {
        RunEnded end = new RunEnded(EndReason.CONFIGURATION_NOT_POSSIBLE, 0);
        return new SimulationResult(end, List.of(end), wreckPresent, 0, Optional.empty(),
                OptionalDouble.empty(), Optional.empty(), Optional.empty());
    }

    // From 0 to 100.
    private static void requireCoverage(double percent) {
        // "!(x >= 0)" also rejects NaN, which fails every comparison.
        if (!(percent >= 0) || percent > 100) {
            throw new IllegalArgumentException("coverage must be from 0 to 100 %, got " + percent);
        }
    }

    /**
     * Whether the scenario is a success (problem sheet, section 4): the wreck was detected, or
     * there was none and the coverage reached its threshold. A wreck in the search area that was
     * never detected is a failure, even with the whole search area covered: the operator concludes
     * that it is not there, and is wrong.
     */
    public boolean isSuccess() {
        // A switch with no default: a new end reason must say if it can be a success.
        return switch (end.reason()) {
            case TARGET_DETECTED -> true;
            case STOP_COVERAGE_REACHED, LIMIT_TIME_REACHED, NO_DRONE_LEFT, ALL_DRONES_BACK ->
                    !wreckPresent && thresholdReached.isPresent();
            case CONFIGURATION_NOT_POSSIBLE -> false;
        };
    }

    /**
     * When the wreck was detected, in seconds of simulation time, or empty if the run did not end
     * on it. A wreck seen in the step that went past the limit time is a failure (ADR-0013), so
     * the end of the run decides, not the {@code TargetDetected} event alone.
     */
    public OptionalDouble wreckDetectedAtSeconds() {
        return end.reason() == EndReason.TARGET_DETECTED
                ? OptionalDouble.of(end.atSeconds())
                : OptionalDouble.empty();
    }

    /** How many drones the loss risk of the mission took during the run (ADR-0012). */
    /** How many drones were lost on purpose in a resilience run (#234). */
    public long forcedLossCount() {
        return events.stream()
                .filter(event -> event instanceof DroneLost lost
                        && lost.cause() == LossCause.FORCED)
                .count();
    }

    public long lostDroneCount() {
        return events.stream()
                .filter(event -> event instanceof DroneLost lost
                        && lost.cause() == LossCause.LOSS_RISK)
                .count();
    }
}
