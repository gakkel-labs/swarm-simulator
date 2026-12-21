package fr.gakkel.swarmsimulator.swarmserver.config;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCarrierSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCatalog;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan.PlannedFleet;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan;
import fr.gakkel.swarmsimulator.swarmserver.domain.ForcedLossProfile;
import fr.gakkel.swarmsimulator.swarmserver.domain.ForcedLossSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineDirection;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternVersion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.DoubleFunction;
import java.util.function.Predicate;

/**
 * Reads an evaluation plan from its JSON file (ADR-0022, #239): what the scoring or the optimizer
 * tries on a mission, and how it scores it.
 *
 * <p>An adapter, like {@link JsonMissionFile}: the rules of each value are in the domain; this
 * class translates the file and names the field of each error. The whole file is checked before
 * anything is built, and every error is reported at once: a missing or unknown field, a value of
 * the wrong type, a value the domain refuses, a fleet or a version written twice. A missing
 * optional field of the scoring method takes its default value, written in the logs. The drone
 * carriers and the drone models are checked against the drone catalog in the same list: a model
 * missing from the catalog, a model for the live demo only, a fleet too big for its carrier.
 *
 * <p>A fleet is written as a list of groups, each a drone carrier and its drones, so that a fleet
 * of several drone carriers (#243) will not change the file. Until then a fleet has one group,
 * with a drone carrier.
 */
public final class JsonEvaluationPlanFile {

    private static final Logger LOG = LoggerFactory.getLogger(JsonEvaluationPlanFile.class);

    // A field written twice is refused: the operator could read the first value, the last wins.
    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build();

    private static final String FLEETS = "fleets";
    private static final String GROUPS = "groups";
    private static final String DRONE_CARRIER = "droneCarrier";
    private static final String DRONES = "drones";
    private static final String SEARCH_PATTERNS = "searchPatterns";
    private static final String NAME = "name";
    private static final String LINE_SPACING = "lineSpacingMeters";
    private static final String LINE_DIRECTION = "lineDirection";
    private static final Map<String, LineDirection> LINE_DIRECTIONS = Map.of(
            "southNorth", LineDirection.SOUTH_NORTH, "westEast", LineDirection.WEST_EAST);
    private static final String MARK_HALF_LIFE = "markHalfLifeHours";
    private static final String MARK_WEIGHT = "markWeight";
    private static final String FORCED_LOSSES = "forcedLosses";
    private static final String MIN_DRONES = "minDrones";
    private static final String MAX_DRONES = "maxDrones";
    private static final String PROFILES = "profiles";
    private static final String SCENARIO_COUNT = "scenarioCount";

    private static final Set<String> ROOT_FIELDS = Set.of(FLEETS, SEARCH_PATTERNS,
            "simulationCount", "seed", "successThresholdPercent", "safeDistanceMeters",
            FORCED_LOSSES);
    private static final Set<String> FORCED_LOSS_FIELDS =
            Set.of(MIN_DRONES, MAX_DRONES, PROFILES, SCENARIO_COUNT);
    private static final Set<String> FLEET_FIELDS = Set.of(GROUPS);
    private static final Set<String> GROUP_FIELDS = Set.of(DRONE_CARRIER, DRONES);
    private static final String NOT_YET = " comes with #243";

    /** The Boids fields of a version, each with how it sets the weights or radii. */
    private static final Map<String, BoidsField> BOIDS_FIELDS = boidsFields();
    // Fields of an older plan, refused with where they went rather than as a typo.
    private static final Map<String, String> REMOVED_FIELDS =
            Map.of("perceptionRadiusMeters", Settings.PERCEPTION_RADIUS_REMOVED);

    /** The search patterns, in the order of the messages, with the fields of their versions. */
    private static final Map<String, Set<String>> PATTERN_FIELDS = patternFields();

    private static final double MILLIS_PER_HOUR = 3_600_000.0;

    private JsonEvaluationPlanFile() {}

    /**
     * Reads the evaluation plan file at {@code path}, with the drone carriers and the drone models
     * of {@code catalog}.
     *
     * @throws InvalidInputException with every error of the file, when it cannot be read or is
     *         not a valid plan
     */
    public static EvaluationPlan read(Path path, DroneCatalog catalog) {
        String json;
        try {
            json = Files.readString(path);
        } catch (IOException exception) {
            throw new InvalidInputException(path.toString(), List.of(
                    new InputError("file", "cannot be read: " + exception)));
        }
        return parse(json, path.toString(), catalog);
    }

