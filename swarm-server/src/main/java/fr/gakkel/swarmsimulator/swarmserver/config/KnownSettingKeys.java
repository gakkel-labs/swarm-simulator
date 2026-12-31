package fr.gakkel.swarmsimulator.swarmserver.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Every key the server reads, to warn about the others (#161): a typo such as
 * {@code swarm.boids.cohesion-weigth} would otherwise be ignored without a word, and the live demo
 * would run with the default value. Each key is also a variable: {@code swarm.boids.wander-weight}
 * is {@code SWARM_BOIDS_WANDER_WEIGHT}.
 *
 * <p>A key added to the server must be added here. The keys removed or moved stay here: reading
 * them gives their own message, which says where they went.
 */
final class KnownSettingKeys {

    static final Set<String> PROPERTIES = Set.of(
            // The server and the live demo.
            "swarm.port", "swarm.drone-count", "swarm.fleet", "swarm.seed", "swarm.drone-catalog",
            "swarm.loss-risk.level",
            "swarm.demo.search-area.width", "swarm.demo.search-area.length",
            "swarm.demo.seabed.depth",
            "swarm.predator.enabled", "swarm.predator.speed", "swarm.predator.eat-radius",
            "swarm.diag.immobile-threshold-fraction", "swarm.diag.frozen-threshold-fraction",
            "swarm.diag.dispersal-limit-fraction", "swarm.diag.flocking-lost-fraction",
            "swarm.diag.stability-tolerance", "swarm.diag.stability-samples",
            // The settings of the search patterns.
            "swarm.boids.separation-weight", "swarm.boids.alignment-weight",
            "swarm.boids.cohesion-weight", "swarm.boids.wander-weight",
            "swarm.boids.boundary-repulsion-radius",
            "swarm.boids.boundary-repulsion-weight", "swarm.boids.obstacle-avoidance-radius",
            "swarm.boids.obstacle-avoidance-weight", "swarm.boids.threat-flee-radius",
            "swarm.boids.threat-flee-weight",
            "swarm.ant-colony.mark-half-life-hours", "swarm.ant-colony-boids.mark-weight",
            // The scoring and the optimizer.
            "swarm.mission-file", "swarm.evaluation-plan-file",
            "swarm.scoring.drone-carrier", "swarm.scoring.fleet", "swarm.scoring.search-pattern",
            "swarm.scoring.lawnmower.line-spacing", "swarm.scoring.simulation-count",
            "swarm.optimizer.drone-counts", "swarm.optimizer.search-patterns",
            "swarm.optimizer.line-spacings", "swarm.optimizer.success-threshold-percent",
            // Removed or moved: refused with a message that says where they went.
            "swarm.world.width", "swarm.world.height", "swarm.world.depth",
            "swarm.agent-count",
            "swarm.scoring.drone-catalog",
            "swarm.scoring.search-area.width", "swarm.scoring.search-area.length",
            "swarm.scoring.seabed.depth", "swarm.scoring.drop-point",
            "swarm.scoring.limit-time-hours", "swarm.scoring.coverage-threshold-percent",
            "swarm.scoring.stop-coverage-percent", "swarm.scoring.no-wreck-share-percent",
            "swarm.boids.perception-radius");

    static final Set<String> VARIABLES = PROPERTIES.stream()
            .map(KnownSettingKeys::variableOf)
            .collect(Collectors.toUnmodifiableSet());

    private KnownSettingKeys() {}

    /**
     * One message for each {@code swarm.*} property and each {@code SWARM_*} variable the server
     * does not read, with the closest known key when it looks like a typo.
     */
    static List<String> unknownKeys(Map<String, String> env, Properties props) {
        List<String> messages = new ArrayList<>();
        for (String key : new TreeSet<>(props.stringPropertyNames())) {
            if (key.startsWith("swarm.") && !PROPERTIES.contains(key)) {
                messages.add(message(key, PROPERTIES));
            }
        }
        for (String key : new TreeSet<>(env.keySet())) {
            if (key.startsWith("SWARM_") && !VARIABLES.contains(key)) {
                messages.add(message(key, VARIABLES));
            }
        }
        return messages;
    }

    private static String message(String key, Set<String> known) {
        return key + " is not a setting of the server, it is ignored"
                + ClosestName.among(key, known).map(closest -> "; did you mean " + closest + "?")
                        .orElse("");
    }

    private static String variableOf(String property) {
        return property.toUpperCase(Locale.ROOT).replace('.', '_').replace('-', '_');
    }
}
