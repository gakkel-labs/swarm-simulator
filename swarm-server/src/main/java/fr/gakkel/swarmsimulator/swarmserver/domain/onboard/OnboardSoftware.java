package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.PlannedDrone;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;

import java.util.Objects;
import java.util.Optional;

/**
 * The software of a drone: every decision it takes by itself (#216, ADR-0016). It only gets what
 * a real drone has on board. What depends on the sea (true position, what the sensor sees, how
 * the drone really moves) is in the simulation engine.
 *
 * <p>Every drone of a simulation runs the same software. This class is the only door between the
 * engine and the decisions of a drone, so a separate computer could take its place later.
 */
public final class OnboardSoftware {

    private final SearchPattern searchPattern;
    private final AscentDecision ascentDecision;

    public OnboardSoftware(SearchPattern searchPattern, AscentDecision ascentDecision) {
        this.searchPattern = Objects.requireNonNull(searchPattern, "searchPattern");
        this.ascentDecision = Objects.requireNonNull(ascentDecision, "ascentDecision");
    }

    /** Where the drone wants to go while it searches, as a steering force. */
    public Vector3D steer(DroneKnowledge knowledge) {
        return searchPattern.steer(knowledge);
    }

    /** What the drone tells the other drones now, if anything (#233). */
    public Optional<DroneMessage> messageOf(DroneIdentity identity) {
        return searchPattern.messageOf(identity);
    }

    /**
     * True when the drone reports a contact after {@code measure}. For now every echo is a
     * contact: the sonar gives no false echo yet (#189).
     */
    public boolean reportsContact(SensorMeasure measure) {
        return measure == SensorMeasure.ECHO;
    }

    /**
     * True when the drone starts its ascent now. It uses its {@code plan}, given by the drone
     * carrier before the launch, its clock and its depth, read from its pressure sensor.
     * {@code stepSeconds} is the time until the engine asks again.
     */
    public boolean mustAscendNow(PlannedDrone plan, double depthMeters, double nowSeconds,
                                 double stepSeconds) {
        return ascentDecision.mustAscendNow(plan, depthMeters, nowSeconds, stepSeconds);
    }
}
