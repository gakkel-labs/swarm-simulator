package fr.gakkel.swarmsimulator.swarmserver.config;

import java.util.Collection;
import java.util.Locale;
import java.util.Optional;

/** Finds the name the operator surely meant when a field or a key has a typo (#161). */
final class ClosestName {

    // A name this close to a known one is surely a typing mistake: "limitTimeHour".
    private static final int MAX_TYPO_DISTANCE = 2;

    private ClosestName() {}

    /** The known name closest to {@code name}, when it is close enough to be a typo. */
    static Optional<String> among(String name, Collection<String> known) {
        String best = null;
        int bestDistance = MAX_TYPO_DISTANCE + 1;
        for (String candidate : known.stream().sorted().toList()) {
            int distance = editDistance(name.toLowerCase(Locale.ROOT),
                    candidate.toLowerCase(Locale.ROOT));
            if (distance < bestDistance) {
                best = candidate;
                bestDistance = distance;
            }
        }
        return Optional.ofNullable(best);
    }

    // Levenshtein: the fewest letters to add, remove or change to go from one word to the other.
    private static int editDistance(String from, String to) {
        int[] previous = new int[to.length() + 1];
        int[] current = new int[to.length() + 1];
        for (int column = 0; column <= to.length(); column++) {
            previous[column] = column;
        }
        for (int row = 1; row <= from.length(); row++) {
            current[0] = row;
            for (int column = 1; column <= to.length(); column++) {
                int change = from.charAt(row - 1) == to.charAt(column - 1) ? 0 : 1;
                current[column] = Math.min(Math.min(current[column - 1] + 1,
                        previous[column] + 1), previous[column - 1] + change);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[to.length()];
    }
}
