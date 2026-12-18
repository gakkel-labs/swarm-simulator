package fr.gakkel.swarmsimulator.swarmserver.config;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;

/**
 * The settings of the optimizer (#83), read from the environment and
 * {@code application.properties}. The mission, the drone carrier, the number of simulations and
 * the seed are the keys of a scoring ({@link ScoringSettings}); the fleets are not: the optimizer
 * builds them from the drone catalog.
 *
 * @param mission                 the mission, the same for every fleet tried
 * @param droneCarrierModel       the drone carrier of every fleet, by its name in the catalog
 * @param droneCounts             the numbers of drones to try
 * @param successThresholdPercent the lowest mission success probability the operator accepts
 * @param searchPatterns          the search patterns to try (#227)
 * @param lineSpacingsByModel     for a drone model named here, the only lawnmower line spacings
 *                                to try (#227); empty to try the ones computed from each sonar
 * @param boids                   the Boids settings of the fleets that flock
 * @param markWeight              the weight of the marks of the ant colony + Boids (#159)
 * @param markHalfLife            how long a mark "searched" of the ant colonies takes to fade by
 *                                half, empty for never (ADR-0021)
 * @param simulationCount         the number of scenarios each fleet is scored on
 * @param droneCatalogLocation    where the drone catalog is
 * @param seed                    the master seed of the scenario set
 */
