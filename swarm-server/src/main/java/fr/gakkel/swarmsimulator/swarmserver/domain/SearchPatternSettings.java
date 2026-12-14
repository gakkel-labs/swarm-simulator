package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.util.Comparator;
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
         * The default lawnmower for these drones: the spacing that fits the sensor with the
         * shortest range, so no drone of the fleet leaves a gap.
         */
        public static Lawnmower fittedTo(List<DroneGroup> droneGroups) {
            SearchSensor shortestRange = droneGroups.stream()
                    .map(group -> group.specification().searchSensor())
                    .min(Comparator.comparingDouble(SearchSensor::maxRangeMeters))
                    .orElseThrow(() -> new IllegalArgumentException(
                            "a lawnmower needs at least one drone group"));
            return new Lawnmower(LineSpacing.forSensor(shortestRange));
        }
    }
}
