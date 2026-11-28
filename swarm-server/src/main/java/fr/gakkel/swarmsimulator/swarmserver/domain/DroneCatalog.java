package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * The drone models and the drone carrier models available for a mission, each with its
 * specification (ADR-0011, ADR-0014). A fleet configuration picks its models here, by name.
 *
 * <p>The catalog does not know where it comes from: a {@link DroneCatalogRepository} loads it
 * (a JSON file today, the database later). A catalog may have no drone carrier: the live demo
 * does not use one.
 */
public final class DroneCatalog {

    // LinkedHashMaps keep the order of the catalog: the first drone model is the default one.
    private final Map<String, DroneSpecification> specificationsByModel;
    private final Map<String, DroneCarrierSpecification> droneCarriersByModel;

    /** A catalog of drones with no drone carrier, as for the live demo. */
    public DroneCatalog(List<DroneSpecification> specifications) {
        this(specifications, List.of());
    }

    public DroneCatalog(List<DroneSpecification> specifications,
                        List<DroneCarrierSpecification> droneCarriers) {
        Objects.requireNonNull(specifications, "specifications");
        if (specifications.isEmpty()) {
            throw new IllegalArgumentException("a drone catalog needs at least one drone model");
        }
        this.specificationsByModel =
                byModel(specifications, DroneSpecification::model, "drone model");
        this.droneCarriersByModel = byModel(Objects.requireNonNull(droneCarriers, "droneCarriers"),
                DroneCarrierSpecification::model, "drone carrier model");
    }

    /**
     * The specification of {@code model}.
     *
     * @throws UnknownDroneModelException when the catalog has no such model
     */
    public DroneSpecification specification(String model) {
        DroneSpecification specification = specificationsByModel.get(model);
        if (specification == null) {
            throw new UnknownDroneModelException(model, models());
        }
        return specification;
    }

    /** The model used when the configuration names none: the first one of the catalog. */
    public DroneSpecification defaultSpecification() {
        return specificationsByModel.values().iterator().next();
    }

    /** The names of every drone model, in the order of the catalog. */
    public List<String> models() {
        return List.copyOf(specificationsByModel.keySet());
    }

    /**
     * The drone carrier {@code model}.
     *
     * @throws UnknownDroneCarrierModelException when the catalog has no such drone carrier
     */
    public DroneCarrierSpecification droneCarrier(String model) {
        DroneCarrierSpecification droneCarrier = droneCarriersByModel.get(model);
        if (droneCarrier == null) {
            throw new UnknownDroneCarrierModelException(model, droneCarrierModels());
        }
        return droneCarrier;
    }

    /** The names of every drone carrier model, in the order of the catalog. */
    public List<String> droneCarrierModels() {
        return List.copyOf(droneCarriersByModel.keySet());
    }

    private static <T> Map<String, T> byModel(List<T> values, Function<T, String> modelOf,
                                              String kind) {
        Map<String, T> byModel = new LinkedHashMap<>();
        for (T value : values) {
            Objects.requireNonNull(value, kind);
            String model = modelOf.apply(value);
            if (byModel.putIfAbsent(model, value) != null) {
                throw new IllegalArgumentException(
                        kind + " '" + model + "' is twice in the catalog");
            }
        }
        return byModel;
    }
}
