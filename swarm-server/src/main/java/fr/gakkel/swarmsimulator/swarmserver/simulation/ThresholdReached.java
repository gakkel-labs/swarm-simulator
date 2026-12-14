package fr.gakkel.swarmsimulator.swarmserver.simulation;

import java.util.Objects;
import java.util.OptionalDouble;

/**
 * The moment a run reached the coverage threshold of its mission (#217). From then on the
 * operator can say "the wreck is not here", and the drones go on searching while there is time.
 * Two fleets that both search until the limit time are compared with this moment.
 *
 * @param atSeconds                  when the threshold was reached, in seconds of simulation time
 * @param estimatedMissionEndSeconds when the drone carrier would have recovered the last drone if
 *                                   the search had stopped there, or empty for a run without drone
 *                                   carrier
 */
public record ThresholdReached(double atSeconds, OptionalDouble estimatedMissionEndSeconds) {

    public ThresholdReached {
        // "!(x >= 0)" also rejects NaN, which fails every comparison.
        if (!(atSeconds >= 0)) {
            throw new IllegalArgumentException("time must be >= 0, got " + atSeconds);
        }
        Objects.requireNonNull(estimatedMissionEndSeconds, "estimatedMissionEndSeconds");
    }
}
