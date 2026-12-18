package fr.gakkel.swarmsimulator.swarmserver.config;

import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCatalog;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.EvaluationPlan;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.TreeSet;

/**
 * What a scoring or the optimizer reads before its first simulation (ADR-0022): the mission from
 * the mission file, the evaluation plan from its file, and the drone catalog the plan names its
 * models in.
 *
 * <p>The two files are given with {@code SWARM_MISSION_FILE} and
 * {@code SWARM_EVALUATION_PLAN_FILE}; neither has a default. Every wrong input is reported at once
 * (#161): the keys moved to the files, then the errors of both files together, the drone carriers
 * and drone models checked against the catalog in the same list.
 *
 * @param mission the problem: search area, seabed, drop point, limit time…
 * @param plan    what is tried and how it is scored
 * @param catalog the drone models and drone carriers the plan names
 */
public record EvaluationSettings(Mission mission, EvaluationPlan plan, DroneCatalog catalog) {

    private static final Logger LOG = LoggerFactory.getLogger(EvaluationSettings.class);

    private static final String SETTINGS = "The settings (environment variables and"
            + " application.properties)";

    private static final String MISSION_FILE_KEYS = "SWARM_MISSION_FILE / swarm.mission-file";
    private static final String PLAN_FILE_KEYS =
            "SWARM_EVALUATION_PLAN_FILE / swarm.evaluation-plan-file";

    /** A key moved to a file, and the field of the file that replaces it. */
    private record MovedKey(String variable, String property, String field, boolean toPlan) {}

    private static final List<MovedKey> MOVED_KEYS = List.of(
            // The mission, moved by #161.
            toMission("SWARM_SCORING_SEARCH_AREA_WIDTH", "swarm.scoring.search-area.width",
                    "searchArea.widthMeters"),
            toMission("SWARM_SCORING_SEARCH_AREA_LENGTH", "swarm.scoring.search-area.length",
                    "searchArea.lengthMeters"),
            toMission("SWARM_SCORING_SEABED_DEPTH", "swarm.scoring.seabed.depth",
                    "seabedDepthMeters"),
            toMission("SWARM_SCORING_DROP_POINT", "swarm.scoring.drop-point", "dropPoint"),
            toMission("SWARM_SCORING_LIMIT_TIME_HOURS", "swarm.scoring.limit-time-hours",
                    "limitTimeHours"),
            toMission("SWARM_SCORING_COVERAGE_THRESHOLD_PERCENT",
                    "swarm.scoring.coverage-threshold-percent", "coverageThresholdPercent"),
            toMission("SWARM_SCORING_STOP_COVERAGE_PERCENT",
                    "swarm.scoring.stop-coverage-percent", "stopCoveragePercent"),
            toMission("SWARM_SCORING_NO_WRECK_SHARE_PERCENT",
                    "swarm.scoring.no-wreck-share-percent", "noWreckSharePercent"),
            // What is tried and how it is scored, moved by #239.
            toPlan("SWARM_SCORING_DRONE_CARRIER", "swarm.scoring.drone-carrier",
                    "droneCarriers[].model"),
            toPlan("SWARM_SCORING_FLEET", "swarm.scoring.fleet", "droneCarriers[].fleets"),
            toPlan("SWARM_SCORING_SEARCH_PATTERN", "swarm.scoring.search-pattern",
                    "searchPatterns"),
            toPlan("SWARM_SCORING_LAWNMOWER_LINE_SPACING", "swarm.scoring.lawnmower.line-spacing",
                    "searchPatterns.lawnmower[].lineSpacingMeters"),
            toPlan("SWARM_SCORING_SIMULATION_COUNT", "swarm.scoring.simulation-count",
                    "simulationCount"),
            toPlan("SWARM_OPTIMIZER_DRONE_COUNTS", "swarm.optimizer.drone-counts",
                    "droneCarriers[].fleets"),
            toPlan("SWARM_OPTIMIZER_SEARCH_PATTERNS", "swarm.optimizer.search-patterns",
                    "searchPatterns"),
            toPlan("SWARM_OPTIMIZER_LINE_SPACINGS", "swarm.optimizer.line-spacings",
                    "searchPatterns.lawnmower[].lineSpacingMeters"),
            toPlan("SWARM_OPTIMIZER_SUCCESS_THRESHOLD_PERCENT",
                    "swarm.optimizer.success-threshold-percent", "successThresholdPercent"),
            toPlan("SWARM_ANT_COLONY_MARK_HALF_LIFE_HOURS",
                    "swarm.ant-colony.mark-half-life-hours",
                    "searchPatterns.antColony[].markHalfLifeHours"),
            toPlan("SWARM_ANT_COLONY_BOIDS_MARK_WEIGHT", "swarm.ant-colony-boids.mark-weight",
                    "searchPatterns.antColonyBoids[].markWeight"));

