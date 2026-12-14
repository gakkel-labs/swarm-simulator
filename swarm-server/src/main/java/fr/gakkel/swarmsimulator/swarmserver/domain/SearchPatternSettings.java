package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.util.List;
import java.util.Objects;

/**
 * The search pattern chosen in a fleet configuration, with its own settings. It says which
 * pattern and how it is tuned; the simulation builds a new {@code SearchPattern} from it for
 * each run, with a random generator taken from that run's seed.
 *
 * <p>The list is sealed: when a new pattern is added (ant colony...), the compiler
 * shows every {@code switch} that must handle it.
 */
public sealed interface SearchPatternSettings {

    /** Free flocking, tuned by the Boids weights and radii. */
    record Boids(BoidsConfig config) implements SearchPatternSettings {

        public Boids {
            Objects.requireNonNull(config, "config");
        }
    }

    /**
     * Parallel lines, back and forth (#156, ADR-0017).
     *
     * @param lineSpacing the distances between the lines
     */
    record Lawnmower(LineSpacing lineSpacing) implements SearchPatternSettings {

        public Lawnmower {
            Objects.requireNonNull(lineSpacing, "lineSpacing");
        }

        /**
         * The default lawnmower for these drones. With several models, it takes the smallest of
         * each distance, so the lines are never too far apart for one of them. Two side-scan
         * sonars with very different blind gaps may still need a spacing chosen by hand.
         */
        public static Lawnmower fittedTo(List<DroneGroup> droneGroups) {
            return new Lawnmower(droneGroups.stream()
                    .map(group -> LineSpacing.forSensor(group.specification().searchSensor()))
                    .reduce(LineSpacing::closest)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "a lawnmower needs at least one drone group")));
        }
    }
}
