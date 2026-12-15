package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Agent;
import fr.gakkel.swarmsimulator.swarmserver.domain.ResourcesUsed;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.EndReason;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent;
import fr.gakkel.swarmsimulator.swarmserver.domain.World;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.OnboardSoftware;

import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * How the drones of a run get into the water, move, and leave it (ADR-0014). The simulation
 * picks one when the run is created, like the demo options, instead of testing "is it the demo?"
 * at every step:
 * <ul>
 *   <li>{@link FreeFlightOperations}: every drone is in the water from the start and flies freely
 *       in 3D (the live demo, and the mission runs that have no drone carrier);</li>
 *   <li>{@link CarrierOperations}: the drone carrier launches the drones, they dive, search,
 *       come back up and are recovered (a scoring).</li>
 * </ul>
 *
 * <p>Only the simulation thread calls these methods.
 */
interface DroneOperations {

    /**
     * At the start of a step, before any drone moves: the drones that {@code onboardSoftware}
     * sends back up at {@code nowSeconds}.
     */
    void beforeMove(World world, OnboardSoftware onboardSoftware, double nowSeconds,
                    double stepSeconds, List<SimulationEvent> events);

    /**
     * Moves every drone in the water by {@code stepSeconds}, from {@code nowSeconds}.
     * {@code onboardSoftware} says where a searching drone wants to go; every wish is computed
     * before any drone moves.
     */
    void move(World world, OnboardSoftware onboardSoftware, double nowSeconds,
              double stepSeconds);

    /** After the clock advanced to {@code nowSeconds}: drones that leave or enter the water. */
    void afterMove(World world, double nowSeconds, List<SimulationEvent> events);

    /** True when the search sensor of {@code agent} works now. */
    boolean canDetect(Agent agent);

    /**
     * The true heading of {@code agent}, in radians from East toward North (ADR-0007): where its
     * nose and its sensors point. A drone always points somewhere, even when it does not move
     * on the horizontal plane (#179).
     */
    double headingOf(Agent agent);

    /** {@code agent} was lost for good at {@code nowSeconds} and already left the world. */
    void droneLost(Agent agent, double nowSeconds);

    /**
     * Why the run ends because no drone is left to search, or empty while some drone is on
     * board or in the water.
     */
    Optional<EndReason> endWhenNoDroneSearches(World world);

    /**
     * When the mission would end if the run ended at {@code nowSeconds}: the drones in the water
     * come back up, and the drone carrier recovers every drone at the surface. Empty when the
     * run has no drone carrier.
     */
    OptionalDouble estimatedMissionEnd(World world, double nowSeconds);

    /**
     * What the fleet used if the run ended at {@code nowSeconds}: the drones in the water still
     * come back up (#133). Empty when the run has no drone carrier.
     */
    Optional<ResourcesUsed> resourcesUsed(double nowSeconds);
}
