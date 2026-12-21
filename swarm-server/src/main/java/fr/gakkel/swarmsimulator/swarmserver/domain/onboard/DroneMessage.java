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
     * @param senderLaunchIndex       the place of the sender in the launch order, from 0
     * @param stripCenterAcrossMeters the middle of the strip of the sender, across the lines (see
     *                                {@link KnownStrips})
     */
    record StripCenter(int senderLaunchIndex, double stripCenterAcrossMeters)
            implements DroneMessage {

        public StripCenter {
            requireSender(senderLaunchIndex);
            if (!Double.isFinite(stripCenterAcrossMeters)) {
                throw new IllegalArgumentException(
                        "strip center must be a finite distance, got " + stripCenterAcrossMeters);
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

    /**
     * Where the sender is and how fast it goes, sent at a fixed interval, for the ant colony +
     * Boids (#159, ADR-0021). A Boids drone does not plan its legs: its heading changes at every
     * step, so it cannot announce where it goes, only where it is and its velocity. About 10
     * bytes: the index, the number of the message, a point to the metre and a velocity to the
     * centimetre per second.
     *
     * <p>A value object: no id of its own, never changes.
     *
     * @param senderLaunchIndex    the place of the sender in the launch order, from 0
     * @param sequence             the number of the message for this sender, from 0: a gap
     *                             shows a lost one
     * @param eastMeters           where the sender is, from the west side of the search area
     * @param northMeters          where the sender is, from the south side
     * @param eastMetersPerSecond  its velocity towards the east
     * @param northMetersPerSecond its velocity towards the north
     */
    record Position(int senderLaunchIndex, int sequence, double eastMeters, double northMeters,
                    double eastMetersPerSecond, double northMetersPerSecond)
            implements DroneMessage {

        public Position {
            requireSender(senderLaunchIndex);
            if (sequence < 0) {
                throw new IllegalArgumentException("the sequence must be >= 0, got " + sequence);
            }
            if (!Double.isFinite(eastMeters) || !Double.isFinite(northMeters)) {
                throw new IllegalArgumentException("a position must be finite, got (" + eastMeters
                        + ", " + northMeters + ")");
            }
            if (!Double.isFinite(eastMetersPerSecond) || !Double.isFinite(northMetersPerSecond)) {
                throw new IllegalArgumentException("a velocity must be finite, got ("
                        + eastMetersPerSecond + ", " + northMetersPerSecond + ")");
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
