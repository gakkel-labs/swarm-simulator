package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.domain.ForcedLossProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * One case of a resilience test (#234): how many drones are lost on purpose, and when.
 *
 * @param profile    when the losses happen
 * @param droneCount how many drones are lost, at least 1
 */
public record LossCase(ForcedLossProfile profile, int droneCount) {

    public LossCase {
        Objects.requireNonNull(profile, "profile");
        if (droneCount < 1) {
            throw new IllegalArgumentException(
                    "a loss case loses at least 1 drone, got " + droneCount);
        }
    }

    /** Every case, profile by profile, from {@code minDrones} to {@code maxDrones} lost. */
    public static List<LossCase> all(List<ForcedLossProfile> profiles, int minDrones,
                                     int maxDrones) {
        if (minDrones < 1 || maxDrones < minDrones) {
            throw new IllegalArgumentException("the drones lost must go from at least 1 up to"
                    + " at least the minimum, got " + minDrones + " to " + maxDrones);
        }
        List<LossCase> cases = new ArrayList<>();
        for (ForcedLossProfile profile : profiles) {
            for (int droneCount = minDrones; droneCount <= maxDrones; droneCount++) {
                cases.add(new LossCase(profile, droneCount));
            }
        }
        return cases;
    }

    /** True if a fleet of {@code fleetDroneCount} drones keeps at least one drone. */
    public boolean fitsFleetOf(int fleetDroneCount) {
        return droneCount < fleetDroneCount;
    }
}
