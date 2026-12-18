package fr.gakkel.swarmsimulator.swarmserver.config;

import fr.gakkel.swarmsimulator.swarmserver.domain.CoverageGoals;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropPoint;
import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.domain.SeabedCoverage;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.DoubleFunction;
import java.util.function.Predicate;

/**
 * Reads a mission from its JSON file (ADR-0022): the problem the operator sets, apart from the
 * fleets to try and from the settings of the server.
 *
 * <p>An adapter: the rules of each value are in the domain ({@link Mission} and its value
 * objects); this class translates the file and names the field of each error. The whole file is
 * checked before anything is built, and every error is reported at once (#161): a missing or
 * unknown field, a value of the wrong type, a value the domain refuses. A missing optional field
 * takes its default value, written in the logs.
 */
public final class JsonMissionFile {

    private static final Logger LOG = LoggerFactory.getLogger(JsonMissionFile.class);

    private static final ObjectMapper MAPPER = JsonMapper.builder().build();

    private static final String SEARCH_AREA = "searchArea";
    private static final String DROP_POINT = "dropPoint";

    /** The fields of the file, and the fields of each object in it. */
    private static final Map<String, Set<String>> FIELDS = Map.of(
            "", Set.of(SEARCH_AREA, "seabedDepthMeters", DROP_POINT, "limitTimeHours",
                    "lossRisk", "coverageThresholdPercent", "stopCoveragePercent",
                    "noWreckSharePercent"),
            SEARCH_AREA, Set.of("widthMeters", "lengthMeters"),
            DROP_POINT, Set.of("eastMeters", "northMeters"));

    // A field this close to a known one is surely a typing mistake: "limitTimeHour".
    private static final int MAX_TYPO_DISTANCE = 2;

    private static final double MILLIS_PER_HOUR = 3_600_000.0;

    private JsonMissionFile() {}

    /**
     * Reads the mission file at {@code path}.
     *
     * @throws InvalidInputException with every error of the file, when it cannot be read or is
     *         not a valid mission
     */
    public static Mission read(Path path) {
        String json;
        try {
            json = Files.readString(path);
        } catch (IOException exception) {
            throw new InvalidInputException(path.toString(), List.of(
                    new InputError("file", "cannot be read: " + exception)));
        }
        return parse(json, path.toString());
    }

    /**
     * Reads a mission from {@code json}.
     *
     * @param source what the text comes from, for the messages
     * @throws InvalidInputException with every error of the text
     */
    static Mission parse(String json, String source) {
        JsonNode root;
        try {
            root = MAPPER.readTree(json);
        } catch (JacksonException exception) {
            throw new InvalidInputException(source, List.of(new InputError("file",
                    "is not valid JSON: " + exception.getOriginalMessage())));
        }
        if (root == null || !root.isObject()) {
            throw new InvalidInputException(source, List.of(new InputError("file",
                    root + " is not valid, expected a JSON object")));
        }
        Reading reading = new Reading(root);
        Mission mission = reading.mission();
        if (!reading.errors.isEmpty()) {
            throw new InvalidInputException(source, reading.errors);
        }
        return mission;
    }

    /** One reading of a file, which collects its errors instead of stopping at the first. */
    private static final class Reading {

        private final JsonNode root;
        private final List<InputError> errors = new ArrayList<>();

        Reading(JsonNode root) {
            this.root = root;
        }

        /** The mission, or null when the file has an error. */
        Mission mission() {
            refuseUnknownFields(root, "");
            Optional<SearchArea> searchArea = searchArea();
            Optional<Double> seabedDepth = requiredNumber(root, "seabedDepthMeters")
                    .filter(rule("seabedDepthMeters", Mission::seabedDepthProblem));
            Optional<DropPoint> dropPoint = dropPoint(searchArea);
            Optional<Duration> limitTime = limitTime();
            Optional<LossRiskLevel> lossRisk = lossRisk();
            Optional<CoverageGoals> coverageGoals = coverageGoals();
            Optional<Double> noWreckShare = optionalNumber(root, "noWreckSharePercent",
                    Mission.DEFAULT_NO_WRECK_SHARE_PERCENT)
                    .filter(rule("noWreckSharePercent", Mission::noWreckShareProblem));
            if (!errors.isEmpty()) {
                return null;
            }
            return new Mission(searchArea.orElseThrow(), seabedDepth.orElseThrow(),
                    lossRisk.orElseThrow(), dropPoint, limitTime, coverageGoals.orElseThrow(),
                    noWreckShare.orElseThrow());
        }

