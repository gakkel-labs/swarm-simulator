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
 * halfway between the middles of my nearest neighbors on each side that are still there. A side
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
 * <p>All the distances are "across the lines", in the line frame of {@link
 * fr.gakkel.swarmsimulator.swarmserver.domain.LineDirection}: from the west side for south-north
 * lines, from the south side for west-east lines. Every drone of a fleet uses the same frame.
 *
 * <p>Only the drone that owns it reads and writes it, on the simulation thread.
 */
final class KnownStrips {

    /**
     * Where a drone searches: the band of the search area between two distances across the
     * lines, {@code fromMeters} below {@code toMeters}.
     */
    record Strip(double fromMeters, double toMeters) {
    }

    private final int ownLaunchIndex;
    private final double widthAcrossMeters;
    private final double silenceSeconds;
    private final double[] centerAcrossMeters;
    /** When each drone was last heard, NaN when never. */
    private final double[] heardAtSeconds;
    /**
     * Since when the drone launched just before each one, or a drone launched after it, is known
     * to search; NaN when none yet.
     */
    private final double[] shouldSearchSinceSeconds;

    /**
     * The strips planned at {@code startSeconds}, when the drone starts to search: the search
     * area cut in equal strips, in the launch order across the lines.
     */
    KnownStrips(DroneIdentity identity, SearchArea searchArea, double silenceSeconds,
                double startSeconds) {
        Objects.requireNonNull(identity, "identity");
        if (!(silenceSeconds > 0)) {
            throw new IllegalArgumentException(
                    "the wait before forgetting a drone must be > 0 s, got " + silenceSeconds);
        }
        this.ownLaunchIndex = identity.launchIndex();
        this.widthAcrossMeters = searchArea.widthEastMeters();
        this.silenceSeconds = silenceSeconds;
        int droneCount = identity.droneCount();
        double plannedWidth = widthAcrossMeters / droneCount;
        this.centerAcrossMeters = new double[droneCount];
        for (int launchIndex = 0; launchIndex < droneCount; launchIndex++) {
            centerAcrossMeters[launchIndex] = (launchIndex + 0.5) * plannedWidth;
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
            if (sender == ownLaunchIndex || sender >= centerAcrossMeters.length) {
                continue;
            }
            centerAcrossMeters[sender] = stripCenter.stripCenterAcrossMeters();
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
        int before = nearestThere(ownLaunchIndex - 1, -1, nowSeconds);
        int after = nearestThere(ownLaunchIndex + 1, 1, nowSeconds);
        double center;
        // A side acts as a mirror: the neighbor I do not have is as far behind it as I am in
        // front of it. Solved for the middle of my strip, it gives these three cases.
        if (before < 0 && after < 0) {
            center = widthAcrossMeters / 2;
        } else if (before < 0) {
            center = centerAcrossMeters[after] / 3;
        } else if (after < 0) {
            center = (centerAcrossMeters[before] + 2 * widthAcrossMeters) / 3;
        } else {
            center = (centerAcrossMeters[before] + centerAcrossMeters[after]) / 2;
        }
        centerAcrossMeters[ownLaunchIndex] = center;
        return new Strip(before < 0 ? 0 : (centerAcrossMeters[before] + center) / 2,
                after < 0 ? widthAcrossMeters : (center + centerAcrossMeters[after]) / 2);
    }

    /** The middle of my strip, as I tell it to the others. */
    double centerAcrossMeters() {
        return centerAcrossMeters[ownLaunchIndex];
    }

    // The first drone still there from launchIndex, going by step (-1 towards the first side,
    // +1 towards the other one), or -1 when none.
    private int nearestThere(int launchIndex, int step, double nowSeconds) {
        for (int other = launchIndex; other >= 0 && other < centerAcrossMeters.length;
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
