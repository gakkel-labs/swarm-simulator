package fr.gakkel.swarmsimulator.swarmserver.domain;

/**
 * The turn that the drone carrier keeps for one drone at the end of the mission (ADR-0029): which
 * recovery station takes it back on board, and when it must start at the latest.
 *
 * <p>A value object: no id, never changes.
 *
 * @param station            the recovery station kept for the drone, from 0
 * @param latestStartSeconds the latest start of its recovery, in seconds of simulation time, so
 *                           that every recovery ends within the limit time of the mission
 */
public record RecoverySlot(int station, double latestStartSeconds) {

    public RecoverySlot {
        if (station < 0) {
            throw new IllegalArgumentException("recovery station must be >= 0, got " + station);
        }
    }
}
