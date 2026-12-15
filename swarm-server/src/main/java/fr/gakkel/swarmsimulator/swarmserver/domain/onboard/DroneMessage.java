package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

/**
 * A short message a drone sends to the others while it searches (#233, ADR-0019): which drone it
 * is, and where the middle of its strip is. A few bytes, so it fits even in a slow acoustic
 * modem. For now every searching drone hears every message at once; the real modem (#180) will
 * add delays and losses in the engine only.
 *
 * <p>A value object: no id of its own, never changes.
 *
 * @param senderLaunchIndex     the place of the sender in the launch order, from 0
 * @param stripCenterEastMeters the middle of the strip of the sender, from the west side
 */
public record DroneMessage(int senderLaunchIndex, double stripCenterEastMeters) {

    public DroneMessage {
        if (senderLaunchIndex < 0) {
            throw new IllegalArgumentException(
                    "launch index must be >= 0, got " + senderLaunchIndex);
        }
        if (!Double.isFinite(stripCenterEastMeters)) {
            throw new IllegalArgumentException(
                    "strip center must be a finite distance, got " + stripCenterEastMeters);
        }
    }
}
