package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.util.List;

/** A fleet configuration names a drone carrier model that is not in the drone catalog. */
public final class UnknownDroneCarrierModelException extends IllegalArgumentException {

    public UnknownDroneCarrierModelException(String model, List<String> knownModels) {
        super("Unknown drone carrier model '" + model + "'. "
                + (knownModels.isEmpty()
                        ? "The drone catalog has no drone carrier."
                        : "Known drone carrier models: " + String.join(", ", knownModels)));
    }
}