    /**
     * Reads an evaluation plan from {@code json}.
     *
     * @param source  what the text comes from, for the messages
     * @param catalog the drone carriers and the drone models the plan can name
     * @throws InvalidInputException with every error of the text
     */
    static EvaluationPlan parse(String json, String source, DroneCatalog catalog) {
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
        Reading reading = new Reading(root, catalog);
        EvaluationPlan plan = reading.plan();
        if (!reading.errors.isEmpty()) {
            throw new InvalidInputException(source, reading.errors);
        }
        return plan;
    }

    /** One reading of a file, which collects its errors instead of stopping at the first. */
    private static final class Reading {

        private final JsonNode root;
        private final DroneCatalog catalog;
        private final List<InputError> errors = new ArrayList<>();

        Reading(JsonNode root, DroneCatalog catalog) {
            this.root = root;
            this.catalog = catalog;
        }

        /** The plan, or null when the file has an error. */
        EvaluationPlan plan() {
            refuseUnknownFields(root, "", ROOT_FIELDS);
            List<PlannedFleet> fleets = fleets();
            List<SearchPatternVersion> versions = searchPatterns();
            Optional<Long> simulationCount = optionalWholeNumber("simulationCount",
                    EvaluationPlan.DEFAULT_SIMULATION_COUNT)
                    .filter(count -> noProblem("simulationCount",
                            EvaluationPlan.simulationCountProblem(count)));
            Optional<Long> seed = optionalWholeNumber("seed", EvaluationPlan.DEFAULT_SEED);
            Optional<Double> threshold = optionalNumber("successThresholdPercent",
                    EvaluationPlan.DEFAULT_SUCCESS_THRESHOLD_PERCENT)
                    .filter(rule("successThresholdPercent",
                            EvaluationPlan::successThresholdProblem));
            Optional<Double> safeDistance = optionalNumber("safeDistanceMeters",
                    EvaluationPlan.DEFAULT_SAFE_DISTANCE_METERS)
                    .filter(rule("safeDistanceMeters", EvaluationPlan::safeDistanceProblem));
            Optional<ForcedLossSettings> forcedLosses = forcedLosses();
            if (!errors.isEmpty()) {
                return null;
            }
            return new EvaluationPlan(fleets, versions,
                    Math.toIntExact(simulationCount.orElseThrow()), seed.orElseThrow(),
                    threshold.orElseThrow(), safeDistance.orElseThrow(),
                    forcedLosses.orElseThrow());
        }

        // --- The resilience test (#234): only the resilience command uses it ---

