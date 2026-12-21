package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Random;

/**
 * The drones lost on purpose in one resilience run (#234, ADR-0027), apart from the losses of
 * the loss risk. Empty for every other run.
 *
 * <p>The draws come only from the seed of the scenario, never from the fleet: every fleet and
 * every search pattern loses its drones at the same parts of its mission, with the same drone
 * draws (common random numbers). And the draw of the k-th loss never depends on how many drones
 * are lost: the run with 3 losses keeps the losses of the run with 2.
 */
public record ForcedLosses(List<ForcedLoss> losses) {

    // Keeps these draws apart from the random streams of the simulation and from the wreck
    // position, which start from the same scenario seed.
    private static final long FORCED_LOSS_SEED_SALT = 0x632BE59BD9B4E019L;
    private static final double THIRD = 1.0 / 3;

    public ForcedLosses {
        losses = List.copyOf(Objects.requireNonNull(losses, "losses"));
    }

    /** No forced loss: the run is the same as a scoring run. */
    public static ForcedLosses none() {
        return new ForcedLosses(List.of());
    }

    /**
     * Draws the losses of {@code droneCount} drones for the scenario of seed {@code scenarioSeed}.
     *
     * @param missionEndSeconds when the same scenario ends without loss: the windows of the
     *                          profile are parts of it
     */
    public static ForcedLosses draw(ForcedLossProfile profile, int droneCount,
                                    double missionEndSeconds, long scenarioSeed) {
        Objects.requireNonNull(profile, "profile");
        if (droneCount < 0) {
            throw new IllegalArgumentException(
                    "the drone count must be 0 or more, got " + droneCount);
        }
        if (!(missionEndSeconds > 0) || Double.isInfinite(missionEndSeconds)) {
            throw new IllegalArgumentException(
                    "the mission end must be above 0 s, got " + missionEndSeconds);
        }
        Random random = new Random(scenarioSeed ^ FORCED_LOSS_SEED_SALT);
        List<ForcedLoss> losses = new ArrayList<>(droneCount);
        for (int index = 0; index < droneCount; index++) {
            // Two draws for each loss, always in this order: the k-th loss gets the same draws
            // whatever the drone count.
            double timeDraw = random.nextDouble();
            double droneDraw = random.nextDouble();
            double windowStart = windowStart(profile, index, droneCount);
            double windowEnd = windowEnd(profile, index, droneCount);
            double atFraction = windowStart + timeDraw * (windowEnd - windowStart);
            losses.add(new ForcedLoss(atFraction * missionEndSeconds,
                    windowEnd * missionEndSeconds, droneDraw));
        }
        return new ForcedLosses(losses);
    }

    // Parts of the mission, from 0 to 1.
    private static double windowStart(ForcedLossProfile profile, int index, int droneCount) {
        return switch (profile) {
            case START -> 0;
            case MIDDLE -> THIRD;
            case END -> 2 * THIRD;
            case SPREAD -> (double) index / droneCount;
        };
    }

    private static double windowEnd(ForcedLossProfile profile, int index, int droneCount) {
        return switch (profile) {
            case START -> THIRD;
            case MIDDLE -> 2 * THIRD;
            case END -> 1;
            case SPREAD -> (index + 1.0) / droneCount;
        };
    }

    /** How many drones this run should lose. */
    public int count() {
        return losses.size();
    }
}
