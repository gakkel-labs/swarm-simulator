package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.MovementLimits;
import java.util.Objects;

/**
 * What a drone knows about itself from the start of the mission (#156): its place in the fleet
 * and how it can move. With it, a drone finds its own part of the search with no message. Its
 * chances of detection are not here: a real drone does not know them (ADR-0016).
 *
 * @param launchIndex the place of the drone in the launch order, from 0
 * @param droneCount  how many drones search in the fleet, lost drones included
 * @param movement    how the drone can move, from its data sheet
 */
public record DroneIdentity(int launchIndex, int droneCount, MovementLimits movement) {

    public DroneIdentity {
        if (launchIndex < 0 || launchIndex >= droneCount) {
            throw new IllegalArgumentException("launch index " + launchIndex
                    + " is not in a fleet of " + droneCount + " drones");
        }
        Objects.requireNonNull(movement, "movement");
    }

    /** The radius of the circle the drone makes at its cruise speed when it turns all it can. */
    public double turnRadiusMeters() {
        return movement.cruiseSpeedMetersPerSecond()
                / Math.toRadians(movement.maxTurnRateDegreesPerSecond());
    }
}
