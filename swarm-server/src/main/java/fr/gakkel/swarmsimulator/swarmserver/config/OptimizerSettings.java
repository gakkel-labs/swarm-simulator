package fr.gakkel.swarmsimulator.swarmserver.config;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCatalog;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.CatalogFleets;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.FleetsToTry;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;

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
 * @param boids                   the Boids settings of the fleets that flock
 * @param simulationCount         the number of scenarios each fleet is scored on
 * @param droneCatalogLocation    where the drone catalog is
 * @param seed                    the master seed of the scenario set
 */
public record OptimizerSettings(
        Mission mission,
        String droneCarrierModel,
        List<Integer> droneCounts,
        double successThresholdPercent,
        BoidsConfig boids,
        int simulationCount,
        String droneCatalogLocation,
        long seed) {

    /** The numbers of drones tried when none is set (#83). */
    public static final List<Integer> DEFAULT_DRONE_COUNTS = List.of(5, 10, 15, 20);

    /** The success threshold when none is set (#83). */
    public static final double DEFAULT_SUCCESS_THRESHOLD_PERCENT = 80.0;

    private static final String DRONE_COUNTS_KEYS =
            "SWARM_OPTIMIZER_DRONE_COUNTS / swarm.optimizer.drone-counts";

    public OptimizerSettings {
        Objects.requireNonNull(mission, "mission");
        Objects.requireNonNull(droneCarrierModel, "droneCarrierModel");
        droneCounts = List.copyOf(droneCounts);
        Objects.requireNonNull(boids, "boids");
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
        return new OptimizerSettings(ScoringSettings.readMission(env, props),
                ScoringSettings.readDroneCarrierModel(env, props),
                readDroneCounts(env, props),
                readSuccessThreshold(env, props),
                Settings.resolveBoids(env, props),
                ScoringSettings.readSimulationCount(env, props),
                ScoringSettings.readDroneCatalogLocation(env, props),
                Settings.resolveSeed(env, props));
    }

    /**
     * The fleets to try, built from {@code catalog}.
     *
     * @throws fr.gakkel.swarmsimulator.swarmserver.domain.UnknownDroneCarrierModelException when
     *         the drone carrier is missing from {@code catalog}
     */
    public FleetsToTry fleetsToTry(DroneCatalog catalog) {
        return new CatalogFleets(catalog, catalog.droneCarrier(droneCarrierModel), droneCounts,
                boids);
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
        return counts;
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
