package fr.gakkel.swarmsimulator.swarmserver.config;

import fr.gakkel.swarmsimulator.swarmserver.config.Settings.RequestedDrones;
import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.CoverageGoals;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCatalog;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneGroup;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropPoint;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.SeabedCoverage;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;

/**
 * The settings of a scoring: the mission, the fleet configuration scored and how many
 * simulations to run. Read only when a scoring is launched, never at the start of the server.
 *
 * <p>The search area, the seabed depth, the drop point, the limit time, the drone carrier and
 * the fleet have <strong>no default</strong>: a score computed on values nobody chose would
 * mislead the operator (#177, ADR-0014). A missing key stops the scoring with a message that
 * names it. The seed, the loss risk and the Boids weights use the same keys as the server. The
 * coverage threshold has the default value of the problem sheet, 95 % (#133), and the stop
 * coverage the one of ADR-0015, 99 % (#217). The share of no-wreck scenarios is 20 % by default
 * (#82), and the search pattern is Boids (#156).
 *
 * @param droneCarrierModel    the drone carrier of the fleet, by its name in the drone catalog
 * @param boids                the weights and radii of Boids, read even for another pattern
 * @param markWeight           the weight of the marks of the ant colony + Boids (#159), the
 *                             default for another pattern
 * @param markHalfLife         how long a mark "searched" of the ant colonies takes to fade by
 *                             half, empty for never (ADR-0021)
 * @param lawnmowerLineSpacing the distances between the lines of the lawnmower, or empty to take
 *                             the ones that fit the sensors of the fleet
 */
