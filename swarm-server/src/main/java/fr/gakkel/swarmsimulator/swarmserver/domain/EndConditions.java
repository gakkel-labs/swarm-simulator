package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.util.Objects;

/**
 * When a run stops. The live demo never stops: the operator places a new target and the swarm
 * goes on. A scoring simulation stops like a mission: wreck detected, stop coverage reached,
 * limit time reached, or no drone left.
 *
 * <p>The list is sealed: a new kind of end shows every {@code switch} that must handle it.
 */
public sealed interface EndConditions {

    /** The run of the live demo: it never ends. */
    record Never() implements EndConditions {}

    /**
     * The run of a mission scenario. The coverage threshold does not stop it: the threshold is
     * the least coverage for a success, and the drones go on searching until the stop coverage,
     * while there is time (#217). The run notes when the threshold was reached.
     *
     * @param limitTimeSeconds the limit time of the mission, in seconds of simulation time
     * @param coverageGoals    the coverage goals of the mission
     */
    record MissionEnd(double limitTimeSeconds, CoverageGoals coverageGoals)
            implements EndConditions {

        public MissionEnd {
            // "!(x > 0)" also rejects NaN, which fails every comparison.
            if (!(limitTimeSeconds > 0) || Double.isInfinite(limitTimeSeconds)) {
                throw new IllegalArgumentException(
                        "limit time must be positive and finite, got " + limitTimeSeconds);
            }
            Objects.requireNonNull(coverageGoals, "coverageGoals");
        }
    }

    static EndConditions never() {
        return new Never();
    }

    /** The end of a mission with the default coverage goals. */
    static EndConditions missionEnd(double limitTimeSeconds) {
        return missionEnd(limitTimeSeconds, CoverageGoals.DEFAULT);
    }

    static EndConditions missionEnd(double limitTimeSeconds, CoverageGoals coverageGoals) {
        return new MissionEnd(limitTimeSeconds, coverageGoals);
    }
}