        private Optional<SearchArea> searchArea() {
            Optional<JsonNode> node = requiredObject(root, SEARCH_AREA);
            if (node.isEmpty()) {
                return Optional.empty();
            }
            Optional<Double> width = requiredNumber(node.get(), SEARCH_AREA + ".widthMeters")
                    .filter(rule(SEARCH_AREA + ".widthMeters", SearchArea::sizeProblem));
            Optional<Double> length = requiredNumber(node.get(), SEARCH_AREA + ".lengthMeters")
                    .filter(rule(SEARCH_AREA + ".lengthMeters", SearchArea::sizeProblem));
            if (width.isEmpty() || length.isEmpty()) {
                return Optional.empty();
            }
            SearchArea searchArea = new SearchArea(width.get(), length.get());
            Optional<String> problem = SeabedCoverage.computableProblem(searchArea);
            problem.ifPresent(text -> errors.add(new InputError(SEARCH_AREA, text)));
            return problem.isPresent() ? Optional.empty() : Optional.of(searchArea);
        }

        // Checked against the search area only when the search area itself is valid.
        private Optional<DropPoint> dropPoint(Optional<SearchArea> searchArea) {
            Optional<JsonNode> node = requiredObject(root, DROP_POINT);
            if (node.isEmpty()) {
                return Optional.empty();
            }
            Optional<Double> east = requiredNumber(node.get(), DROP_POINT + ".eastMeters");
            Optional<Double> north = requiredNumber(node.get(), DROP_POINT + ".northMeters");
            if (east.isEmpty() || north.isEmpty()) {
                return Optional.empty();
            }
            DropPoint dropPoint = new DropPoint(east.get(), north.get());
            Optional<String> problem =
                    searchArea.flatMap(area -> Mission.dropPointProblem(dropPoint, area));
            problem.ifPresent(text -> errors.add(new InputError(DROP_POINT, text)));
            return problem.isPresent() ? Optional.empty() : Optional.of(dropPoint);
        }

        private Optional<Duration> limitTime() {
            String field = "limitTimeHours";
            Optional<Double> hours = requiredNumber(root, field);
            if (hours.isEmpty()) {
                return Optional.empty();
            }
            Duration limit = Duration.ofMillis(Math.round(hours.get() * MILLIS_PER_HOUR));
            Optional<String> problem = Mission.limitTimeProblem(limit);
            // The message gives the hours the operator wrote, not the duration they became.
            problem.ifPresent(text -> errors.add(new InputError(field,
                    withWrittenValue(text, root.get(field)))));
            return problem.isPresent() ? Optional.empty() : Optional.of(limit);
        }

        private Optional<LossRiskLevel> lossRisk() {
            String field = "lossRisk";
            JsonNode value = root.get(field);
            if (value == null) {
                logDefault(field, "none");
                return Optional.of(LossRiskLevel.NONE);
            }
            if (value.isString()) {
                try {
                    return Optional.of(LossRiskLevel.fromSetting(value.stringValue()));
                } catch (IllegalArgumentException exception) {
                    // Reported below, with the levels the operator can write.
                }
            }
            errors.add(new InputError(field, value + " is not valid, expected one of: "
                    + LossRiskLevel.settingNames()));
            return Optional.empty();
        }

        private Optional<CoverageGoals> coverageGoals() {
            String thresholdField = "coverageThresholdPercent";
            String stopField = "stopCoveragePercent";
            Optional<Double> threshold = optionalNumber(root, thresholdField,
                    CoverageGoals.DEFAULT.thresholdPercent())
                    .filter(rule(thresholdField, CoverageGoals::percentProblem));
            Optional<Double> stop = optionalNumber(root, stopField,
                    CoverageGoals.DEFAULT.stopPercent())
                    .filter(rule(stopField, CoverageGoals::percentProblem));
            if (threshold.isEmpty() || stop.isEmpty()) {
                return Optional.empty();
            }
            Optional<String> problem = CoverageGoals.stopProblem(threshold.get(), stop.get());
            problem.ifPresent(text -> errors.add(new InputError(stopField, text)));
            return problem.isPresent()
                    ? Optional.empty()
                    : Optional.of(new CoverageGoals(threshold.get(), stop.get()));
        }

