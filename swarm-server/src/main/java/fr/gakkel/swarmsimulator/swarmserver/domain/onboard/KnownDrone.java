package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.Motion;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import java.util.Objects;

/**
 * Another drone of the fleet, as this drone knows it (#245): its place in the launch order, and
 * where it is and how fast it goes. The place is the one a position message carries; with it,
 * the drone finds the swath of that drone in its {@link DroneIdentity}.
 *
 * <p>A value object: no id of its own, never changes.
 *
 * @param launchIndex the place of the other drone in the launch order, from 0
 * @param motion      where the other drone is, and its speed
 */
public record KnownDrone(int launchIndex, Motion motion) {

    public KnownDrone {
        if (launchIndex < 0) {
            throw new IllegalArgumentException("launch index must be >= 0, got " + launchIndex);
        }
        Objects.requireNonNull(motion, "motion");
    }

    public Vector3D position() {
        return motion.position();
    }
}
