package fr.gakkel.swarmsimulator.swarmserver.simulation;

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
 * of the run, in order, and when the mission ends. The score (#82) is computed from many of them.
 *
 * <p>A run keeps two times (ADR-0014): when the wreck is detected (the step Detect), and when the
 * mission ends, once the drones are back up and the drone carrier recovered them.
 *
 * @param end                        how and when the run ended
 * @param events                     every event of the run, in the order they happened (the last
 *                                   one is {@code end})
 * @param estimatedMissionEndSeconds when the drone carrier has recovered the last drone, in
 *                                   seconds of simulation time, or empty for a run without drone
 *                                   carrier
 * @param resourcesUsed              the drones launched and their hours in the water (#133), or
 *                                   empty for a run without drone carrier
 */
public record SimulationResult(RunEnded end, List<SimulationEvent> events,
                               OptionalDouble estimatedMissionEndSeconds,
                               Optional<ResourcesUsed> resourcesUsed) {

    public SimulationResult {
        Objects.requireNonNull(end, "end");
        events = List.copyOf(Objects.requireNonNull(events, "events"));
        Objects.requireNonNull(estimatedMissionEndSeconds, "estimatedMissionEndSeconds");
        Objects.requireNonNull(resourcesUsed, "resourcesUsed");
    }

    /** The result of a run without drone carrier: no end of the mission, no resources. */
    public SimulationResult(RunEnded end, List<SimulationEvent> events) {
        this(end, events, OptionalDouble.empty(), Optional.empty());
    }

    /**
     * The result of a fleet the drone carrier cannot run within the limit time: no simulation,
     * a run that ends at once (ADR-0014).
     */
    public static SimulationResult configurationNotPossible() {
        RunEnded end = new RunEnded(EndReason.CONFIGURATION_NOT_POSSIBLE, 0);
        return new SimulationResult(end, List.of(end));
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
    public long lostDroneCount() {
        return events.stream()
                .filter(event -> event instanceof DroneLost lost
                        && lost.cause() == LossCause.LOSS_RISK)
                .count();
    }
}
