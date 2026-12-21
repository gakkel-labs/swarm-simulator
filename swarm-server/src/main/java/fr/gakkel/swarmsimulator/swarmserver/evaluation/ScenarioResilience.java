package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.simulation.SimulationResult;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * The runs of one scenario in a resilience test (#234): the run without loss, and its twins with
 * forced losses, on the same scenario and seed. Comparing a twin with its run without loss shows
 * the effect of the losses alone.
 *
 * @param withLosses the run of each loss case the fleet can take, in the order of the cases;
 *                   empty when the fleet configuration is not possible
 */
public record ScenarioResilience(SimulationResult withoutLoss,
                                 Map<LossCase, SimulationResult> withLosses) {

    public ScenarioResilience {
        Objects.requireNonNull(withoutLoss, "withoutLoss");
        withLosses = Collections.unmodifiableMap(
                new LinkedHashMap<>(Objects.requireNonNull(withLosses, "withLosses")));
    }
}
