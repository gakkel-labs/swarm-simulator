package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.MovementLimits;
import java.util.List;
import java.util.Objects;

/**
 * What a drone knows about itself and its fleet from the start of the mission (#156): its place
 * in the fleet, how it can move, how far it hears, and how wide each drone of the fleet sees.
 * With it, a drone finds its own part of the search with no message. Its chances of detection
 * are not here: a real drone does not know them (ADR-0016).
 *
 * <p>The swath of each drone comes with the mission, not with the messages (#245): a message
 * only says the place of its sender, and the drone finds the swath of that place here.
 *
 * @param launchIndex       the place of the drone in the launch order, from 0
 * @param movement          how the drone can move, from its data sheet
 * @param modemRangeMeters  how far the acoustic modem of the drone hears the others
 * @param swathWidthsMeters how wide the search sensor of each drone of the fleet sees, in launch
 *                          order, lost drones included
 */
public record DroneIdentity(int launchIndex, MovementLimits movement, double modemRangeMeters,
                            List<Double> swathWidthsMeters) {

    public DroneIdentity {
        swathWidthsMeters = List.copyOf(swathWidthsMeters);
        if (launchIndex < 0 || launchIndex >= swathWidthsMeters.size()) {
            throw new IllegalArgumentException("launch index " + launchIndex
                    + " is not in a fleet of " + swathWidthsMeters.size() + " drones");
        }
        Objects.requireNonNull(movement, "movement");
        requirePositiveDistance("modem range", modemRangeMeters);
        for (double width : swathWidthsMeters) {
            requirePositiveDistance("swath width", width);
        }
    }

    /** How many drones search in the fleet, lost drones included. */
    public int droneCount() {
        return swathWidthsMeters.size();
    }

    /**
     * Under which distance this drone and the drone at {@code otherLaunchIndex} keep apart: the
     * wider of their two swaths (#245). Both drones of a pair find the same radius, so one never
     * chases the other.
     */
    public double separationRadiusWith(int otherLaunchIndex) {
        if (otherLaunchIndex < 0 || otherLaunchIndex >= swathWidthsMeters.size()) {
            throw new IllegalArgumentException("launch index " + otherLaunchIndex
                    + " is not in a fleet of " + swathWidthsMeters.size() + " drones");
        }
        return Math.max(swathWidthsMeters.get(launchIndex),
                swathWidthsMeters.get(otherLaunchIndex));
    }

    /** The radius of the circle the drone makes at its cruise speed when it turns all it can. */
    public double turnRadiusMeters() {
        return movement.cruiseSpeedMetersPerSecond()
                / Math.toRadians(movement.maxTurnRateDegreesPerSecond());
    }

    private static void requirePositiveDistance(String name, double meters) {
        // "!(x > 0)" also refuses NaN, which fails every comparison.
        if (!(meters > 0) || Double.isInfinite(meters)) {
            throw new IllegalArgumentException(name + " must be a distance above 0 m, got "
                    + meters);
        }
    }
}
