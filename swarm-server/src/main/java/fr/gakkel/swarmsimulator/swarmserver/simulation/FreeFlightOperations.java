package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Agent;
import fr.gakkel.swarmsimulator.swarmserver.domain.Obstacle;
import fr.gakkel.swarmsimulator.swarmserver.domain.ResourcesUsed;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.EndReason;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import fr.gakkel.swarmsimulator.swarmserver.domain.World;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.DroneIdentity;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.OnboardSoftware;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The drones of the live demo, and of a mission run without drone carrier: every drone is in the
 * water from the start, flies freely in 3D at up to its cruise speed, and its search sensor
 * always works. The movement is the one of the engine before #178: the live demo and its golden
 * master do not change (ADR-0014).
 */
final class FreeFlightOperations implements DroneOperations {

    /** Below this horizontal speed, a free drone keeps the heading it had. */
    private static final double NO_HORIZONTAL_SPEED = 1e-9;

    // A free drone points where it goes, and keeps its last heading when it stops going sideways.
    private final Map<UUID, Double> headings = new HashMap<>();
    // No launch here: the place of a drone is its order at the first step. It keeps it when the
    // demo predator eats it and it comes back.
    private final Map<UUID, DroneIdentity> identities = new HashMap<>();
    // The swath of each place, in place order: every drone knows the whole fleet (#245).
    private final List<Double> swathWidthsMeters = new ArrayList<>();
    private final Map<UUID, Agent> inPlaceOrder = new LinkedHashMap<>();

    @Override
    public void beforeMove(World world, OnboardSoftware onboardSoftware, double nowSeconds,
                           double stepSeconds, List<SimulationEvent> events) {
        // Nothing to decide: free drones never leave the water on their own.
    }

    // Steer forces are all computed from the positions at time t before any drone moves,
    // so the order of the drones does not change the forces. A bad force is refused before
    // any drone moves: NaN would pass the speed limit and reach the display.
    @Override
    public void move(World world, OnboardSoftware onboardSoftware, double nowSeconds,
                     double stepSeconds) {
        List<Agent> agents = List.copyOf(world.agents());
        identifyNewDrones(agents);
        List<Vector3D> steers = Simulation.checkedSteers(onboardSoftware, agents, world,
                agent -> identities.get(agent.id()), nowSeconds);
        for (int index = 0; index < agents.size(); index++) {
            Agent agent = agents.get(index);
            Vector3D newVelocity = Simulation.clampSpeed(
                    agent.velocity().add(steers.get(index).scale(stepSeconds)),
                    agent.specification().cruiseSpeedMetersPerSecond());
            Vector3D newPosition = agent.position().add(newVelocity.scale(stepSeconds));
            // The drone points where it flies, before a wall or an obstacle stops it.
            if (StrictMath.hypot(newVelocity.x(), newVelocity.z()) > NO_HORIZONTAL_SPEED) {
                headings.put(agent.id(), StrictMath.atan2(newVelocity.z(), newVelocity.x()));
            }
            for (Obstacle obstacle : world.obstacles()) {
                Simulation.ObstacleCollision collision =
                        Simulation.resolveObstacleCollision(newPosition, newVelocity, obstacle);
                newPosition = collision.position();
                newVelocity = collision.velocity();
            }
            newVelocity = Simulation.constrainVelocityToWalls(newPosition, newVelocity, world);
            newPosition = world.clamp(newPosition);
            agent.update(newPosition, newVelocity);
        }
        // A drone eaten by the predator leaves the world without droneLost.
        headings.keySet().retainAll(agents.stream().map(Agent::id).collect(Collectors.toSet()));
    }

    @Override
    public void afterMove(World world, double nowSeconds, List<SimulationEvent> events) {
        // No drone carrier: nothing is launched or recovered.
    }

    @Override
    public boolean canDetect(Agent agent) {
        return true;
    }

    @Override
    public double headingOf(Agent agent) {
        Double kept = headings.get(agent.id());
        if (kept != null) {
            return kept;
        }
        // A drone not moved yet: its velocity, or East (the demo draws no heading).
        Vector3D velocity = agent.velocity();
        if (StrictMath.hypot(velocity.x(), velocity.z()) > NO_HORIZONTAL_SPEED) {
            return StrictMath.atan2(velocity.z(), velocity.x());
        }
        return 0.0;
    }

    @Override
    public void droneLost(Agent agent, double nowSeconds) {
        headings.remove(agent.id());
    }

    @Override
    public Optional<EndReason> endWhenNoDroneSearches(World world) {
        return world.agents().isEmpty() ? Optional.of(EndReason.NO_DRONE_LEFT) : Optional.empty();
    }

    @Override
    public OptionalDouble estimatedMissionEnd(World world, double nowSeconds) {
        return OptionalDouble.empty();
    }

    @Override
    public Optional<ResourcesUsed> resourcesUsed(double nowSeconds) {
        return Optional.empty();
    }

    // A new drone takes the next place. Every identity is made again then: each drone must know
    // the swath of every place, the new ones included.
    private void identifyNewDrones(List<Agent> agents) {
        List<Agent> newDrones =
                agents.stream().filter(agent -> !inPlaceOrder.containsKey(agent.id())).toList();
        if (newDrones.isEmpty()) {
            return;
        }
        for (Agent agent : newDrones) {
            inPlaceOrder.put(agent.id(), agent);
            swathWidthsMeters.add(agent.specification().searchSensor().swathWidthMeters());
        }
        int place = 0;
        for (Agent agent : inPlaceOrder.values()) {
            identities.put(agent.id(), new DroneIdentity(place, agent.specification().movement(),
                    agent.specification().acousticModem().rangeMeters(), swathWidthsMeters));
            place++;
        }
    }
}
