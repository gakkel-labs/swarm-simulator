package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * When the forced losses of a resilience run happen, as parts of the mission time of the same
 * scenario without loss (#234, ADR-0027). START, MIDDLE and END put every loss in one third of
 * the mission. SPREAD cuts the mission into one slice per lost drone and puts one loss in each:
 * failures that come one after the other.
 */
public enum ForcedLossProfile {
    START,
    MIDDLE,
    END,
    SPREAD;

    /** The profile named {@code value} in a file (case and spaces ignored). */
    public static ForcedLossProfile fromSetting(String value) {
        String name = value.trim().toUpperCase(Locale.ROOT);
        for (ForcedLossProfile profile : values()) {
            if (profile.name().equals(name)) {
                return profile;
            }
        }
        throw new IllegalArgumentException("forced loss profile '" + value
                + "' is unknown; expected one of: " + settingNames());
    }

    /** The names of the profiles in a file, as "start, middle, end, spread". */
    public static String settingNames() {
        return Arrays.stream(values())
                .map(ForcedLossProfile::settingName)
                .collect(Collectors.joining(", "));
    }

    /** The name of this profile in a file and in a report, as "spread". */
    public String settingName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
