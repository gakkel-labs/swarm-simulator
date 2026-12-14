package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

/**
 * What the operator sets for a mission, as far as the simulation needs it in Step 2: where to
 * search, how deep the seabed is, the loss risk of the area, where the drone carrier drops the
 * swarm, how long the whole mission may last and how much seabed to cover before saying "the
 * wreck is not here". Every fleet configuration compared runs on the same mission.
 *
 * <p>A value object: no id, never changes. The seabed is flat in Step 2 (ADR-0011): one depth
 * for the whole search area. The real seabed comes with #188.
 *
 * <p>The drop point and the limit time are empty only for the live demo, which has no drone
 * carrier and never ends. A scoring needs both (ADR-0014).
 *
 * @param searchArea        the search area, chosen by the operator
 * @param seabedDepthMeters the depth of the flat seabed, in metres below the surface
 * @param lossRisk          the risk of losing a drone in this area (ADR-0012)
 * @param dropPoint         where the drone carrier drops the swarm, in the search area
 * @param limitTime         how long the mission may last, from the first launch to the last
 *                          recovery
 * @param coverageThresholdPercent the coverage that shows the wreck is not in the search area,
 *                          above 0 and up to 100 (#133)
 */
public record Mission(SearchArea searchArea, double seabedDepthMeters, LossRiskLevel lossRisk,
                      Optional<DropPoint> dropPoint, Optional<Duration> limitTime,
                      double coverageThresholdPercent) {

    /** The coverage threshold when the operator sets none (problem sheet, section 4). */
    public static final double DEFAULT_COVERAGE_THRESHOLD_PERCENT = 95.0;

    private static final double FULL_COVERAGE_PERCENT = 100.0;

    public Mission {
        Objects.requireNonNull(searchArea, "searchArea");
        Objects.requireNonNull(lossRisk, "lossRisk");
        // "!(x > 0)" also rejects NaN, which fails every comparison.
        if (!(seabedDepthMeters > 0) || Double.isInfinite(seabedDepthMeters)) {
            throw new IllegalArgumentException(
                    "seabed depth must be positive and finite, got " + seabedDepthMeters);
        }
        Objects.requireNonNull(dropPoint, "dropPoint");
        dropPoint.ifPresent(point -> {
            if (!point.isIn(searchArea)) {
                throw new IllegalArgumentException("drop point " + point
                        + " is outside the search area " + searchArea);
            }
        });
        Objects.requireNonNull(limitTime, "limitTime");
        limitTime.ifPresent(limit -> {
            if (limit.isZero() || limit.isNegative()) {
                throw new IllegalArgumentException("limit time must be positive, got " + limit);
            }
        });
        requireCoverageThreshold(coverageThresholdPercent);
    }

    /** A mission with the default coverage threshold. */
    public Mission(SearchArea searchArea, double seabedDepthMeters, LossRiskLevel lossRisk,
                   Optional<DropPoint> dropPoint, Optional<Duration> limitTime) {
        this(searchArea, seabedDepthMeters, lossRisk, dropPoint, limitTime,
                DEFAULT_COVERAGE_THRESHOLD_PERCENT);
    }

    /** Above 0 and up to 100: the rule of every coverage threshold of the domain. */
    static void requireCoverageThreshold(double percent) {
        // "!(x > 0)" also rejects NaN, which fails every comparison.
        if (!(percent > 0) || percent > FULL_COVERAGE_PERCENT) {
            throw new IllegalArgumentException(
                    "coverage threshold must be above 0 and up to 100 %, got " + percent);
        }
    }

    /** A mission of the live demo: no drone carrier, so no drop point, and no limit time. */
    public Mission(SearchArea searchArea, double seabedDepthMeters, LossRiskLevel lossRisk) {
        this(searchArea, seabedDepthMeters, lossRisk, Optional.empty(), Optional.empty());
    }
}
