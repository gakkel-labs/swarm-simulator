package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Counts the near-collisions of a run (#195): two drones closer than the safe distance. A
 * near-collision is counted once, when the two drones enter the safe distance, not at every
 * sample while they stay close. Two drones that go apart and come back count again.
 *
 * <p>It changes during the run and belongs to one simulation: never share it between two runs.
 */
final class NearCollisionCounter {

    /** Two drones, the smaller id first, so a pair has one key whatever the order. */
    private record Pair(UUID first, UUID second) {

        static Pair of(UUID one, UUID other) {
            return one.compareTo(other) < 0 ? new Pair(one, other) : new Pair(other, one);
        }
    }

    private final double safeDistanceMeters;
    private Set<Pair> closePairs = new HashSet<>();
    private int count;

    /**
     * @param safeDistanceMeters two drones closer than this are a near-collision
     * @throws IllegalArgumentException if it is not a finite distance above 0
     */
    NearCollisionCounter(double safeDistanceMeters) {
        // "!(x > 0)" also rejects NaN, which fails every comparison.
        if (!(safeDistanceMeters > 0) || Double.isInfinite(safeDistanceMeters)) {
            throw new IllegalArgumentException(
                    "safe distance must be above 0 m, got " + safeDistanceMeters);
        }
        this.safeDistanceMeters = safeDistanceMeters;
    }

    /**
     * Adds one sample: the position of each drone counted, by its id. A drone missing from the
     * sample (lost, at the surface) is close to no one.
     */
    void record(Map<UUID, Vector3D> positions) {
        Objects.requireNonNull(positions, "positions");
        List<Map.Entry<UUID, Vector3D>> drones = new ArrayList<>(positions.entrySet());
        Set<Pair> closeNow = new HashSet<>();
        for (int index = 0; index < drones.size(); index++) {
            for (int other = index + 1; other < drones.size(); other++) {
                Map.Entry<UUID, Vector3D> one = drones.get(index);
                Map.Entry<UUID, Vector3D> another = drones.get(other);
                if (one.getValue().distanceTo(another.getValue()) < safeDistanceMeters) {
                    Pair pair = Pair.of(one.getKey(), another.getKey());
                    closeNow.add(pair);
                    if (!closePairs.contains(pair)) {
                        count++;
                    }
                }
            }
        }
        closePairs = closeNow;
    }

    /** How many near-collisions so far. */
    int count() {
        return count;
    }
}
