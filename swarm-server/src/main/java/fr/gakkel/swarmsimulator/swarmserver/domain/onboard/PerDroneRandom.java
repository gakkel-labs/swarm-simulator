package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * One random generator per drone (#223, ADR-0028). The draws of a drone come only from the seed
 * and from the drone, never from what the others draw: a lost drone does not change the draws of
 * the drones that stay, and a drone program on its own computer can make the same draws alone.
 *
 * <p>A drone is named by its place in the launch order (what the drone knows of itself) or by its
 * id (what the engine knows). The two names give different generators: use one of them for one
 * instance. Not made for several threads, like the simulation that owns it.
 */
public final class PerDroneRandom {

    // The step and the two factors of SplitMix64 (Steele, Lea and Flood, 2014).
    private static final long GOLDEN_GAMMA = 0x9E3779B97F4A7C15L;
    private static final long FIRST_FACTOR = 0xBF58476D1CE4E5B9L;
    private static final long SECOND_FACTOR = 0x94D049BB133111EBL;

    private final long seed;
    private final Map<Integer, Random> randomByLaunchIndex = new HashMap<>();
    private final Map<UUID, Random> randomByDroneId = new HashMap<>();

    /** {@code seed} comes from the seed of the scenario, with one salt per use. */
    public PerDroneRandom(long seed) {
        this.seed = seed;
    }

    /** The generator of the drone launched at the place {@code launchIndex}, from 0. */
    public Random of(int launchIndex) {
        return randomByLaunchIndex.computeIfAbsent(launchIndex,
                index -> new Random(mix(seed, index)));
    }

    /** The generator of the drone {@code droneId}. */
    public Random of(UUID droneId) {
        return randomByDroneId.computeIfAbsent(droneId,
                id -> new Random(mix(mix(seed, id.getMostSignificantBits()),
                        id.getLeastSignificantBits())));
    }

    // java.util.Random gives almost the same first number for seeds that follow each other, as
    // launch indexes do. SplitMix64 spreads them over all the seeds, with whole numbers only:
    // the same result on every computer.
    private static long mix(long seed, long drone) {
        long mixed = seed + (drone + 1) * GOLDEN_GAMMA;
        mixed = (mixed ^ (mixed >>> 30)) * FIRST_FACTOR;
        mixed = (mixed ^ (mixed >>> 27)) * SECOND_FACTOR;
        return mixed ^ (mixed >>> 31);
    }
}
