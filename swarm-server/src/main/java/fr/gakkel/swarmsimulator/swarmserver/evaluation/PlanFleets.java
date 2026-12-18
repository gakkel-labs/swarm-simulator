package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCarrierSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCatalog;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneGroup;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan.CarrierFleets;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan.PlannedFleet;
import fr.gakkel.swarmsimulator.swarmserver.domain.EvaluationPlan;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternVersion;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The fleet configurations of an evaluation plan (#239): every fleet of every drone carrier, each
 * with every version of the search patterns, built with the specifications of the drone catalog.
 * The search pattern of each version is fitted to the drones of each fleet (the cells of the ant
 * colonies, a line spacing left to the sonars).
 *
 * <p>The plan is checked against the catalog when it is read: here, a model missing from the
 * catalog or a fleet too big for its drone carrier is a bug, and throws.
 */
public final class PlanFleets implements FleetsToTry {

    // Built once: the same plan always gives the same fleets, in the same order (ADR-0010).
    private final Map<FleetConfiguration, SearchPatternVersion> versionsByFleet;

    /**
     * @throws fr.gakkel.swarmsimulator.swarmserver.domain.UnknownDroneModelException when a fleet
     *         names a drone model missing from {@code catalog}
     * @throws fr.gakkel.swarmsimulator.swarmserver.domain.UnknownDroneCarrierModelException when
     *         a drone carrier is missing from {@code catalog}
     * @throws IllegalArgumentException when a fleet is too big for its drone carrier
     */
    public PlanFleets(EvaluationPlan plan, DroneCatalog catalog) {
        Objects.requireNonNull(plan, "plan");
        Objects.requireNonNull(catalog, "catalog");
        versionsByFleet = new LinkedHashMap<>();
        for (CarrierFleets carrierFleets : plan.droneCarriers()) {
            DroneCarrierSpecification carrier =
                    catalog.droneCarrier(carrierFleets.droneCarrierModel());
            for (PlannedFleet plannedFleet : carrierFleets.fleets()) {
                List<DroneGroup> groups = groups(plannedFleet, catalog);
                for (SearchPatternVersion version : plan.searchPatternVersions()) {
                    FleetConfiguration fleet =
                            new FleetConfiguration(groups, version.fittedTo(groups))
                                    .withDroneCarrier(carrier);
                    // Two versions that give the same settings for this fleet: scored once.
                    versionsByFleet.putIfAbsent(fleet, version);
                }
            }
        }
    }

    @Override
    public List<FleetConfiguration> fleets() {
        return List.copyOf(versionsByFleet.keySet());
    }

    /** The name of the version {@code fleet} was built from, or empty when it has none. */
    public Optional<String> versionName(FleetConfiguration fleet) {
        return Optional.ofNullable(versionsByFleet.get(fleet))
                .flatMap(SearchPatternVersion::name);
    }

    private static List<DroneGroup> groups(PlannedFleet fleet, DroneCatalog catalog) {
        List<DroneGroup> groups = new ArrayList<>();
        fleet.dronesByModel().forEach((model, count) ->
                groups.add(new DroneGroup(catalog.specification(model), count)));
        return groups;
    }
}