        private Optional<ForcedLossSettings> forcedLosses() {
            JsonNode node = root.get(FORCED_LOSSES);
            ForcedLossSettings defaults = ForcedLossSettings.DEFAULT;
            if (node == null) {
                return Optional.of(defaults);
            }
            if (!node.isObject()) {
                errors.add(new InputError(FORCED_LOSSES, node + " is not valid, expected an"
                        + " object"));
                return Optional.empty();
            }
            refuseUnknownFields(node, FORCED_LOSSES, FORCED_LOSS_FIELDS);
            Optional<Long> minDrones = wholeNumberIn(node, MIN_DRONES, defaults.minDrones())
                    .filter(count -> noProblem(FORCED_LOSSES + "." + MIN_DRONES,
                            ForcedLossSettings.minDronesProblem(count)));
            Optional<Long> maxDrones = wholeNumberIn(node, MAX_DRONES, defaults.maxDrones());
            if (minDrones.isPresent() && maxDrones.isPresent()) {
                maxDrones = maxDrones.filter(count -> noProblem(FORCED_LOSSES + "." + MAX_DRONES,
                        ForcedLossSettings.maxDronesProblem(minDrones.get(), count)));
            }
            Optional<List<ForcedLossProfile>> profiles = profiles(node, defaults.profiles());
            Optional<Long> scenarioCount =
                    wholeNumberIn(node, SCENARIO_COUNT, defaults.scenarioCount())
                            .filter(count -> noProblem(FORCED_LOSSES + "." + SCENARIO_COUNT,
                                    EvaluationPlan.simulationCountProblem(count)));
            if (minDrones.isEmpty() || maxDrones.isEmpty() || profiles.isEmpty()
                    || scenarioCount.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(new ForcedLossSettings(Math.toIntExact(minDrones.get()),
                    Math.toIntExact(maxDrones.get()), profiles.get(),
                    Math.toIntExact(scenarioCount.get())));
        }

        private Optional<List<ForcedLossProfile>> profiles(JsonNode node,
                                                           List<ForcedLossProfile> defaults) {
            if (node.get(PROFILES) == null) {
                return Optional.of(defaults);
            }
            String path = FORCED_LOSSES + "." + PROFILES;
            Optional<JsonNode> array = requiredArray(node, path, "profile");
            if (array.isEmpty()) {
                return Optional.empty();
            }
            List<ForcedLossProfile> profiles = new ArrayList<>();
            boolean valid = true;
            for (int index = 0; index < array.get().size(); index++) {
                String itemPath = path + "[" + index + "]";
                JsonNode item = array.get().get(index);
                if (!item.isString()) {
                    errors.add(new InputError(itemPath, item + " is not valid, expected one of: "
                            + ForcedLossProfile.settingNames()));
                    valid = false;
                    continue;
                }
                try {
                    ForcedLossProfile profile = ForcedLossProfile.fromSetting(item.stringValue());
                    if (profiles.contains(profile)) {
                        errors.add(new InputError(itemPath, "is written twice"));
                        valid = false;
                    }
                    profiles.add(profile);
                } catch (IllegalArgumentException unknown) {
                    errors.add(new InputError(itemPath, unknown.getMessage()));
                    valid = false;
                }
            }
            return valid ? Optional.of(profiles) : Optional.empty();
        }

        // The node's field path is FORCED_LOSSES.field: an error names the whole path.
        private Optional<Long> wholeNumberIn(JsonNode node, String field, long defaultValue) {
            JsonNode value = node.get(field);
            String path = FORCED_LOSSES + "." + field;
            if (value == null) {
                logDefault(path, defaultValue);
                return Optional.of(defaultValue);
            }
            if (!value.isIntegralNumber() || !value.canConvertToLong()) {
                errors.add(new InputError(path, value + " is not valid, expected a whole"
                        + " number"));
                return Optional.empty();
            }
            return Optional.of(value.longValue());
        }

        // --- The fleets, each a list of groups: a drone carrier and its drones ---

        private List<PlannedFleet> fleets() {
            List<PlannedFleet> fleets = new ArrayList<>();
            Optional<JsonNode> array = requiredArray(root, FLEETS, "fleet");
            if (array.isEmpty()) {
                return fleets;
            }
            for (int index = 0; index < array.get().size(); index++) {
                String path = FLEETS + "[" + index + "]";
                Optional<PlannedFleet> fleet = fleet(array.get().get(index), path);
                if (fleet.isEmpty()) {
                    continue;
                }
                int first = fleets.indexOf(fleet.get());
                if (first >= 0) {
                    errors.add(new InputError(path, "is the same fleet as " + FLEETS + "["
                            + first + "], it would be scored twice"));
                    continue;
                }
                fleets.add(fleet.get());
            }
            return fleets;
        }

        private Optional<PlannedFleet> fleet(JsonNode fleet, String path) {
            if (!fleet.isObject()) {
                errors.add(new InputError(path, fleet + " is not valid, expected an object with"
                        + " its groups"));
                return Optional.empty();
            }
            refuseUnknownFields(fleet, path, FLEET_FIELDS);
            String groupsPath = path + "." + GROUPS;
            Optional<JsonNode> groups = requiredArray(fleet, groupsPath, "group");
            if (groups.isEmpty()) {
                return Optional.empty();
            }
            if (groups.get().size() > 1) {
                errors.add(new InputError(groupsPath, "has " + groups.get().size()
                        + " groups, expected one: a fleet of several drone carriers" + NOT_YET));
                return Optional.empty();
            }
            return group(groups.get().get(0), groupsPath + "[0]");
        }

        // { "droneCarrier": "swarm-carrier", "drones": { "side-scan-drone": 10 } }
        private Optional<PlannedFleet> group(JsonNode group, String path) {
            if (!group.isObject()) {
                errors.add(new InputError(path, group + " is not valid, expected an object such"
                        + " as { \"droneCarrier\": \"swarm-carrier\", \"drones\":"
                        + " { \"side-scan-drone\": 10 } }"));
                return Optional.empty();
            }
            refuseUnknownFields(group, path, GROUP_FIELDS);
            String carrierPath = path + "." + DRONE_CARRIER;
            Optional<String> carrierModel;
            if (group.get(DRONE_CARRIER) == null) {
                errors.add(new InputError(carrierPath, "is missing: drones launched from the ship"
                        + " come with #243"));
                carrierModel = Optional.empty();
            } else {
                carrierModel = requiredString(group, carrierPath);
            }
            Optional<DroneCarrierSpecification> carrier =
                    carrierModel.flatMap(model -> droneCarrier(model, carrierPath));
            Optional<Map<String, Integer>> drones = drones(group, path + "." + DRONES);
            if (carrierModel.isEmpty() || drones.isEmpty()) {
                return Optional.empty();
            }
            // Added as longs: two big counts could wrap around an int and pass.
            long droneCount = drones.get().values().stream().mapToLong(Integer::longValue).sum();
            carrier.filter(ship -> droneCount > ship.capacity())
                    .ifPresent(ship -> errors.add(new InputError(path, "has " + droneCount
                            + " drones, but " + ship.model() + " carries " + ship.capacity())));
            return Optional.of(new PlannedFleet(carrierModel.get(), drones.get()));
        }

        private Optional<DroneCarrierSpecification> droneCarrier(String model, String path) {
            List<String> known = catalog.droneCarrierModels();
            if (!known.contains(model)) {
                errors.add(new InputError(path, model + " is not a drone carrier of the catalog"
                        + closestOrAll(model, known)));
                return Optional.empty();
            }
            return Optional.of(catalog.droneCarrier(model));
        }

        // The models an evaluation can use: the demo models are left out (#204).
        private List<String> missionModels() {
            return catalog.models().stream()
                    .filter(model -> !catalog.specification(model).demoOnly())
                    .toList();
        }

        private boolean knownMissionModel(String model, String path) {
            List<String> missionModels = missionModels();
            if (missionModels.contains(model)) {
                return true;
            }
            if (catalog.models().contains(model)) {
                errors.add(new InputError(path, "is for the live demo only, expected one of: "
                        + String.join(", ", missionModels)));
            } else {
                errors.add(new InputError(path, "is not a drone model of the catalog"
                        + closestOrAll(model, missionModels)));
            }
            return false;
        }

        // { "side-scan-drone": 8, "hovering-drone": 2 }: each model with its number of drones.
        private Optional<Map<String, Integer>> drones(JsonNode group, String path) {
            JsonNode fleet = group.get(DRONES);
            if (fleet == null) {
                errors.add(new InputError(path, "is missing"));
                return Optional.empty();
            }
            if (!fleet.isObject()) {
                errors.add(new InputError(path, fleet + " is not valid, expected an object such"
                        + " as { \"side-scan-drone\": 10 }"));
                return Optional.empty();
            }
            if (fleet.isEmpty()) {
                errors.add(new InputError(path, "is empty, expected at least one drone model and"
                        + " its number of drones"));
                return Optional.empty();
            }
            Map<String, Integer> dronesByModel = new LinkedHashMap<>();
            boolean valid = true;
            for (Map.Entry<String, JsonNode> drones : fleet.properties()) {
                JsonNode count = drones.getValue();
                if (!knownMissionModel(drones.getKey(), path + "." + drones.getKey())) {
                    valid = false;
                } else if (!count.isIntegralNumber() || !count.canConvertToInt() || count.intValue() < 1) {
                    errors.add(new InputError(path + "." + drones.getKey(), count
                            + " is not valid, expected a whole number of drones of at least 1"));
                    valid = false;
                } else {
                    dronesByModel.put(drones.getKey(), count.intValue());
                }
            }
            return valid ? Optional.of(dronesByModel) : Optional.empty();
        }

        // --- The search patterns and their versions ---

        private List<SearchPatternVersion> searchPatterns() {
            List<SearchPatternVersion> versions = new ArrayList<>();
            JsonNode patterns = root.get(SEARCH_PATTERNS);
            if (patterns == null) {
                errors.add(new InputError(SEARCH_PATTERNS, "is missing"));
                return versions;
            }
            if (!patterns.isObject()) {
                errors.add(new InputError(SEARCH_PATTERNS, patterns
                        + " is not valid, expected an object with the search patterns to try"));
                return versions;
            }
            refuseUnknownFields(patterns, SEARCH_PATTERNS, PATTERN_FIELDS.keySet());
            if (patterns.isEmpty()) {
                errors.add(new InputError(SEARCH_PATTERNS, "is empty, expected at least one of: "
                        + String.join(", ", PATTERN_FIELDS.keySet())));
                return versions;
            }
            // The order the operator wrote, for the order of the fleets and of the results.
            for (Map.Entry<String, JsonNode> pattern : patterns.properties()) {
                if (PATTERN_FIELDS.containsKey(pattern.getKey())) {
                    versions.addAll(versions(pattern.getKey(), pattern.getValue()));
                }
            }
            return versions;
        }

        private List<SearchPatternVersion> versions(String pattern, JsonNode array) {
            String path = SEARCH_PATTERNS + "." + pattern;
            List<SearchPatternVersion> versions = new ArrayList<>();
            if (!array.isArray()) {
                errors.add(new InputError(path, array + " is not valid, expected a list of"
                        + " versions, for example [ {} ]"));
                return versions;
            }
            if (array.isEmpty()) {
                errors.add(new InputError(path, "is empty, expected at least one version"));
                return versions;
            }
            // Index in the file of each version read, to name the first of two equal ones.
            List<Integer> indexes = new ArrayList<>();
            Map<String, Integer> indexesByName = new LinkedHashMap<>();
            for (int index = 0; index < array.size(); index++) {
                String versionPath = path + "[" + index + "]";
                JsonNode node = array.get(index);
                if (!node.isObject()) {
                    errors.add(new InputError(versionPath,
                            node + " is not valid, expected an object"));
                    continue;
                }
                refuseUnknownFields(node, versionPath, PATTERN_FIELDS.get(pattern));
                Optional<SearchPatternVersion> version = version(pattern, node, versionPath);
                if (version.isEmpty()) {
                    continue;
                }
                for (int earlier = 0; earlier < versions.size(); earlier++) {
                    if (versions.get(earlier).sameSettings(version.get())) {
                        errors.add(new InputError(versionPath, "has the same settings as " + path
                                + "[" + indexes.get(earlier) + "], it would be scored twice"));
                        break;
                    }
                }
                int current = index;
                version.get().name().ifPresent(name -> {
                    Integer first = indexesByName.putIfAbsent(name, current);
                    if (first != null) {
                        errors.add(new InputError(versionPath + "." + NAME, "\"" + name
                                + "\" is already the name of " + path + "[" + first + "]"));
                    }
                });
                versions.add(version.get());
                indexes.add(index);
            }
            return versions;
        }

        private Optional<SearchPatternVersion> version(String pattern, JsonNode node,
                                                       String path) {
            int errorsBefore = errors.size();
            Optional<String> name = optionalName(node, path);
            SearchPatternVersion version = switch (pattern) {
                case "boids" -> boids(node, path)
                        .map(boids -> new SearchPatternVersion.Boids(name, boids)).orElse(null);
                case "lawnmower" -> lawnmower(node, path, name);
                case "lawnmowerSpread" -> spreadLawnmower(node, path, name);
                case "antColony" -> markHalfLife(node, path)
                        .map(halfLife -> new SearchPatternVersion.AntColony(name, halfLife))
                        .orElse(null);
                case "antColonyBoids" -> antColonyBoids(node, path, name);
                default -> throw new IllegalStateException("search pattern " + pattern);
            };
            return errors.size() > errorsBefore ? Optional.empty() : Optional.ofNullable(version);
        }

        private SearchPatternVersion antColonyBoids(JsonNode node, String path,
                                                    Optional<String> name) {
            Optional<BoidsConfig> boids = boids(node, path);
            Optional<Double> markWeight = optionalSetting(node, path, MARK_WEIGHT,
                    SearchPatternSettings.AntColonyBoids.DEFAULT_MARK_WEIGHT)
                    .filter(rule(path + "." + MARK_WEIGHT,
                            SearchPatternVersion.AntColonyBoids::markWeightProblem));
            Optional<Optional<Duration>> halfLife = markHalfLife(node, path);
            if (boids.isEmpty() || markWeight.isEmpty() || halfLife.isEmpty()) {
                return null;
            }
            return new SearchPatternVersion.AntColonyBoids(name, boids.get(), markWeight.get(),
                    halfLife.get());
        }

        // A missing weight or radius keeps the default of Boids.
        private Optional<BoidsConfig> boids(JsonNode node, String path) {
            BoidsConfig.Builder builder = BoidsConfig.builder();
            boolean valid = true;
            for (Map.Entry<String, BoidsField> field : BOIDS_FIELDS.entrySet()) {
                JsonNode value = node.get(field.getKey());
                if (value == null) {
                    continue;
                }
                String fieldPath = path + "." + field.getKey();
                Optional<Double> number = number(value, fieldPath)
                        .filter(rule(fieldPath, field.getValue().problemOf()));
                if (number.isEmpty()) {
                    valid = false;
                } else {
                    field.getValue().setter().accept(builder, number.get());
                }
            }
            return valid ? Optional.of(builder.build()) : Optional.empty();
        }

        // Both fields are read, so a wrong spacing and a wrong direction are reported together.
        private SearchPatternVersion lawnmower(JsonNode node, String path,
                                               Optional<String> name) {
            Optional<Optional<LineSpacing>> spacing = lineSpacing(node, path);
            Optional<Optional<LineDirection>> direction = lineDirection(node, path);
            if (spacing.isEmpty() || direction.isEmpty()) {
                return null;
            }
            return new SearchPatternVersion.Lawnmower(name, spacing.get(), direction.get());
        }

        // "southNorth" or "westEast"; no field: chosen for each mission (#225).
        private SearchPatternVersion spreadLawnmower(JsonNode node, String path,
                                                     Optional<String> name) {
            Optional<Optional<LineSpacing>> spacing = lineSpacing(node, path);
            Optional<Optional<LineDirection>> direction = lineDirection(node, path);
            if (spacing.isEmpty() || direction.isEmpty()) {
                return null;
            }
            return new SearchPatternVersion.SpreadLawnmower(name, spacing.get(), direction.get());
        }

        private Optional<Optional<LineDirection>> lineDirection(JsonNode node, String path) {
            JsonNode value = node.get(LINE_DIRECTION);
            if (value == null) {
                return Optional.of(Optional.empty());
            }
            LineDirection direction = value.isTextual() ? LINE_DIRECTIONS.get(value.textValue())
                    : null;
            if (direction == null) {
                errors.add(new InputError(path + "." + LINE_DIRECTION, value
                        + " is not valid, expected \"southNorth\" or \"westEast\", or no field"
                        + " to choose it for each mission"));
                return Optional.empty();
            }
            return Optional.of(Optional.of(direction));
        }

        // [35, 85] for lines in pairs, [46] for regular lines; no field: fitted to the sonars.
        private Optional<Optional<LineSpacing>> lineSpacing(JsonNode node, String path) {
            JsonNode value = node.get(LINE_SPACING);
            if (value == null) {
                return Optional.of(Optional.empty());
            }
            String fieldPath = path + "." + LINE_SPACING;
            String expected = " is not valid, expected one distance, or two with the shortest"
                    + " first, each of at least "
                    + PlainLength.of(LineSpacing.MIN_ASKED_METERS) + " m";
            if (!value.isArray() || value.isEmpty() || value.size() > 2) {
                errors.add(new InputError(fieldPath, value + expected));
                return Optional.empty();
            }
            for (JsonNode distance : value) {
                if (!distance.isNumber()) {
                    errors.add(new InputError(fieldPath, value + expected));
                    return Optional.empty();
                }
            }
            double within = value.get(0).doubleValue();
            double between = value.get(value.size() - 1).doubleValue();
            if (LineSpacing.askedProblem(within, between).isPresent()) {
                // The message gives the list as written, not the distances it became.
                errors.add(new InputError(fieldPath, value + expected));
                return Optional.empty();
            }
            return Optional.of(Optional.of(new LineSpacing(within, between)));
        }

        // No field: the marks never fade, a wreck does not move (ADR-0021).
        private Optional<Optional<Duration>> markHalfLife(JsonNode node, String path) {
            JsonNode value = node.get(MARK_HALF_LIFE);
            if (value == null) {
                return Optional.of(Optional.empty());
            }
            String fieldPath = path + "." + MARK_HALF_LIFE;
            Optional<Double> hours = number(value, fieldPath);
            if (hours.isEmpty()) {
                return Optional.empty();
            }
            long millis = Math.round(hours.get() * MILLIS_PER_HOUR);
            // At least one millisecond: below, the half-life would round to nothing.
            if (millis < 1) {
                errors.add(new InputError(fieldPath, value + " is not valid, expected a number"
                        + " of hours above 0, or no field for marks that never fade"));
                return Optional.empty();
            }
            return Optional.of(Optional.of(Duration.ofMillis(millis)));
        }

        private Optional<String> optionalName(JsonNode node, String path) {
            JsonNode value = node.get(NAME);
            if (value == null) {
                return Optional.empty();
            }
            if (!value.isString() || value.stringValue().isBlank()) {
                errors.add(new InputError(path + "." + NAME, value
                        + " is not valid, expected a name that is not blank"));
                return Optional.empty();
            }
            return Optional.of(value.stringValue().trim());
        }

        // --- Shared readers ---

        /** A filter that keeps a value the domain accepts, and adds the error of the others. */
        private Predicate<Double> rule(
                String field, DoubleFunction<Optional<String>> problemOf) {
            return value -> noProblem(field, problemOf.apply(value));
        }

        // The message gives the value as written in the file: "1e1 is not valid" stays "1e1".
        private boolean noProblem(String field, Optional<String> problem) {
            problem.ifPresent(text -> errors.add(new InputError(field,
                    withWrittenValue(text, writtenValue(field)))));
            return problem.isEmpty();
        }

        // The node of a field from its whole path, such as searchPatterns.boids[0].markWeight.
        private JsonNode writtenValue(String path) {
            JsonNode node = root;
            for (String part : path.split("\\.")) {
                int bracket = part.indexOf('[');
                String name = bracket < 0 ? part : part.substring(0, bracket);
                node = node == null ? null : node.get(name);
                if (bracket >= 0 && node != null) {
                    node = node.get(Integer.parseInt(
                            part.substring(bracket + 1, part.length() - 1)));
                }
            }
            return node;
        }

        private Optional<JsonNode> requiredArray(JsonNode parent, String path, String element) {
            JsonNode value = parent.get(lastPart(path));
            if (value == null) {
                errors.add(new InputError(path, "is missing"));
                return Optional.empty();
            }
            if (!value.isArray()) {
                errors.add(new InputError(path, value + " is not valid, expected a list"));
                return Optional.empty();
            }
            if (value.isEmpty()) {
                errors.add(new InputError(path, "is empty, expected at least one " + element));
                return Optional.empty();
            }
            return Optional.of(value);
        }

        private Optional<String> requiredString(JsonNode parent, String path) {
            JsonNode value = parent.get(lastPart(path));
            if (value == null) {
                errors.add(new InputError(path, "is missing"));
                return Optional.empty();
            }
            if (!value.isString() || value.stringValue().isBlank()) {
                errors.add(new InputError(path, value + " is not valid, expected a name"));
                return Optional.empty();
            }
            return Optional.of(value.stringValue().trim());
        }

        // A missing optional field is never silent: the operator sees the value used (#161).
        private Optional<Double> optionalNumber(String field, double defaultValue) {
            JsonNode value = root.get(field);
            if (value == null) {
                logDefault(field, defaultValue);
                return Optional.of(defaultValue);
            }
            return number(value, field);
        }

        private Optional<Double> optionalSetting(JsonNode node, String path, String field,
                                                 double defaultValue) {
            JsonNode value = node.get(field);
            return value == null ? Optional.of(defaultValue) : number(value, path + "." + field);
        }

        private Optional<Long> optionalWholeNumber(String field, long defaultValue) {
            JsonNode value = root.get(field);
            if (value == null) {
                logDefault(field, defaultValue);
                return Optional.of(defaultValue);
            }
            if (!value.isIntegralNumber() || !value.canConvertToLong()) {
                errors.add(new InputError(field, value + " is not valid, expected a whole"
                        + " number"));
                return Optional.empty();
            }
            return Optional.of(value.longValue());
        }

        private Optional<Double> number(JsonNode value, String path) {
            if (!value.isNumber()) {
                errors.add(new InputError(path, value + " is not valid, expected a number"));
                return Optional.empty();
            }
            // 1e999 is read as an infinity: refused here, with the other errors of the file.
            if (!Double.isFinite(value.doubleValue())) {
                errors.add(new InputError(path, value
                        + " is not valid, expected a finite number"));
                return Optional.empty();
            }
            return Optional.of(value.doubleValue());
        }

        // An unknown field is refused: a typo such as "cohesionWeigth" must not be ignored.
        private void refuseUnknownFields(JsonNode object, String path, Set<String> known) {
            for (Map.Entry<String, JsonNode> property : object.properties()) {
                String name = property.getKey();
                String fullName = path.isEmpty() ? name : path + "." + name;
                if (REMOVED_FIELDS.containsKey(name) && !known.contains(name)) {
                    errors.add(new InputError(fullName, REMOVED_FIELDS.get(name)));
                } else if (!known.contains(name)) {
                    errors.add(new InputError(fullName, "is not a field of the evaluation plan"
                            + " file" + ClosestName.among(name, known)
                                    .map(field -> ", did you mean " + field + "?").orElse("")));
                }
            }
        }
    }

