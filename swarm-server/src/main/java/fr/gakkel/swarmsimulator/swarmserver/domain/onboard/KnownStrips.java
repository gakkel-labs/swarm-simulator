package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * What one drone knows of the strips of the fleet, from the messages it heard, and where its own
 * strip is (#233, ADR-0019). It is the memory of the drone during a spread lawnmower search.
 *
 * <p>The rule is the separation of Boids, used alone (a dispersion): the middle of my strip goes
 * halfway between the middles of my nearest west and east neighbors that are still there. A side
 * of the search area acts as a mirror. With every drone there, the strips have the same width.
 * When a drone is gone, its two neighbors move apart and share its width, with no rule about who
 * takes over.
 *
 * <p>A drone is not gone as soon as it is silent: the drones do not surface at the same time,
 * and the acoustic modem is slow. It is forgotten after {@code silenceSeconds} with no message.
 * A drone never heard yet may still be diving: it is forgotten {@code silenceSeconds} after the
 * drone launched just before it, or any drone launched after it, is known to search. The drones
 * of a fleet are launched one after the other and dive the same way, so it should search a few
 * minutes later. A fleet that mixes slow and fast divers may need a longer wait.
 *
 * <p>Only the drone that owns it reads and writes it, on the simulation thread.
 */
final class KnownStrips {

    /**
     * Where a drone searches: the band of the search area between two distances from the west
     * side.
     */
    record Strip(double westMeters, double eastMeters) {
    }

    private final int ownLaunchIndex;
    private final double widthEastMeters;
    private final double silenceSeconds;
    private final double[] centerEastMeters;
    /** When each drone was last heard, NaN when never. */
    private final double[] heardAtSeconds;
    /**
     * Since when the drone launched just before each one, or a drone launched after it, is known
     * to search; NaN when none yet.
     */
    private final double[] shouldSearchSinceSeconds;

    /**
     * The strips planned at {@code startSeconds}, when the drone starts to search: the search
     * area cut in equal strips, in the launch order from west to east.
     */
    KnownStrips(DroneIdentity identity, SearchArea searchArea, double silenceSeconds,
                double startSeconds) {
        Objects.requireNonNull(identity, "identity");
        if (!(silenceSeconds > 0)) {
            throw new IllegalArgumentException(
                    "the wait before forgetting a drone must be > 0 s, got " + silenceSeconds);
        }
        this.ownLaunchIndex = identity.launchIndex();
        this.widthEastMeters = searchArea.widthEastMeters();
        this.silenceSeconds = silenceSeconds;
        int droneCount = identity.droneCount();
        double plannedWidth = widthEastMeters / droneCount;
        this.centerEastMeters = new double[droneCount];
        for (int launchIndex = 0; launchIndex < droneCount; launchIndex++) {
            centerEastMeters[launchIndex] = (launchIndex + 0.5) * plannedWidth;
        }
        this.heardAtSeconds = new double[droneCount];
        Arrays.fill(heardAtSeconds, Double.NaN);
        this.shouldSearchSinceSeconds = new double[droneCount];
        Arrays.fill(shouldSearchSinceSeconds, Double.NaN);
        searches(ownLaunchIndex, startSeconds);
    }

    /** Keeps what the other drones tell at {@code nowSeconds}. */
    void hear(List<DroneMessage> messages, double nowSeconds) {
        for (DroneMessage message : messages) {
            if (!(message instanceof DroneMessage.StripCenter stripCenter)) {
                continue;
            }
            int sender = stripCenter.senderLaunchIndex();
            if (sender == ownLaunchIndex || sender >= centerEastMeters.length) {
                continue;
            }
            centerEastMeters[sender] = stripCenter.stripCenterEastMeters();
            heardAtSeconds[sender] = nowSeconds;
            searches(sender, nowSeconds);
        }
    }

    // The drone launchIndex searches at nowSeconds: the drones launched before it, and the one
    // launched just after it, should search too.
    private void searches(int launchIndex, double nowSeconds) {
        int last = Math.min(launchIndex + 1, shouldSearchSinceSeconds.length - 1);
        for (int other = 0; other <= last; other++) {
            if (other != launchIndex && Double.isNaN(shouldSearchSinceSeconds[other])) {
                shouldSearchSinceSeconds[other] = nowSeconds;
            }
        }
    }

    /**
     * Moves the middle of my strip halfway between my neighbors still there at
     * {@code nowSeconds}, and gives my strip.
     */
    Strip stripAt(double nowSeconds) {
        int west = nearestThere(ownLaunchIndex - 1, -1, nowSeconds);
        int east = nearestThere(ownLaunchIndex + 1, 1, nowSeconds);
        double center;
        // A side acts as a mirror: the neighbor I do not have is as far behind it as I am in
        // front of it. Solved for the middle of my strip, it gives these three cases.
        if (west < 0 && east < 0) {
            center = widthEastMeters / 2;
        } else if (west < 0) {
            center = centerEastMeters[east] / 3;
        } else if (east < 0) {
            center = (centerEastMeters[west] + 2 * widthEastMeters) / 3;
        } else {
            center = (centerEastMeters[west] + centerEastMeters[east]) / 2;
        }
        centerEastMeters[ownLaunchIndex] = center;
        return new Strip(west < 0 ? 0 : (centerEastMeters[west] + center) / 2,
                east < 0 ? widthEastMeters : (center + centerEastMeters[east]) / 2);
    }

    /** The middle of my strip, as I tell it to the others. */
    double centerEastMeters() {
        return centerEastMeters[ownLaunchIndex];
    }

    // The first drone still there from launchIndex, going by step (-1 to the west, +1 to the
    // east), or -1 when none.
    private int nearestThere(int launchIndex, int step, double nowSeconds) {
        for (int other = launchIndex; other >= 0 && other < centerEastMeters.length;
                other += step) {
            if (isThere(other, nowSeconds)) {
                return other;
            }
        }
        return -1;
    }

    private boolean isThere(int launchIndex, double nowSeconds) {
        double heardAt = heardAtSeconds[launchIndex];
        if (!Double.isNaN(heardAt)) {
            return nowSeconds - heardAt <= silenceSeconds;
        }
        double shouldSearchSince = shouldSearchSinceSeconds[launchIndex];
        return Double.isNaN(shouldSearchSince)
                || nowSeconds - shouldSearchSince <= silenceSeconds;
    }
}
