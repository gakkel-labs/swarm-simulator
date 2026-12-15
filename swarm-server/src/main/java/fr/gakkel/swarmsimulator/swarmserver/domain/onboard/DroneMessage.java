package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

/**
 * A short message a drone sends to the others while it searches (#233, ADR-0019). A few bytes,
 * so it fits even in a slow acoustic modem. For now every searching drone hears every message at
 * once; the real modem (#180) will add delays and losses in the engine only.
 *
 * <p>The list is sealed: each search pattern sends its own kind of message, and a drone only
 * reads the kinds it knows.
 */
public sealed interface DroneMessage {

    /** The place of the sender in the launch order, from 0. */
    int senderLaunchIndex();

    /**
     * Where the middle of the strip of the sender is, for the spread lawnmower (#233).
     *
     * <p>A value object: no id of its own, never changes.
     *
     * @param senderLaunchIndex     the place of the sender in the launch order, from 0
     * @param stripCenterEastMeters the middle of the strip of the sender, from the west side
     */
    record StripCenter(int senderLaunchIndex, double stripCenterEastMeters)
            implements DroneMessage {

        public StripCenter {
            requireSender(senderLaunchIndex);
            if (!Double.isFinite(stripCenterEastMeters)) {
                throw new IllegalArgumentException(
                        "strip center must be a finite distance, got " + stripCenterEastMeters);
            }
        }
    }

    /**
     * Where the sender thinks it is, for the ant colony (#157): the others mark what it saw
     * between two of its positions. Two numbers and an index, about 5 bytes.
     *
     * <p>A value object: no id of its own, never changes.
     *
     * @param senderLaunchIndex the place of the sender in the launch order, from 0
     * @param eastMeters        its distance from the west side of the search area
     * @param northMeters       its distance from the south side of the search area
     */
    record Position(int senderLaunchIndex, double eastMeters, double northMeters)
            implements DroneMessage {

        public Position {
            requireSender(senderLaunchIndex);
            if (!Double.isFinite(eastMeters) || !Double.isFinite(northMeters)) {
                throw new IllegalArgumentException("a position must be finite, got "
                        + eastMeters + ", " + northMeters);
            }
        }
    }

    private static void requireSender(int senderLaunchIndex) {
        if (senderLaunchIndex < 0) {
            throw new IllegalArgumentException(
                    "launch index must be >= 0, got " + senderLaunchIndex);
        }
    }
}