    public EvaluationSettings {
        Objects.requireNonNull(mission, "mission");
        Objects.requireNonNull(plan, "plan");
        Objects.requireNonNull(catalog, "catalog");
    }

    /** The settings of the optimizer, from the environment and the properties file. */
    public static EvaluationSettings load() {
        return load(System.getenv(), Settings.loadClasspathProperties());
    }

    /** The settings of a scoring: a plan of exactly one fleet configuration. */
    public static EvaluationSettings loadOneConfiguration() {
        return loadOneConfiguration(System.getenv(), Settings.loadClasspathProperties());
    }

    /**
     * @throws InvalidInputException with every wrong input: a moved key, a missing file, the
     *         errors of both files, a catalog that cannot be read
     */
    static EvaluationSettings load(Map<String, String> env, Properties props) {
        // A typo in a key would give a score on a value nobody chose: said before any simulation.
        KnownSettingKeys.unknownKeys(env, props).forEach(LOG::warn);
        liveDemoKeyWarnings(env, props).forEach(LOG::warn);

        List<InputError> settingErrors = movedKeyErrors(env, props);
        Optional<String> missionPath = requiredPath(env, props, "SWARM_MISSION_FILE",
                "swarm.mission-file", "mission file", "examples/mission.json", settingErrors);
        Optional<String> planPath = requiredPath(env, props, "SWARM_EVALUATION_PLAN_FILE",
                "swarm.evaluation-plan-file", "evaluation plan file",
                "examples/evaluation-plan.json", settingErrors);
        if (!settingErrors.isEmpty()) {
            throw new InvalidInputException(SETTINGS, settingErrors);
        }
        // The plan is checked against the catalog: a catalog that cannot be read stops here.
        DroneCatalog catalog = loadCatalog(droneCatalogLocation(env, props));

        List<InvalidInputException> wrongFiles = new ArrayList<>();
        Mission mission = null;
        EvaluationPlan plan = null;
        try {
            mission = JsonMissionFile.read(Path.of(missionPath.orElseThrow()));
        } catch (InvalidInputException wrongMission) {
            wrongFiles.add(wrongMission);
        }
        try {
            plan = JsonEvaluationPlanFile.read(Path.of(planPath.orElseThrow()), catalog);
        } catch (InvalidInputException wrongPlan) {
            wrongFiles.add(wrongPlan);
        }
        if (!wrongFiles.isEmpty()) {
            throw InvalidInputException.combine(wrongFiles);
        }
        return new EvaluationSettings(mission, plan, catalog);
    }

    /**
     * @throws InvalidInputException as {@link #load(Map, Properties)}, and naming each list of
     *         the plan with more than one value
     */
    static EvaluationSettings loadOneConfiguration(Map<String, String> env, Properties props) {
        EvaluationSettings settings = load(env, props);
        Map<String, String> problems = settings.plan().singleConfigurationProblems();
        if (!problems.isEmpty()) {
            List<InputError> errors = new ArrayList<>();
            problems.forEach((field, problem) -> errors.add(new InputError(field, problem)));
            throw new InvalidInputException(
                    Settings.raw(env, props, "SWARM_EVALUATION_PLAN_FILE",
                            "swarm.evaluation-plan-file").orElseThrow().trim(), errors);
        }
        return settings;
    }

