package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.math.BigDecimal;

/**
 * Where the drone carrier drops the swarm, at the surface: the first step of a fleet, "Drop"
 * (glossary). In metres from the south-west corner of the search area, like the search area
 * itself (ADR-0007). The drones dive straight down from it in Step 2 (#178); several drop points
 * come with #198, the drift of the current with #199.
 *
 * <p>A value object: no id, never changes.
 *
 * @param eastMeters  the distance to the East of the south-west corner
 * @param northMeters the distance to the North of the south-west corner
 */
public record DropPoint(double eastMeters, double northMeters) {

    public DropPoint {
        requireFinite(eastMeters, "east");
        requireFinite(northMeters, "north");
    }

    /** True when the point is inside {@code searchArea}, or on its edge. */
    public boolean isIn(SearchArea searchArea) {
        return eastMeters >= 0 && eastMeters <= searchArea.widthEastMeters()
                && northMeters >= 0 && northMeters <= searchArea.lengthNorthMeters();
    }

    /** For logs and messages: "east 3500 m, north 2500 m". */
    @Override
    public String toString() {
        return "east " + meters(eastMeters) + " m, north " + meters(northMeters) + " m";
    }

    private static String meters(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    private static void requireFinite(double meters, String name) {
        if (!Double.isFinite(meters)) {
            throw new IllegalArgumentException(
                    "drop point " + name + " must be a finite number of metres, got " + meters);
        }
    }
}
