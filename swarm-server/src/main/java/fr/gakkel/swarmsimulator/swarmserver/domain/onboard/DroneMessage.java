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

    private static void requireSender(int senderLaunchIndex) {
        if (senderLaunchIndex < 0) {
            throw new IllegalArgumentException(
                    "launch index must be >= 0, got " + senderLaunchIndex);
        }
    }
}
