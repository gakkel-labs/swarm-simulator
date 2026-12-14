package fr.gakkel.swarmsimulator.swarmserver.domain;

/**
 * When a run stops. The live demo never stops: the operator places a new target and the swarm
 * goes on. A scoring simulation stops like a mission: wreck detected, coverage threshold reached,
 * limit time reached, or no drone left.
 *
 * <p>The list is sealed: a new kind of end shows every {@code switch} that must handle it.
 */
public sealed interface EndConditions {

    /** The run of the live demo: it never ends. */
    record Never() implements EndConditions {}

    /**
     * The run of a mission scenario. It stops at the coverage threshold even when the wreck is
     * there and was missed: in a real mission, the operator does not know it (#133).
     *
     * @param limitTimeSeconds         the limit time of the mission, in seconds of simulation time
     * @param coverageThresholdPercent the coverage threshold of the mission, above 0 and up to 100
     */
    record MissionEnd(double limitTimeSeconds, double coverageThresholdPercent)
            implements EndConditions {

        public MissionEnd {
            // "!(x > 0)" also rejects NaN, which fails every comparison.
            if (!(limitTimeSeconds > 0) || Double.isInfinite(limitTimeSeconds)) {
                throw new IllegalArgumentException(
                        "limit time must be positive and finite, got " + limitTimeSeconds);
            }
            if (!(coverageThresholdPercent > 0) || coverageThresholdPercent > 100) {
                throw new IllegalArgumentException("coverage threshold must be above 0 and up to"
                        + " 100 %, got " + coverageThresholdPercent);
            }
        }
    }

    static EndConditions never() {
        return new Never();
    }

    /** The end of a mission with the default coverage threshold. */
    static EndConditions missionEnd(double limitTimeSeconds) {
        return missionEnd(limitTimeSeconds, Mission.DEFAULT_COVERAGE_THRESHOLD_PERCENT);
    }

    static EndConditions missionEnd(double limitTimeSeconds, double coverageThresholdPercent) {
        return new MissionEnd(limitTimeSeconds, coverageThresholdPercent);
    }
}