public record ScoringSettings(
        Mission mission,
        String droneCarrierModel,
        List<RequestedDrones> requestedFleet,
        SearchPatternName searchPattern,
        BoidsConfig boids,
        double markWeight,
        Optional<Duration> markHalfLife,
        Optional<LineSpacing> lawnmowerLineSpacing,
        int simulationCount,
        String droneCatalogLocation,
        long seed) {

    /** How many simulations a scoring runs when none is set (the milestone of Step 2). */
    public static final int DEFAULT_SIMULATION_COUNT = 300;

    private static final double SECONDS_PER_HOUR = 3600.0;
    private static final double MAX_LIMIT_TIME_HOURS = 365 * 24.0;
    private static final double MIN_LINE_SPACING_METERS = 1.0;

    public ScoringSettings {
        Objects.requireNonNull(mission, "mission");
        Objects.requireNonNull(droneCarrierModel, "droneCarrierModel");
        Objects.requireNonNull(searchPattern, "searchPattern");
        Objects.requireNonNull(boids, "boids");
        Objects.requireNonNull(markHalfLife, "markHalfLife");
        Objects.requireNonNull(lawnmowerLineSpacing, "lawnmowerLineSpacing");
        Objects.requireNonNull(droneCatalogLocation, "droneCatalogLocation");
        requestedFleet = List.copyOf(requestedFleet);
        if (requestedFleet.isEmpty()) {
            throw new IllegalArgumentException("a scoring needs a fleet configuration");
        }
        if (simulationCount < 1) {
            throw new IllegalArgumentException(
                    "simulation count must be >= 1, got " + simulationCount);
        }
    }

    /** Loads the settings of a scoring from the environment and {@code application.properties}. */
    public static ScoringSettings load() {
        return load(System.getenv(), Settings.loadClasspathProperties());
    }

    static ScoringSettings load(Map<String, String> env, Properties props) {
        Mission mission = readMission(env, props);
        String droneCarrier = readDroneCarrierModel(env, props);
        List<RequestedDrones> fleet = Settings.parseFleet(
                required(env, props, "SWARM_SCORING_FLEET", "swarm.scoring.fleet"),
                "SWARM_SCORING_FLEET / swarm.scoring.fleet");
        int simulationCount = readSimulationCount(env, props);
        String droneCatalog = readDroneCatalogLocation(env, props);
        SearchPatternName searchPattern = readSearchPattern(env, props);
        return new ScoringSettings(mission, droneCarrier, fleet, searchPattern,
                Settings.resolveBoids(env, props),
                searchPattern == SearchPatternName.ANT_COLONY_BOIDS
                        ? readMarkWeight(env, props)
                        : SearchPatternSettings.AntColonyBoids.DEFAULT_MARK_WEIGHT,
                searchPattern.marksTheMap() ? readMarkHalfLife(env, props) : Optional.empty(),
                readLineSpacing(env, props, searchPattern), simulationCount, droneCatalog,
                Settings.resolveSeed(env, props));
    }

    /** The mission of a scoring, also the mission of the optimizer (#83). */
    static Mission readMission(Map<String, String> env, Properties props) {
        SearchArea searchArea = new SearchArea(
                requiredDouble(env, props, "SWARM_SCORING_SEARCH_AREA_WIDTH",
                        "swarm.scoring.search-area.width"),
                requiredDouble(env, props, "SWARM_SCORING_SEARCH_AREA_LENGTH",
                        "swarm.scoring.search-area.length"));
        requireComputableCoverage(searchArea);
        double seabedDepth = requiredDouble(env, props, "SWARM_SCORING_SEABED_DEPTH",
                "swarm.scoring.seabed.depth");
        return new Mission(searchArea, seabedDepth,
                Settings.resolveLossRisk(env, props),
                Optional.of(readDropPoint(env, props, searchArea)),
                Optional.of(readLimitTime(env, props)),
                readCoverageGoals(env, props),
                readNoWreckShare(env, props));
    }

    static String readDroneCarrierModel(Map<String, String> env, Properties props) {
        return required(env, props, "SWARM_SCORING_DRONE_CARRIER", "swarm.scoring.drone-carrier");
    }

    static int readSimulationCount(Map<String, String> env, Properties props) {
        return Settings.intValue(env, props, "SWARM_SCORING_SIMULATION_COUNT",
                "swarm.scoring.simulation-count", DEFAULT_SIMULATION_COUNT);
    }

    /**
     * The weight of the marks of the ant colony + Boids (#159), shared by the scoring and the
     * optimizer like the Boids weights.
     */
    static double readMarkWeight(Map<String, String> env, Properties props) {
        String envKey = "SWARM_ANT_COLONY_BOIDS_MARK_WEIGHT";
        double weight = Settings.doubleValue(env, props, envKey,
                "swarm.ant-colony-boids.mark-weight",
                SearchPatternSettings.AntColonyBoids.DEFAULT_MARK_WEIGHT);
        // "!(x >= 0)" also refuses NaN, which fails every comparison.
        if (!(weight >= 0) || !Double.isFinite(weight)) {
            throw new IllegalArgumentException(envKey + " / swarm.ant-colony-boids.mark-weight"
                    + " must be a number >= 0, got " + weight);
        }
        return weight;
    }

    /**
     * How long a mark "searched" of the ant colonies takes to fade by half, shared by the scoring
     * and the optimizer; empty, the default, for marks that never fade (ADR-0021).
     */
    static Optional<Duration> readMarkHalfLife(Map<String, String> env, Properties props) {
        String envKey = "SWARM_ANT_COLONY_MARK_HALF_LIFE_HOURS";
        String propKey = "swarm.ant-colony.mark-half-life-hours";
        if (Settings.raw(env, props, envKey, propKey).isEmpty()) {
            return Optional.empty();
        }
        double hours = Settings.doubleValue(env, props, envKey, propKey, Double.NaN);
        // "!(x > 0)" also refuses NaN, which fails every comparison.
        if (!(hours > 0) || !Double.isFinite(hours)) {
            throw new IllegalArgumentException(envKey + " / " + propKey
                    + " must be a number of hours > 0, or unset for marks that never fade, got "
                    + hours);
        }
        return Optional.of(Duration.ofMillis(Math.round(hours * 3_600_000)));
    }

    static String readDroneCatalogLocation(Map<String, String> env, Properties props) {
        refuseRemovedScoringCatalogKey(env, props);
        // The same catalog as the demo (#204).
        return Settings.raw(env, props, "SWARM_DRONE_CATALOG", "swarm.drone-catalog")
                .orElse(Settings.DEFAULT_DRONE_CATALOG);
    }

    /**
     * The fleet configuration scored: the drone carrier and the drones of the settings, taken
     * from {@code catalog}, with the search pattern of the settings.
     *
     * @throws fr.gakkel.swarmsimulator.swarmserver.domain.UnknownDroneModelException when the
     *         fleet names a drone model missing from {@code catalog}
     * @throws fr.gakkel.swarmsimulator.swarmserver.domain.UnknownDroneCarrierModelException when
     *         the drone carrier is missing from {@code catalog}
     * @throws IllegalArgumentException when the drone carrier cannot carry the whole fleet
     */
    public FleetConfiguration fleetConfiguration(DroneCatalog catalog) {
        List<DroneGroup> groups = new ArrayList<>();
        for (RequestedDrones requested : requestedFleet) {
            groups.add(new DroneGroup(catalog.specification(requested.model()),
                    requested.count()));
        }
        SearchPatternSettings pattern = switch (searchPattern) {
            case BOIDS -> new SearchPatternSettings.Boids(boids);
            case LAWNMOWER -> lawnmowerLineSpacing
                    .map(SearchPatternSettings.Lawnmower::new)
                    .orElseGet(() -> SearchPatternSettings.Lawnmower.fittedTo(groups));
            case LAWNMOWER_SPREAD -> lawnmowerLineSpacing
                    .map(spacing -> new SearchPatternSettings.SpreadLawnmower(spacing,
                            SearchPatternSettings.SpreadLawnmower.DEFAULT_SILENCE))
                    .orElseGet(() -> SearchPatternSettings.SpreadLawnmower.fittedTo(groups));
            case ANT_COLONY -> SearchPatternSettings.AntColony.fittedTo(groups)
                    .withMarkHalfLife(markHalfLife);
            case ANT_COLONY_BOIDS ->
                    SearchPatternSettings.AntColonyBoids.fittedTo(boids, markWeight, groups)
                            .withMarkHalfLife(markHalfLife);
        };
        return new FleetConfiguration(groups, pattern)
                .withDroneCarrier(catalog.droneCarrier(droneCarrierModel));
    }

    /**
     * The scoring had its own catalog key before #204. A key left in a file must not be ignored
     * without a word: the scoring would not use the catalog asked for.
     */
    private static void refuseRemovedScoringCatalogKey(Map<String, String> env, Properties props) {
        if (Settings.raw(env, props, "SWARM_SCORING_DRONE_CATALOG", "swarm.scoring.drone-catalog")
                .isPresent()) {
            throw new IllegalArgumentException("SWARM_SCORING_DRONE_CATALOG / "
                    + "swarm.scoring.drone-catalog was removed: the demo and the scoring read one "
                    + "catalog, set with SWARM_DRONE_CATALOG / swarm.drone-catalog (#204)");
        }
    }

    private static String required(Map<String, String> env, Properties props, String envKey,
                                   String propKey) {
        return Settings.raw(env, props, envKey, propKey).orElseThrow(() ->
                new IllegalArgumentException("a scoring needs " + envKey + " (or " + propKey
                        + " in application.properties): there is no default value"));
    }

    private static double requiredDouble(Map<String, String> env, Properties props, String envKey,
                                         String propKey) {
        required(env, props, envKey, propKey);
        return Settings.doubleValue(env, props, envKey, propKey, Double.NaN);
    }

    private static SearchPatternName readSearchPattern(Map<String, String> env,
                                                       Properties props) {
        String envKey = "SWARM_SCORING_SEARCH_PATTERN";
        String propKey = "swarm.scoring.search-pattern";
        Optional<String> value = Settings.raw(env, props, envKey, propKey);
        if (value.isEmpty()) {
            return SearchPatternName.BOIDS;
        }
        try {
            return SearchPatternName.fromSetting(value.get());
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(envKey + " / " + propKey + ": "
                    + exception.getMessage(), exception);
        }
    }

    // One distance for regular lines, or two for pairs: "within a pair,between two pairs".
    private static Optional<LineSpacing> readLineSpacing(Map<String, String> env,
                                                         Properties props,
                                                         SearchPatternName searchPattern) {
        String key = "SWARM_SCORING_LAWNMOWER_LINE_SPACING / swarm.scoring.lawnmower.line-spacing";
        Optional<String> value = Settings.raw(env, props, "SWARM_SCORING_LAWNMOWER_LINE_SPACING",
                "swarm.scoring.lawnmower.line-spacing");
        if (value.isEmpty()) {
            return Optional.empty();
        }
        if (!searchPattern.followsLines()) {
            throw new IllegalArgumentException(key + " is only for the lawnmowers (lawnmower,"
                    + " lawnmower-spread), but the search"
                    + " pattern is " + searchPattern.inSettings()
                    + " (SWARM_SCORING_SEARCH_PATTERN / swarm.scoring.search-pattern)");
        }
        return Optional.of(parseLineSpacing(value.get(), key));
    }

    /**
     * Reads one line spacing: "35" for regular lines, "35,85" for lines in pairs (#156). Also
     * used by the optimizer (#227).
     *
     * @throws IllegalArgumentException naming {@code key} when {@code value} is not a spacing
     */
    static LineSpacing parseLineSpacing(String value, String key) {
        String expected = key + "='" + value + "' must be one distance, or two separated by"
                + " a comma, the shortest first, each of at least "
                + (int) MIN_LINE_SPACING_METERS + " m";
        // -1 keeps an empty last part, so "35," is refused.
        String[] distances = value.split(",", -1);
        if (distances.length > 2) {
            throw new IllegalArgumentException(expected);
        }
        try {
            double first = Double.parseDouble(distances[0].trim());
            double last = Double.parseDouble(distances[distances.length - 1].trim());
            // Very close lines make no sense, and millions of them would fill the memory.
            // "!(x >= 1)" also refuses NaN, which fails every comparison.
            if (!(first >= MIN_LINE_SPACING_METERS) || !(last >= MIN_LINE_SPACING_METERS)
                    || Double.isInfinite(last) || first > last) {
                throw new IllegalArgumentException(expected);
            }
            return new LineSpacing(first, last);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(expected, exception);
        }
    }

    // Checked here, not only in the mission, so the message names the key to fix.
    private static DropPoint readDropPoint(Map<String, String> env, Properties props,
                                           SearchArea searchArea) {
        String key = "SWARM_SCORING_DROP_POINT / swarm.scoring.drop-point";
        String value = required(env, props, "SWARM_SCORING_DROP_POINT",
                "swarm.scoring.drop-point");
        double[] eastNorth = parseEastNorth(value, key);
        DropPoint dropPoint = new DropPoint(eastNorth[0], eastNorth[1]);
        if (!dropPoint.isIn(searchArea)) {
            throw new IllegalArgumentException(key + "='" + value + "': drop point " + dropPoint
                    + " is outside the search area " + searchArea);
        }
        return dropPoint;
    }

    // From 1 s to one year: under 1 s it would round to 0, a larger value is surely a typing
    // mistake and could overflow the durations. Whole seconds are enough for a limit of hours.
    private static Duration readLimitTime(Map<String, String> env, Properties props) {
        String envKey = "SWARM_SCORING_LIMIT_TIME_HOURS";
        String propKey = "swarm.scoring.limit-time-hours";
        String value = required(env, props, envKey, propKey);
        double hours = Settings.doubleValue(env, props, envKey, propKey, Double.NaN);
        // "!(x >= 1)" also refuses NaN, which fails every comparison.
        if (!(hours * SECONDS_PER_HOUR >= 1) || hours > MAX_LIMIT_TIME_HOURS) {
            throw new IllegalArgumentException(envKey + " / " + propKey + "='" + value.trim()
                    + "' must be from 1 s to " + (int) MAX_LIMIT_TIME_HOURS + " h (one year)");
        }
        return Duration.ofSeconds(Math.round(hours * SECONDS_PER_HOUR));
    }

    // Checked here, not only when a simulation starts, so the message names the keys to fix.
    private static void requireComputableCoverage(SearchArea searchArea) {
        try {
            SeabedCoverage.requireComputable(searchArea);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("SWARM_SCORING_SEARCH_AREA_WIDTH / "
                    + "SWARM_SCORING_SEARCH_AREA_LENGTH: " + exception.getMessage(), exception);
        }
    }

    // Checked here, not only in the mission, so the message names the keys to fix.
    private static CoverageGoals readCoverageGoals(Map<String, String> env, Properties props) {
        double thresholdPercent = readPercent(env, props,
                "SWARM_SCORING_COVERAGE_THRESHOLD_PERCENT",
                "swarm.scoring.coverage-threshold-percent",
                CoverageGoals.DEFAULT.thresholdPercent());
        double stopPercent = readPercent(env, props, "SWARM_SCORING_STOP_COVERAGE_PERCENT",
                "swarm.scoring.stop-coverage-percent", CoverageGoals.DEFAULT.stopPercent());
        try {
            return new CoverageGoals(thresholdPercent, stopPercent);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("SWARM_SCORING_COVERAGE_THRESHOLD_PERCENT / "
                    + "swarm.scoring.coverage-threshold-percent and "
                    + "SWARM_SCORING_STOP_COVERAGE_PERCENT / swarm.scoring.stop-coverage-percent: "
                    + exception.getMessage(), exception);
        }
    }

    // Not read with readPercent: 0 is allowed (no doubt at all), 100 is not (no wreck to find).
    private static double readNoWreckShare(Map<String, String> env, Properties props) {
        String envKey = "SWARM_SCORING_NO_WRECK_SHARE_PERCENT";
        String propKey = "swarm.scoring.no-wreck-share-percent";
        double percent = Settings.doubleValue(env, props, envKey, propKey,
                Mission.DEFAULT_NO_WRECK_SHARE_PERCENT);
        // "!(x >= 0)" also refuses NaN, which fails every comparison.
        if (!(percent >= 0) || percent >= 100) {
            throw new IllegalArgumentException(envKey + " / " + propKey + "='"
                    + Settings.raw(env, props, envKey, propKey).orElse("")
                    + "' must be from 0 to less than 100");
        }
        return percent;
    }

    private static double readPercent(Map<String, String> env, Properties props, String envKey,
                                      String propKey, double defaultPercent) {
        double percent = Settings.doubleValue(env, props, envKey, propKey, defaultPercent);
        // "!(x > 0)" also refuses NaN, which fails every comparison.
        if (!(percent > 0) || percent > 100) {
            throw new IllegalArgumentException(envKey + " / " + propKey + "='"
                    + Settings.raw(env, props, envKey, propKey).orElse("")
                    + "' must be above 0 and up to 100");
        }
        return percent;
    }

    /**
     * Reads {@code east,north} in metres from the south-west corner; {@code key} names the
     * setting in the error.
     */
    private static double[] parseEastNorth(String value, String key) {
        String[] eastAndNorth = value.split(",");
        String format = key + "='" + value + "' must be east,north in metres";
        if (eastAndNorth.length != 2) {
            throw new IllegalArgumentException(format);
        }
        try {
            return new double[] {
                Double.parseDouble(eastAndNorth[0].trim()),
                Double.parseDouble(eastAndNorth[1].trim())
            };
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(format, exception);
        }
    }
}
