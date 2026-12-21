package fr.gakkel.swarmsimulator.swarmserver.scoring;

import fr.gakkel.swarmsimulator.swarmserver.config.EvaluationSettings;
import fr.gakkel.swarmsimulator.swarmserver.config.InputError;
import fr.gakkel.swarmsimulator.swarmserver.config.InvalidInputException;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.ForcedLossProfile;
import fr.gakkel.swarmsimulator.swarmserver.domain.ForcedLossSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.LossRiskLevel;
import fr.gakkel.swarmsimulator.swarmserver.domain.Mission;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.LossCase;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.PlanFleets;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.ResilienceScoring;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.ScenarioResilience;
import fr.gakkel.swarmsimulator.swarmserver.evaluation.ScenarioSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Measures how each fleet configuration of the evaluation plan holds up when it loses drones
 * (#234, ADR-0027). Each scenario runs once without loss, then once for each loss case of the
 * {@code forcedLosses} part of the plan; the report compares each run with its twin.
 *
 * <p>Reads the same mission and plan files as the optimizer. Every input is checked before the
 * first simulation; a wrong one stops the command with exit code 2.
 */
public final class ResilienceCommand {

    private static final Logger LOG = LoggerFactory.getLogger(ResilienceCommand.class);

    private ResilienceCommand() {}

    /** One fleet configuration to test, with its name in the report. */
    record Labelled(String label, ResilienceScoring scoring) {}

    /** What the command checks and builds before its first simulation. */
    record Prepared(EvaluationSettings settings, List<Labelled> scorings,
                    long totalSimulationCount) {}

    public static void main(String[] args) {
        Optional<Prepared> prepared = CommandStart.prepare(
                () -> prepare(EvaluationSettings.load()), System.err);
        if (prepared.isEmpty()) {
            System.exit(CommandStart.INVALID_INPUT_EXIT_CODE);
            return;
        }
        Mission mission = prepared.get().settings().mission();
        ForcedLossSettings forcedLosses = prepared.get().settings().plan().forcedLosses();
        if (mission.lossRisk() != LossRiskLevel.NONE) {
            LOG.warn("Loss risk {} of the mission not used: the resilience test only loses the"
                    + " drones it chooses", mission.lossRisk());
        }
        int threadCount = ParallelScoring.defaultThreadCount();
        LOG.info("Resilience - {} configurations | {} scenarios | {} to {} drones lost | profiles"
                        + " {} | {} simulations in all | {} threads",
                prepared.get().scorings().size(), forcedLosses.scenarioCount(),
                forcedLosses.minDrones(), forcedLosses.maxDrones(),
                forcedLosses.profiles().stream().map(ForcedLossProfile::settingName).toList(),
                prepared.get().totalSimulationCount(), threadCount);
        ParallelScoring parallel = new ParallelScoring(threadCount);
        long startNanos = System.nanoTime();
        for (Labelled labelled : prepared.get().scorings()) {
            ResilienceScoring scoring = labelled.scoring();
            scoring.whyNotPossible().ifPresent(reason ->
                    LOG.warn("Configuration not possible - {}: {}", labelled.label(), reason));
            ProgressDisplay progress = new ProgressDisplay(scoring.scenarioCount(), System.out);
            if (System.console() != null) {
                progress.start();
            }
            List<ScenarioResilience> scenarios;
            try {
                scenarios = parallel.run(scoring.scenarioCount(), scoring::simulate,
                        progress::simulationDone);
            } finally {
                progress.finish();
            }
            LOG.info("Resilience of {}{}{}", labelled.label(), System.lineSeparator(),
                    scoring.report(scenarios).describe().stripTrailing());
        }
        LOG.info("Resilience done in {} s", String.format(Locale.ROOT, "%.0f",
                (System.nanoTime() - startNanos) / 1e9));
    }

    /** Checks the plan and builds the test of every configuration. */
    static Prepared prepare(EvaluationSettings settings) {
        EvaluationPlan plan = settings.plan();
        Optional<String> problem = plan.forcedLossesProblem();
        if (problem.isPresent()) {
            throw new InvalidInputException("evaluation plan",
                    List.of(new InputError("forcedLosses.minDrones", problem.get())));
        }
        ForcedLossSettings forcedLosses = plan.forcedLosses();
        List<LossCase> lossCases = LossCase.all(forcedLosses.profiles(),
                forcedLosses.minDrones(), forcedLosses.maxDrones());
        ScenarioSet scenarioSet = ScenarioSet.draw(settings.mission(),
                forcedLosses.scenarioCount(), plan.seed());
        PlanFleets planFleets = new PlanFleets(plan, settings.catalog());
        List<Labelled> scorings = new ArrayList<>();
        long totalSimulationCount = 0;
        for (FleetConfiguration fleet : planFleets.fleets()) {
            ResilienceScoring scoring = new ResilienceScoring(fleet, settings.mission(),
                    scenarioSet, lossCases, plan.safeDistanceMeters());
            String label = fleet.droneCount() + " drones, "
                    + ScoringCommand.describe(fleet.searchPattern())
                    + planFleets.versionName(fleet).map(name -> " '" + name + "'").orElse("");
            scorings.add(new Labelled(label, scoring));
            totalSimulationCount += (long) scoring.scenarioCount() * scoring.runsPerScenario();
        }
        return new Prepared(settings, scorings, totalSimulationCount);
    }
}
