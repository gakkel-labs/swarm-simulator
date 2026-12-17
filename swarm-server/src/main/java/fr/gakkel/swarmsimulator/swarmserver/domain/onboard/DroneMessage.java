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
     * The leg the sender starts, for the ant colony (#157, ADR-0020): from where it thinks it is,
     * to where it wants to go. It also tells that its leg before is done, from the start of that
     * leg to the start of this one. About 10 bytes: the index, the number of the leg, and two
     * points to the metre.
     *
     * <p>A value object: no id of its own, never changes.
     *
     * @param senderLaunchIndex the place of the sender in the launch order, from 0
     * @param sequence          the number of the leg for this sender, from 0: a gap shows a lost
     *                          announcement
     * @param fromEastMeters    where the leg starts, from the west side of the search area
     * @param fromNorthMeters   where the leg starts, from the south side
     * @param toEastMeters      where the leg ends, from the west side
     * @param toNorthMeters     where the leg ends, from the south side
     */
    record Leg(int senderLaunchIndex, int sequence, double fromEastMeters,
               double fromNorthMeters, double toEastMeters, double toNorthMeters)
            implements DroneMessage {

        public Leg {
            requireSender(senderLaunchIndex);
            if (sequence < 0) {
                throw new IllegalArgumentException("the sequence must be >= 0, got " + sequence);
            }
            if (!Double.isFinite(fromEastMeters) || !Double.isFinite(fromNorthMeters)
                    || !Double.isFinite(toEastMeters) || !Double.isFinite(toNorthMeters)) {
                throw new IllegalArgumentException("a leg must have finite ends, got ("
                        + fromEastMeters + ", " + fromNorthMeters + ") to (" + toEastMeters
                        + ", " + toNorthMeters + ")");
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
