package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

/**
 * What the operator sets for a mission, as far as the simulation needs it in Step 2: where to
 * search, how deep the seabed is, the loss risk of the area, where the drone carrier drops the
 * swarm, how long the whole mission may last, how much seabed to cover before saying "the wreck
 * is not here" and how much the operator doubts that it is here. Every fleet configuration
 * compared runs on the same mission.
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
 * @param coverageGoals     the coverage that shows the wreck is not in the search area, and the
 *                          one where the search stops (#133, #217)
 * @param noWreckSharePercent the share of the scenarios of a scoring with no wreck, from 0 up to
 *                          but not 100: how much the operator doubts that the wreck is in the
 *                          search area (#82)
 */
public record Mission(SearchArea searchArea, double seabedDepthMeters, LossRiskLevel lossRisk,
                      Optional<DropPoint> dropPoint, Optional<Duration> limitTime,
                      CoverageGoals coverageGoals, double noWreckSharePercent) {

    /** The share of no-wreck scenarios when the operator sets none (problem sheet, section 5). */
    public static final double DEFAULT_NO_WRECK_SHARE_PERCENT = 20.0;

    private static final Duration MIN_LIMIT_TIME = Duration.ofSeconds(1);
    private static final Duration MAX_LIMIT_TIME = Duration.ofDays(365);

    public Mission {
        Objects.requireNonNull(searchArea, "searchArea");
        Objects.requireNonNull(lossRisk, "lossRisk");
        seabedDepthProblem(seabedDepthMeters).ifPresent(problem -> {
            throw new IllegalArgumentException("seabed depth " + problem);
        });
        Objects.requireNonNull(dropPoint, "dropPoint");
        dropPoint.flatMap(point -> dropPointProblem(point, searchArea)).ifPresent(problem -> {
            throw new IllegalArgumentException("drop point " + problem);
        });
        Objects.requireNonNull(limitTime, "limitTime");
        limitTime.flatMap(Mission::limitTimeProblem).ifPresent(problem -> {
            throw new IllegalArgumentException("limit time " + problem);
        });
        Objects.requireNonNull(coverageGoals, "coverageGoals");
        noWreckShareProblem(noWreckSharePercent).ifPresent(problem -> {
            throw new IllegalArgumentException("share of no-wreck scenarios " + problem);
        });
    }

    // The rules of each value are public, so the reader of the mission file can name the field in
    // error and report every error at once (#161), with the rule written only here.

    /** Empty when {@code point} is in {@code searchArea}, otherwise what is wrong. */
    public static Optional<String> dropPointProblem(DropPoint point, SearchArea searchArea) {
        if (!point.isIn(searchArea)) {
            return Optional.of(point + " is not valid, expected a point inside the search area "
                    + searchArea);
        }
        return Optional.empty();
    }

    /** Empty when {@code meters} is a valid seabed depth, otherwise what is wrong. */
    public static Optional<String> seabedDepthProblem(double meters) {
        // "!(x > 0)" also rejects NaN, which fails every comparison.
        if (!(meters > 0) || Double.isInfinite(meters)) {
            return Optional.of(PlainNumbers.of(meters)
                    + " is not valid, expected a depth in metres above 0");
        }
        return Optional.empty();
    }

    /**
     * Empty when {@code limit} is a valid limit time, otherwise what is wrong. From 1 s to one
     * year: under 1 s nothing can happen, a larger value is surely a typing mistake and could
     * overflow the durations.
     */
    public static Optional<String> limitTimeProblem(Duration limit) {
        if (limit.compareTo(MIN_LIMIT_TIME) < 0 || limit.compareTo(MAX_LIMIT_TIME) > 0) {
            String value = limit.compareTo(Duration.ofSeconds(1)) < 0
                    ? PlainNumbers.of(limit.toMillis() / 1000.0) + " s"
                    : PlainNumbers.of(limit.toMillis() / 3_600_000.0) + " h";
            return Optional.of(value + " is not valid, expected from 1 s to one year");
        }
        return Optional.empty();
    }

    /** Empty when {@code percent} is a valid share of no-wreck scenarios, otherwise what is wrong. */
    public static Optional<String> noWreckShareProblem(double percent) {
        // "!(x >= 0)" also rejects NaN. At 100 % no scenario would have a wreck to find.
        if (!(percent >= 0) || percent >= 100) {
            return Optional.of(PlainNumbers.of(percent)
                    + " is not valid, expected a percentage from 0 to less than 100");
        }
        return Optional.empty();
    }

    /** A mission with the default share of no-wreck scenarios. */
    public Mission(SearchArea searchArea, double seabedDepthMeters, LossRiskLevel lossRisk,
                   Optional<DropPoint> dropPoint, Optional<Duration> limitTime,
                   CoverageGoals coverageGoals) {
        this(searchArea, seabedDepthMeters, lossRisk, dropPoint, limitTime, coverageGoals,
                DEFAULT_NO_WRECK_SHARE_PERCENT);
    }

    /** A mission with the default coverage goals and share of no-wreck scenarios. */
    public Mission(SearchArea searchArea, double seabedDepthMeters, LossRiskLevel lossRisk,
                   Optional<DropPoint> dropPoint, Optional<Duration> limitTime) {
        this(searchArea, seabedDepthMeters, lossRisk, dropPoint, limitTime,
                CoverageGoals.DEFAULT);
    }

    /** A mission of the live demo: no drone carrier, so no drop point, and no limit time. */
    public Mission(SearchArea searchArea, double seabedDepthMeters, LossRiskLevel lossRisk) {
        this(searchArea, seabedDepthMeters, lossRisk, Optional.empty(), Optional.empty());
    }
}
