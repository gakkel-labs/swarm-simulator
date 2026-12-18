package fr.gakkel.swarmsimulator.swarmserver.config;

import fr.gakkel.swarmsimulator.swarmserver.domain.CoverageGoals;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropPoint;
import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;

/**
 * Reads a mission from its JSON file (ADR-0022): the problem the operator sets, apart from the
 * fleets to try and from the settings of the server. An adapter: the rules of each value are in
 * the domain ({@link Mission} and its value objects); this class only translates the file.
 */
public final class JsonMissionFile {

    private static final Logger LOG = LoggerFactory.getLogger(JsonMissionFile.class);

    private static final ObjectMapper MAPPER = JsonMapper.builder().build();

    private JsonMissionFile() {}

    /** Reads the mission file at {@code path}. */
    public static Mission read(Path path) {
        try {
            return parse(Files.readString(path), path.toString());
        } catch (IOException exception) {
            throw new IllegalStateException("cannot read " + path, exception);
        }
    }

    /**
     * Reads a mission from {@code json}.
     *
     * @param source what the text comes from, for the messages
     */
    static Mission parse(String json, String source) {
        JsonNode root = MAPPER.readTree(json);
        JsonNode searchArea = root.get("searchArea");
        JsonNode dropPoint = root.get("dropPoint");
        return new Mission(
                new SearchArea(searchArea.get("widthMeters").doubleValue(),
                        searchArea.get("lengthMeters").doubleValue()),
                root.get("seabedDepthMeters").doubleValue(),
                LossRiskLevel.fromSetting(optionalText(root, "lossRisk", "none")),
                Optional.of(new DropPoint(dropPoint.get("eastMeters").doubleValue(),
                        dropPoint.get("northMeters").doubleValue())),
                Optional.of(hours(root.get("limitTimeHours").doubleValue())),
                new CoverageGoals(
                        optionalNumber(root, "coverageThresholdPercent",
                                CoverageGoals.DEFAULT.thresholdPercent()),
                        optionalNumber(root, "stopCoveragePercent",
                                CoverageGoals.DEFAULT.stopPercent())),
                optionalNumber(root, "noWreckSharePercent",
                        Mission.DEFAULT_NO_WRECK_SHARE_PERCENT));
    }

    private static Duration hours(double hours) {
        return Duration.ofMillis(Math.round(hours * 3_600_000));
    }

    // A missing optional field is never silent: the operator sees the value used (#161).
    private static double optionalNumber(JsonNode parent, String field, double defaultValue) {
        JsonNode value = parent.get(field);
        if (value == null) {
            LOG.info("{} not set in the mission file: {} by default", field, defaultValue);
            return defaultValue;
        }
        return value.doubleValue();
    }

    private static String optionalText(JsonNode parent, String field, String defaultValue) {
        JsonNode value = parent.get(field);
        if (value == null) {
            LOG.info("{} not set in the mission file: {} by default", field, defaultValue);
            return defaultValue;
        }
        return value.stringValue();
    }
}
