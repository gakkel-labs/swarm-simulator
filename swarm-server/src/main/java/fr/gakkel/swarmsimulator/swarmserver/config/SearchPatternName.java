package fr.gakkel.swarmsimulator.swarmserver.config;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

/** The search patterns a setting can ask for, by their names in the configuration. */
public enum SearchPatternName {
    BOIDS,
    LAWNMOWER,
    LAWNMOWER_SPREAD,
    ANT_COLONY,
    ANT_COLONY_BOIDS;

    String inSettings() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /** True for the patterns that follow the lines of the lawnmower, so take a line spacing. */
    boolean followsLines() {
        return this == LAWNMOWER || this == LAWNMOWER_SPREAD;
    }

    /** True for the ant colonies, whose drones mark a map of the places searched. */
    boolean marksTheMap() {
        return this == ANT_COLONY || this == ANT_COLONY_BOIDS;
    }

    /** @throws IllegalArgumentException when {@code value} is no search pattern, with the list */
    static SearchPatternName fromSetting(String value) {
        return Arrays.stream(values())
                .filter(pattern -> pattern.inSettings().equalsIgnoreCase(value.trim()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("unknown search pattern '" + value
                        + "', expected one of: " + Arrays.stream(values())
                                .map(SearchPatternName::inSettings)
                                .collect(Collectors.joining(", "))));
    }
}