    /**
     * Loads the drone catalog at {@code location}. A catalog that cannot be read or is not valid
     * is a wrong input of the operator, not a bug of the server.
     *
     * @throws InvalidInputException naming the catalog and what is wrong with it
     */
    static DroneCatalog loadCatalog(String location) {
        try {
            return JsonDroneCatalogRepository.fromLocation(location).load();
        } catch (IllegalStateException exception) {
            throw new InvalidInputException(location,
                    List.of(new InputError("file", exception.getMessage())));
        }
    }

    /**
     * One warning for each key of the live demo that is set: an evaluation does not read it,
     * and the operator could think it did.
     */
    static List<String> liveDemoKeyWarnings(Map<String, String> env, Properties props) {
        List<String> warnings = new ArrayList<>();
        Settings.raw(env, props, "SWARM_SEED", "swarm.seed").ifPresent(seed ->
                warnings.add("SWARM_SEED / swarm.seed is for the live demo only: the seed of an"
                        + " evaluation is the field 'seed' of the evaluation plan file"));
        TreeSet<String> boidsKeys = new TreeSet<>();
        env.keySet().stream().filter(key -> key.startsWith("SWARM_BOIDS_"))
                .forEach(boidsKeys::add);
        props.stringPropertyNames().stream().filter(key -> key.startsWith("swarm.boids."))
                .forEach(boidsKeys::add);
        boidsKeys.forEach(key -> warnings.add(key + " is for the live demo only: the Boids"
                + " weights of an evaluation are in the field 'searchPatterns.boids' of the"
                + " evaluation plan file"));
        Settings.raw(env, props, "SWARM_LOSS_RISK_LEVEL", "swarm.loss-risk.level").ifPresent(
                level -> warnings.add("SWARM_LOSS_RISK_LEVEL / swarm.loss-risk.level is for the"
                        + " live demo only: the loss risk of an evaluation is the field"
                        + " 'lossRisk' of the mission file"));
        return warnings;
    }

    // A key moved to a file must not be ignored without a word: the operator would think the
    // evaluation used it.
    private static List<InputError> movedKeyErrors(Map<String, String> env, Properties props) {
        List<InputError> errors = new ArrayList<>();
        for (MovedKey key : MOVED_KEYS) {
            if (Settings.raw(env, props, key.variable(), key.property()).isPresent()) {
                errors.add(new InputError(key.variable() + " / " + key.property(), "was moved to"
                        + (key.toPlan() ? " the evaluation plan file" : " the mission file")
                        + " (ADR-0022): remove it and set the field '" + key.field()
                        + "' of the file given with "
                        + (key.toPlan() ? "SWARM_EVALUATION_PLAN_FILE" : "SWARM_MISSION_FILE")));
            }
        }
        if (Settings.raw(env, props, "SWARM_SCORING_DRONE_CATALOG", "swarm.scoring.drone-catalog")
                .isPresent()) {
            errors.add(new InputError("SWARM_SCORING_DRONE_CATALOG / swarm.scoring.drone-catalog",
                    "was removed: the demo and the evaluations read one catalog, set with"
                            + " SWARM_DRONE_CATALOG / swarm.drone-catalog (#204)"));
        }
        return errors;
    }

    private static Optional<String> requiredPath(Map<String, String> env, Properties props,
                                                 String variable, String property, String file,
                                                 String example, List<InputError> errors) {
        Optional<String> path = Settings.raw(env, props, variable, property)
                .map(String::trim).filter(value -> !value.isEmpty());
        if (path.isEmpty()) {
            errors.add(new InputError(variable + " / " + property, "is missing, expected the"
                    + " path of the " + file + ", for example " + example));
        }
        return path;
    }

    // The same catalog as the demo (#204).
    private static String droneCatalogLocation(Map<String, String> env, Properties props) {
        return Settings.raw(env, props, "SWARM_DRONE_CATALOG", "swarm.drone-catalog")
                .orElse(Settings.DEFAULT_DRONE_CATALOG);
    }

    private static MovedKey toMission(String variable, String property, String field) {
        return new MovedKey(variable, property, field, false);
    }

    private static MovedKey toPlan(String variable, String property, String field) {
        return new MovedKey(variable, property, field, true);
    }
}