    /** How a field of a version sets Boids, and its rule. */
    private record BoidsField(BiConsumer<BoidsConfig.Builder, Double> setter,
                              DoubleFunction<Optional<String>> problemOf) {}

    private static Map<String, BoidsField> boidsFields() {
        Map<String, BoidsField> fields = new LinkedHashMap<>();
        fields.put("separationWeight",
                new BoidsField(BoidsConfig.Builder::separationWeight, BoidsConfig::weightProblem));
        fields.put("alignmentWeight",
                new BoidsField(BoidsConfig.Builder::alignmentWeight, BoidsConfig::weightProblem));
        fields.put("cohesionWeight",
                new BoidsField(BoidsConfig.Builder::cohesionWeight, BoidsConfig::weightProblem));
        fields.put("wanderWeight",
                new BoidsField(BoidsConfig.Builder::wanderWeight, BoidsConfig::weightProblem));
        fields.put("boundaryRepulsionRadiusMeters", new BoidsField(
                BoidsConfig.Builder::boundaryRepulsionRadius, BoidsConfig::radiusProblem));
        fields.put("boundaryRepulsionWeight", new BoidsField(
                BoidsConfig.Builder::boundaryRepulsionWeight, BoidsConfig::weightProblem));
        fields.put("obstacleAvoidanceRadiusMeters", new BoidsField(
                BoidsConfig.Builder::obstacleAvoidanceRadius, BoidsConfig::radiusProblem));
        fields.put("obstacleAvoidanceWeight", new BoidsField(
                BoidsConfig.Builder::obstacleAvoidanceWeight, BoidsConfig::weightProblem));
        return fields;
    }

