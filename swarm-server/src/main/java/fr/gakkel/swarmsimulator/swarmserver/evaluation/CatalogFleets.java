package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCarrierSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCatalog;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneGroup;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The fleets of the first version of the optimizer (#83), built from the drone catalog: one drone
 * model per fleet, each number of drones asked for, each search pattern. The models made for the
 * live demo are left out, and so are the fleets the drone carrier cannot take.
 *
 * <p>The search patterns tried are chosen by the operator ({@link SearchPatternsToTry}): Boids,
 * the lawnmower, or both. For the lawnmower, the line spacings come from the sonar of each model:
 * the lines that fit the sensor (in pairs for a side-scan sonar) and, when the sensor has one,
 * regular lines that see the seabed twice. No spacing is the best everywhere (#156): the operator
 * can give the spacings to try for a model instead (#227).
 */
public final class CatalogFleets implements FleetsToTry {

    private final DroneCatalog catalog;
    private final DroneCarrierSpecification droneCarrier;
    private final List<Integer> droneCounts;
    private final SearchPatternsToTry searchPatterns;

    /**
     * @param catalog      the drone models to try
     * @param droneCarrier the drone carrier of every fleet
     * @param droneCounts  the numbers of drones to try, each at least 1
     * @param boids        the Boids settings of the fleets that flock
     */
    public CatalogFleets(DroneCatalog catalog, DroneCarrierSpecification droneCarrier,
                         List<Integer> droneCounts, BoidsConfig boids) {
        this(catalog, droneCarrier, droneCounts, SearchPatternsToTry.all(boids));
    }

    /**
     * @param catalog        the drone models to try
     * @param droneCarrier   the drone carrier of every fleet
     * @param droneCounts    the numbers of drones to try, each at least 1
     * @param searchPatterns the search patterns to try (#227)
     */
    public CatalogFleets(DroneCatalog catalog, DroneCarrierSpecification droneCarrier,
                         List<Integer> droneCounts, SearchPatternsToTry searchPatterns) {
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.droneCarrier = Objects.requireNonNull(droneCarrier, "droneCarrier");
        this.droneCounts = List.copyOf(Objects.requireNonNull(droneCounts, "droneCounts"));
        this.searchPatterns = Objects.requireNonNull(searchPatterns, "searchPatterns");
        for (String model : searchPatterns.lineSpacingsByModel().keySet()) {
            if (!catalog.models().contains(model)) {
                throw new IllegalArgumentException("line spacings for drone model '" + model
                        + "', which is not in the catalog: " + catalog.models());
            }
            if (catalog.specification(model).demoOnly()) {
                throw new IllegalArgumentException("line spacings for drone model '" + model
                        + "', which is for the live demo only: the optimizer leaves it out");
            }
        }
        if (this.droneCounts.isEmpty()) {
            throw new IllegalArgumentException("the optimizer needs at least one drone count");
        }
        for (int count : this.droneCounts) {
            if (count < 1) {
                throw new IllegalArgumentException("a drone count must be >= 1, got " + count);
            }
        }
        if (Set.copyOf(this.droneCounts).size() != this.droneCounts.size()) {
            throw new IllegalArgumentException("a drone count is given twice in "
                    + this.droneCounts + ": the same fleets would be scored twice");
        }
    }

    /**
     * {@inheritDoc}
     *
     * @throws IllegalArgumentException when no fleet can be built: every drone count is above
     *         the capacity of the drone carrier, or the catalog has only demo-only models
     */
    @Override
    public List<FleetConfiguration> fleets() {
        List<FleetConfiguration> fleets = new ArrayList<>();
        for (String model : catalog.models()) {
            DroneSpecification specification = catalog.specification(model);
            if (specification.demoOnly()) {
                continue;
            }
            for (int count : droneCounts) {
                if (count > droneCarrier.capacity()) {
                    continue;
                }
                for (SearchPatternSettings pattern : searchPatterns(specification, count)) {
                    fleets.add(FleetConfiguration.ofOneModel(specification, count, pattern)
                            .withDroneCarrier(droneCarrier));
                }
            }
        }
        if (fleets.isEmpty()) {
            throw new IllegalArgumentException("no fleet to try: drone carrier '"
                    + droneCarrier.model() + "' carries " + droneCarrier.capacity()
                    + " drones, the drone counts are " + droneCounts
                    + ", and the catalog needs a model that is not for the live demo only");
        }
        return List.copyOf(fleets);
    }

    private List<SearchPatternSettings> searchPatterns(DroneSpecification specification,
                                                       int count) {
        List<SearchPatternSettings> patterns = new ArrayList<>();
        searchPatterns.boids()
                .ifPresent(boids -> patterns.add(new SearchPatternSettings.Boids(boids)));
        if (searchPatterns.lawnmower()) {
            lineSpacings(specification, count).forEach(spacing ->
                    patterns.add(new SearchPatternSettings.Lawnmower(spacing)));
        }
        if (searchPatterns.spreadLawnmower()) {
            lineSpacings(specification, count).forEach(spacing ->
                    patterns.add(new SearchPatternSettings.SpreadLawnmower(spacing,
                            SearchPatternSettings.SpreadLawnmower.DEFAULT_SILENCE)));
        }
        if (searchPatterns.antColony()) {
            patterns.add(SearchPatternSettings.AntColony.fittedTo(
                    List.of(new DroneGroup(specification, count)))
                    .withMarkHalfLife(searchPatterns.markHalfLife()));
        }
        searchPatterns.antColonyBoids().ifPresent(antColonyBoids -> patterns.add(
                SearchPatternSettings.AntColonyBoids.fittedTo(antColonyBoids.boids(),
                        antColonyBoids.markWeight(),
                        List.of(new DroneGroup(specification, count)))
                        .withMarkHalfLife(searchPatterns.markHalfLife())));
        return patterns;
    }

    private List<LineSpacing> lineSpacings(DroneSpecification specification, int count) {
        List<LineSpacing> chosen = searchPatterns.lineSpacingsByModel().get(specification.model());
        if (chosen != null) {
            // Chosen by the operator: exactly these, even one that leaves gaps (#227).
            return chosen;
        }
        List<LineSpacing> spacings = new ArrayList<>();
        spacings.add(SearchPatternSettings.Lawnmower.fittedTo(
                List.of(new DroneGroup(specification, count))).lineSpacing());
        LineSpacing.seenTwice(specification.searchSensor()).ifPresent(spacings::add);
        return spacings;
    }
}
