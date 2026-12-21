package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.MovementLimits;
import java.util.Collections;
import java.util.List;

/**
 * Drone identities shared by the tests: a fleet of side-scan drones of the catalog, a 1 km modem
 * and a 100 m swath each (#245), so each test does not repeat them.
 */
public final class TestIdentities {

    public static final double MODEM_RANGE_METERS = 1000.0;
    public static final double SWATH_WIDTH_METERS = 100.0;

    private TestIdentities() {}

    /** The drone at {@code launchIndex} in a fleet of {@code droneCount} side-scan drones. */
    public static DroneIdentity of(int launchIndex, int droneCount, MovementLimits movement) {
        return new DroneIdentity(launchIndex, movement, MODEM_RANGE_METERS,
                sameSwath(droneCount));
    }

    /** The swath of each of {@code droneCount} side-scan drones. */
    public static List<Double> sameSwath(int droneCount) {
        return Collections.nCopies(Math.max(droneCount, 0), SWATH_WIDTH_METERS);
    }
}
