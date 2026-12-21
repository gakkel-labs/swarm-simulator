package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;

import java.util.Objects;

/**
 * A drone that the separation rule pushes away from: where it is, and the separation radius of
 * the pair, the wider of the two swaths (#245). The radius sets how hard it pushes (#246).
 */
public record TooCloseNeighbor(Vector3D position, double separationRadiusMeters) {

    public TooCloseNeighbor {
        Objects.requireNonNull(position, "position");
        if (!(separationRadiusMeters > 0)) {
            throw new IllegalArgumentException("separationRadiusMeters must be positive");
        }
    }
}