    private static Map<String, Set<String>> patternFields() {
        Set<String> boids = new LinkedHashSet<>(BOIDS_FIELDS.keySet());
        boids.add(NAME);
        Set<String> antColonyBoids = new LinkedHashSet<>(boids);
        antColonyBoids.add(MARK_WEIGHT);
        antColonyBoids.add(MARK_HALF_LIFE);
        Map<String, Set<String>> fields = new LinkedHashMap<>();
        fields.put("boids", boids);
        fields.put("lawnmower", Set.of(NAME, LINE_SPACING, LINE_DIRECTION));
        fields.put("lawnmowerSpread", Set.of(NAME, LINE_SPACING, LINE_DIRECTION));
        fields.put("antColony", Set.of(NAME, MARK_HALF_LIFE));
        fields.put("antColonyBoids", antColonyBoids);
        return fields;
    }

    /** ", did you mean x?" for a typo, otherwise the whole list. */
    private static String closestOrAll(String name, List<String> known) {
        return ClosestName.among(name, Set.copyOf(known))
                .map(closest -> ", did you mean " + closest + "?")
                .orElse(", expected one of: " + String.join(", ", known));
    }

    private static void logDefault(String field, Object defaultValue) {
        LOG.info("{} not set in the evaluation plan file: {} by default", field, defaultValue);
    }

    private static String lastPart(String path) {
        return path.substring(path.lastIndexOf('.') + 1);
    }

    /** "-1.0 is not valid, ..." with the value as written in the file: "-1 is not valid...". */
    private static String withWrittenValue(String problem, JsonNode written) {
        return written + problem.substring(problem.indexOf(" is not valid"));
    }

    /** A length without a useless ".0": "1" for 1.0. */
    private static final class PlainLength {

        private PlainLength() {}

        static String of(double meters) {
            return meters == Math.rint(meters) ? Long.toString((long) meters)
                    : Double.toString(meters);
        }
    }
}