public record OptimizerSettings(
        Mission mission,
        String droneCarrierModel,
        List<Integer> droneCounts,
        double successThresholdPercent,
        List<SearchPatternName> searchPatterns,
        Map<String, List<LineSpacing>> lineSpacingsByModel,
        BoidsConfig boids,
        double markWeight,
        Optional<Duration> markHalfLife,
        int simulationCount,
        String droneCatalogLocation,
        long seed) {

    /** The numbers of drones tried when none is set (#83). */
    public static final List<Integer> DEFAULT_DRONE_COUNTS = List.of(5, 10, 15, 20);

    /** The success threshold when none is set (#83). */
    public static final double DEFAULT_SUCCESS_THRESHOLD_PERCENT = 80.0;

    /**
     * The search patterns tried when none is set. The spread lawnmower (#233) is not one of them:
     * it makes each run half as long again, the operator adds it to compare.
     */
    public static final List<SearchPatternName> DEFAULT_SEARCH_PATTERNS =
            List.of(SearchPatternName.BOIDS, SearchPatternName.LAWNMOWER);

    private static final Logger LOG = LoggerFactory.getLogger(OptimizerSettings.class);

    private static final String LINE_SPACINGS_KEYS =
            "SWARM_OPTIMIZER_LINE_SPACINGS / swarm.optimizer.line-spacings";

    private static final String DRONE_COUNTS_KEYS =
            "SWARM_OPTIMIZER_DRONE_COUNTS / swarm.optimizer.drone-counts";

    public OptimizerSettings {
        Objects.requireNonNull(mission, "mission");
        Objects.requireNonNull(droneCarrierModel, "droneCarrierModel");
        droneCounts = List.copyOf(droneCounts);
        searchPatterns = List.copyOf(searchPatterns);
        if (searchPatterns.isEmpty()) {
            throw new IllegalArgumentException("the optimizer needs at least one search pattern");
        }
        lineSpacingsByModel = Collections.unmodifiableMap(new LinkedHashMap<>(
                Objects.requireNonNull(lineSpacingsByModel, "lineSpacingsByModel")));
        Objects.requireNonNull(boids, "boids");
        Objects.requireNonNull(markHalfLife, "markHalfLife");
        Objects.requireNonNull(droneCatalogLocation, "droneCatalogLocation");
        if (simulationCount < 1) {
            throw new IllegalArgumentException(
                    "simulation count must be >= 1, got " + simulationCount);
        }
    }

    /** Loads the settings of the optimizer from the environment and the properties file. */
    public static OptimizerSettings load() {
        return load(System.getenv(), Settings.loadClasspathProperties());
    }

    static OptimizerSettings load(Map<String, String> env, Properties props) {
        // A typo in a key would give a score on a value nobody chose: said before any simulation.
        KnownSettingKeys.unknownKeys(env, props).forEach(LOG::warn);
        warnAboutScoringFleetKeys(env, props);
        List<SearchPatternName> searchPatterns = readSearchPatterns(env, props);
        Map<String, List<LineSpacing>> lineSpacings = readLineSpacings(env, props);
        if (!lineSpacings.isEmpty()
                && searchPatterns.stream().noneMatch(SearchPatternName::followsLines)) {
            throw new IllegalArgumentException(LINE_SPACINGS_KEYS + " is only for the lawnmowers"
                    + " (lawnmower, lawnmower-spread), but SWARM_OPTIMIZER_SEARCH_PATTERNS /"
                    + " swarm.optimizer.search-patterns tries none of them");
        }
        return new OptimizerSettings(ScoringSettings.readMission(env, props),
                ScoringSettings.readDroneCarrierModel(env, props),
                readDroneCounts(env, props),
                readSuccessThreshold(env, props),
                searchPatterns,
                lineSpacings,
                Settings.resolveBoids(env, props),
                searchPatterns.contains(SearchPatternName.ANT_COLONY_BOIDS)
                        ? ScoringSettings.readMarkWeight(env, props)
                        : SearchPatternSettings.AntColonyBoids.DEFAULT_MARK_WEIGHT,
                searchPatterns.stream().anyMatch(SearchPatternName::marksTheMap)
                        ? ScoringSettings.readMarkHalfLife(env, props) : Optional.empty(),
                ScoringSettings.readSimulationCount(env, props),
                ScoringSettings.readDroneCatalogLocation(env, props),
                Settings.resolveSeed(env, props));
    }

    // The optimizer builds its fleets itself: a fleet or a search pattern set for a scoring would
    // be ignored, and the operator would think the optimizer used it.
    private static void warnAboutScoringFleetKeys(Map<String, String> env, Properties props) {
        List.of(new String[] {"SWARM_SCORING_FLEET", "swarm.scoring.fleet"},
                new String[] {"SWARM_SCORING_SEARCH_PATTERN", "swarm.scoring.search-pattern"},
                new String[] {"SWARM_SCORING_LAWNMOWER_LINE_SPACING",
                        "swarm.scoring.lawnmower.line-spacing"})
                .forEach(keys -> Settings.raw(env, props, keys[0], keys[1]).ifPresent(value ->
                        LOG.warn("{} / {} is ignored by the optimizer: it tries every fleet of"
                                + " the drone catalog", keys[0], keys[1])));
    }

    private static List<Integer> readDroneCounts(Map<String, String> env, Properties props) {
        String value = Settings.raw(env, props, "SWARM_OPTIMIZER_DRONE_COUNTS",
                "swarm.optimizer.drone-counts").orElse(null);
        if (value == null) {
            return DEFAULT_DRONE_COUNTS;
        }
        List<Integer> counts = new ArrayList<>();
        for (String count : value.split(",")) {
            try {
                counts.add(Integer.parseInt(count.trim()));
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException(DRONE_COUNTS_KEYS + "='" + value
                        + "' must be whole numbers separated by commas, for example 5,10,15,20",
                        exception);
            }
        }
        if (counts.stream().anyMatch(count -> count < 1)) {
            throw new IllegalArgumentException(
                    DRONE_COUNTS_KEYS + "='" + value + "': each number must be >= 1");
        }
        if (Set.copyOf(counts).size() != counts.size()) {
            throw new IllegalArgumentException(DRONE_COUNTS_KEYS + "='" + value
                    + "': a number is given twice, the same fleets would be scored twice");
        }
        return counts;
    }

    private static List<SearchPatternName> readSearchPatterns(Map<String, String> env,
                                                              Properties props) {
        String keys = "SWARM_OPTIMIZER_SEARCH_PATTERNS / swarm.optimizer.search-patterns";
        Optional<String> value = Settings.raw(env, props, "SWARM_OPTIMIZER_SEARCH_PATTERNS",
                "swarm.optimizer.search-patterns");
        if (value.isEmpty()) {
            return DEFAULT_SEARCH_PATTERNS;
        }
        Set<SearchPatternName> patterns = new LinkedHashSet<>();
        for (String name : value.get().split(",")) {
            try {
                patterns.add(SearchPatternName.fromSetting(name));
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException(
                        keys + "='" + value.get() + "': " + exception.getMessage(), exception);
            }
        }
        return List.copyOf(patterns);
    }

    // "side-scan-drone=35,85;35 | hovering-drone=100": for each model, its spacings to try.
    private static Map<String, List<LineSpacing>> readLineSpacings(Map<String, String> env,
                                                                  Properties props) {
        Optional<String> value = Settings.raw(env, props, "SWARM_OPTIMIZER_LINE_SPACINGS",
                "swarm.optimizer.line-spacings");
        Map<String, List<LineSpacing>> spacingsByModel = new LinkedHashMap<>();
        if (value.isEmpty()) {
            return spacingsByModel;
        }
        for (String modelSpacings : value.get().split("\\|")) {
            String[] modelAndSpacings = modelSpacings.split("=", -1);
            if (modelAndSpacings.length != 2 || modelAndSpacings[0].isBlank()) {
                throw new IllegalArgumentException(LINE_SPACINGS_KEYS + "='" + value.get()
                        + "' must be model=spacing;spacing, models separated by |, for example"
                        + " side-scan-drone=35,85;35 | hovering-drone=100");
            }
            String model = modelAndSpacings[0].trim();
            List<LineSpacing> spacings = new ArrayList<>();
            for (String spacing : modelAndSpacings[1].split(";")) {
                spacings.add(ScoringSettings.parseLineSpacing(spacing.trim(), LINE_SPACINGS_KEYS));
            }
            if (spacingsByModel.put(model, List.copyOf(spacings)) != null) {
                throw new IllegalArgumentException(
                        LINE_SPACINGS_KEYS + ": drone model '" + model + "' is given twice");
            }
        }
        return spacingsByModel;
    }

    private static double readSuccessThreshold(Map<String, String> env, Properties props) {
        String envKey = "SWARM_OPTIMIZER_SUCCESS_THRESHOLD_PERCENT";
        String propKey = "swarm.optimizer.success-threshold-percent";
        double percent = Settings.doubleValue(env, props, envKey, propKey,
                DEFAULT_SUCCESS_THRESHOLD_PERCENT);
        // "!(x > 0)" also refuses NaN, which fails every comparison.
        if (!(percent > 0) || percent > 100) {
            throw new IllegalArgumentException(envKey + " / " + propKey + "='"
                    + Settings.raw(env, props, envKey, propKey).orElse("")
                    + "' must be above 0 and up to 100");
        }
        return percent;
    }
}