        /** A filter that keeps a value the domain accepts, and adds the error of the others. */
        private Predicate<Double> rule(
                String field, DoubleFunction<Optional<String>> problemOf) {
            return value -> {
                Optional<String> problem = problemOf.apply(value);
                problem.ifPresent(text -> errors.add(new InputError(field, text)));
                return problem.isEmpty();
            };
        }

        private Optional<JsonNode> requiredObject(JsonNode parent, String field) {
            JsonNode value = parent.get(field);
            if (value == null) {
                errors.add(new InputError(field, "is missing"));
                return Optional.empty();
            }
            if (!value.isObject()) {
                errors.add(new InputError(field, value + " is not valid, expected an object"));
                return Optional.empty();
            }
            refuseUnknownFields(value, field);
            return Optional.of(value);
        }

        /** {@code path} is the whole path of the field; its last part is read in parent. */
        private Optional<Double> requiredNumber(JsonNode parent, String path) {
            JsonNode value = parent.get(lastPart(path));
            if (value == null) {
                errors.add(new InputError(path, "is missing"));
                return Optional.empty();
            }
            return number(value, path);
        }

        // A missing optional field is never silent: the operator sees the value used (#161).
        private Optional<Double> optionalNumber(JsonNode parent, String field,
                                                double defaultValue) {
            JsonNode value = parent.get(field);
            if (value == null) {
                logDefault(field, defaultValue);
                return Optional.of(defaultValue);
            }
            return number(value, field);
        }

        private Optional<Double> number(JsonNode value, String path) {
            if (!value.isNumber()) {
                errors.add(new InputError(path, value + " is not valid, expected a number"));
                return Optional.empty();
            }
            return Optional.of(value.doubleValue());
        }

        // An unknown field is refused: a typo such as "limitTimeHour" must not be ignored.
        private void refuseUnknownFields(JsonNode object, String path) {
            Set<String> known = FIELDS.get(path);
            for (Map.Entry<String, JsonNode> property : object.properties()) {
                String name = property.getKey();
                if (!known.contains(name)) {
                    String fullName = path.isEmpty() ? name : path + "." + name;
                    errors.add(new InputError(fullName, "is not a field of the mission file"
                            + closest(name, known).map(field -> ", did you mean " + field + "?")
                                    .orElse("")));
                }
            }
        }
    }

    private static void logDefault(String field, Object defaultValue) {
        LOG.info("{} not set in the mission file: {} by default", field, defaultValue);
    }

    private static String lastPart(String path) {
        return path.substring(path.lastIndexOf('.') + 1);
    }

    /** "8784 h is not valid, ..." with the value as written in the file: "366 is not valid...". */
    private static String withWrittenValue(String problem, JsonNode written) {
        return written + problem.substring(problem.indexOf(" is not valid"));
    }

    /** The known field closest to {@code name}, when it is close enough to be a typo. */
    static Optional<String> closest(String name, Set<String> known) {
        String best = null;
        int bestDistance = MAX_TYPO_DISTANCE + 1;
        for (String field : known.stream().sorted().toList()) {
            int distance = editDistance(name.toLowerCase(Locale.ROOT), field.toLowerCase(Locale.ROOT));
            if (distance < bestDistance) {
                best = field;
                bestDistance = distance;
            }
        }
        return Optional.ofNullable(best);
    }

    // Levenshtein: the fewest letters to add, remove or change to go from one word to the other.
    private static int editDistance(String from, String to) {
        int[] previous = new int[to.length() + 1];
        int[] current = new int[to.length() + 1];
        for (int column = 0; column <= to.length(); column++) {
            previous[column] = column;
        }
        for (int row = 1; row <= from.length(); row++) {
            current[0] = row;
            for (int column = 1; column <= to.length(); column++) {
                int change = from.charAt(row - 1) == to.charAt(column - 1) ? 0 : 1;
                current[column] = Math.min(Math.min(current[column - 1] + 1,
                        previous[column] + 1), previous[column - 1] + change);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[to.length()];
    }
}
