package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Agent;
import fr.gakkel.swarmsimulator.swarmserver.domain.AscentDecision;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropAndRecoveryPlan;
import fr.gakkel.swarmsimulator.swarmserver.domain.DronePhase;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropPoint;
import fr.gakkel.swarmsimulator.swarmserver.domain.MovementLimits;
import fr.gakkel.swarmsimulator.swarmserver.domain.PlannedDrone;
import fr.gakkel.swarmsimulator.swarmserver.domain.RecoveryQueue;
import fr.gakkel.swarmsimulator.swarmserver.domain.RecoveryQueue.Surfacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.ResourcesUsed;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPattern;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.AscentStarted;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.DroneLaunched;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.DroneSurfaced;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.EndReason;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import fr.gakkel.swarmsimulator.swarmserver.domain.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.UUID;

/**
 * The drones of a scoring (#178, ADR-0014): the drone carrier launches them at the drop point,
 * on the times of its {@link DropAndRecoveryPlan}. Each drone then goes through its
 * {@link DronePhase}s, simulated step by step:
 * <ol>
 *   <li>it dives straight down to its working depth, at its dive speed;</li>
 *   <li>it searches at that depth: the search pattern only decides the horizontal moves, at its
 *       cruise speed, and it never turns faster than its max turn rate (ADR-0011);</li>
 *   <li>the {@link AscentDecision} sends it back up in time, straight up, at its ascent speed;</li>
 *   <li>at the surface it leaves the water and waits for the drone carrier.</li>
 * </ol>
 *
 * <p>The recovery itself is not simulated: the {@link RecoveryQueue} gives the end of the
 * mission. A scoring has no obstacle in Step 2, so this movement does not look for any.
 */
final class CarrierOperations implements DroneOperations {

    // A drone counts as launched when the clock reaches its time, give or take the rounding of
    // steps that never add up to a round number of seconds as doubles.
    private static final double TIME_TOLERANCE_SECONDS = 1e-6;
    private static final double MIN_WISH_SPEED = 1e-9;
    private static final double DEPTH_TOLERANCE_METERS = 1e-9;
    private static final double SECONDS_PER_HOUR = 3600.0;
    private static final double FULL_TURN_RADIANS = 2 * Math.PI;

    /** A drone of the fleet and where it is in its dive. Only the simulation thread uses it. */
    private static final class DroneState {
        private final PlannedDrone plan;
        private final Agent agent;
        private DronePhase phase = DronePhase.ON_BOARD;
        private double headingRadians;
        private boolean lost;
        private double launchedAtSeconds;
        /** When it was back at the surface, or lost. */
        private double leftWaterAtSeconds;

        private DroneState(PlannedDrone plan, Agent agent, double headingRadians) {
            this.plan = plan;
            this.agent = agent;
            this.headingRadians = headingRadians;
        }

        private boolean inWater() {
            return !lost && (phase == DronePhase.DIVING || phase == DronePhase.SEARCHING
                    || phase == DronePhase.ASCENDING);
        }

        private double ascentSeconds() {
            return -agent.position().y() / movement().ascentSpeedMetersPerSecond();
        }

        private MovementLimits movement() {
            return plan.specification().movement();
        }
    }

    private final List<DroneState> inLaunchOrder;
    private final Map<UUID, DroneState> byId = new HashMap<>();
    private final DropPoint dropPoint;
    private final int recoveryStations;
    private final AscentDecision ascentDecision;
    private final List<Surfacing> surfacings = new ArrayList<>();
    // The searching drones only: what the search pattern sees.
    private final World searchingWorld;
    private int nextToLaunch;

    /**
     * @param plan             the plan of the drone carrier, in launch order
     * @param onBoard          the drones on board, in the same launch order, each with the
     *                         heading it takes when it starts to search
     * @param recoveryStations how many drones the drone carrier recovers at the same time
     * @param world            the world of the run, for its size
     */
    CarrierOperations(DropAndRecoveryPlan plan, List<WorldFactory.OnBoardDrone> onBoard,
                      DropPoint dropPoint, int recoveryStations, AscentDecision ascentDecision,
                      World world) {
        Objects.requireNonNull(plan, "plan");
        this.searchingWorld = new World(world.searchArea(), world.height());
        Objects.requireNonNull(onBoard, "onBoard");
        if (plan.drones().size() != onBoard.size()) {
            throw new IllegalArgumentException("the plan has " + plan.drones().size()
                    + " drones, the drone carrier " + onBoard.size());
        }
        this.dropPoint = Objects.requireNonNull(dropPoint, "dropPoint");
        this.recoveryStations = recoveryStations;
        this.ascentDecision = Objects.requireNonNull(ascentDecision, "ascentDecision");
        List<DroneState> states = new ArrayList<>(onBoard.size());
        for (int index = 0; index < onBoard.size(); index++) {
            DroneState state = new DroneState(plan.drones().get(index), onBoard.get(index).agent(),
                    onBoard.get(index).headingRadians());
            states.add(state);
            byId.put(state.agent.id(), state);
        }
        this.inLaunchOrder = List.copyOf(states);
    }

    // A drone that must come back up stops where it is, diving or searching, and goes up. The
    // decision looks at the depth the drone would have if it waited one more step: a diving drone
    // goes on down meanwhile, and would then need longer to come back.
    @Override
    public void beforeMove(World world, double nowSeconds, double stepSeconds,
                           List<SimulationEvent> events) {
        for (DroneState state : inLaunchOrder) {
            if (state.lost || (state.phase != DronePhase.DIVING
                    && state.phase != DronePhase.SEARCHING)) {
                continue;
            }
            double depthMeters = -state.agent.position().y();
            if (state.phase == DronePhase.DIVING) {
                depthMeters = Math.min(depthMeters
                                + state.movement().diveSpeedMetersPerSecond() * stepSeconds,
                        state.plan.workingDepthMeters());
            }
            if (ascentDecision.mustAscendNow(state.plan, depthMeters, nowSeconds, stepSeconds)) {
                if (state.phase == DronePhase.SEARCHING) {
                    searchingWorld.removeAgent(state.agent);
                }
                state.phase = DronePhase.ASCENDING;
                events.add(new AscentStarted(state.agent.id(), nowSeconds));
            }
        }
    }

    // The wishes of the searching drones are computed first, from the positions at time t, like
    // in free flight. The search pattern only sees the searching drones: a drone that dives or
    // comes up has its sonar off and no horizontal speed, so the swarm must not flock with it.
    // The drones move in the sorted order of the world (ADR-0010).
    @Override
    public void move(World world, SearchPattern searchPattern, double stepSeconds) {
        Map<UUID, Vector3D> steers = new HashMap<>();
        for (Agent agent : List.copyOf(searchingWorld.agents())) {
            steers.put(agent.id(), Simulation.checkedSteer(searchPattern, agent, searchingWorld));
        }
        for (Agent agent : List.copyOf(world.agents())) {
            DroneState state = byId.get(agent.id());
            switch (state.phase) {
                case DIVING -> {
                    dive(state, stepSeconds);
                    if (state.phase == DronePhase.SEARCHING) {
                        searchingWorld.addAgent(agent);
                    }
                }
                case SEARCHING -> search(state, steers.get(agent.id()), stepSeconds, world);
                case ASCENDING -> ascend(state, stepSeconds);
                case ON_BOARD, AT_SURFACE -> throw new IllegalStateException(
                        "drone " + agent.id() + " is in the water while " + state.phase);
            }
        }
    }

    @Override
    public void afterMove(World world, double nowSeconds, List<SimulationEvent> events) {
        for (DroneState state : inLaunchOrder) {
            if (!state.lost && state.phase == DronePhase.ASCENDING
                    && state.agent.position().y() >= 0) {
                state.phase = DronePhase.AT_SURFACE;
                state.leftWaterAtSeconds = nowSeconds;
                world.removeAgent(state.agent);
                surfacings.add(new Surfacing(state.plan.launchIndex(), nowSeconds,
                        state.plan.specification().launchAndRecovery().recoveryTime()));
                events.add(new DroneSurfaced(state.agent.id(), nowSeconds));
            }
        }
        while (nextToLaunch < inLaunchOrder.size() && inLaunchOrder.get(nextToLaunch).plan
                .inWaterAtSeconds() <= nowSeconds + TIME_TOLERANCE_SECONDS) {
            DroneState state = inLaunchOrder.get(nextToLaunch++);
            state.phase = DronePhase.DIVING;
            state.launchedAtSeconds = nowSeconds;
            state.agent.update(new Vector3D(dropPoint.eastMeters(), 0, dropPoint.northMeters()),
                    Vector3D.ZERO);
            world.addAgent(state.agent);
            events.add(new DroneLaunched(state.agent.id(), nowSeconds));
        }
    }

    @Override
    public boolean canDetect(Agent agent) {
        DroneState state = byId.get(agent.id());
        return state != null && !state.lost && state.phase == DronePhase.SEARCHING;
    }

    @Override
    public double headingOf(Agent agent) {
        DroneState state = byId.get(agent.id());
        if (state == null) {
            throw new IllegalArgumentException("drone " + agent.id() + " is not in this fleet");
        }
        return state.headingRadians;
    }

    @Override
    public void droneLost(Agent agent, double nowSeconds) {
        DroneState state = byId.get(agent.id());
        if (state != null) {
            state.lost = true;
            state.leftWaterAtSeconds = nowSeconds;
            searchingWorld.removeAgent(agent);
        }
    }

    @Override
    public Optional<EndReason> endWhenNoDroneSearches(World world) {
        if (nextToLaunch < inLaunchOrder.size()
                || inLaunchOrder.stream().anyMatch(DroneState::inWater)) {
            return Optional.empty();
        }
        return Optional.of(surfacings.isEmpty() ? EndReason.NO_DRONE_LEFT
                : EndReason.ALL_DRONES_BACK);
    }

    // The drones still on board stay there: they need no recovery.
    @Override
    public OptionalDouble estimatedMissionEnd(World world, double nowSeconds) {
        List<Surfacing> all = new ArrayList<>(surfacings);
        for (DroneState state : inLaunchOrder) {
            if (state.inWater()) {
                all.add(new Surfacing(state.plan.launchIndex(),
                        nowSeconds + state.ascentSeconds(),
                        state.plan.specification().launchAndRecovery().recoveryTime()));
            }
        }
        // No drone to recover (every drone lost): no mission end to average with the others.
        return RecoveryQueue.endOfLastRecovery(all, recoveryStations);
    }

    // Drones are launched in order: the first nextToLaunch ones were in the water.
    @Override
    public Optional<ResourcesUsed> resourcesUsed(double nowSeconds) {
        double secondsInWater = 0;
        for (DroneState state : inLaunchOrder.subList(0, nextToLaunch)) {
            double leavesWaterAtSeconds = state.inWater()
                    ? nowSeconds + state.ascentSeconds()
                    : state.leftWaterAtSeconds;
            secondsInWater += leavesWaterAtSeconds - state.launchedAtSeconds;
        }
        return Optional.of(new ResourcesUsed(nextToLaunch, secondsInWater / SECONDS_PER_HOUR));
    }

    private static void dive(DroneState state, double stepSeconds) {
        MovementLimits movement = state.movement();
        Vector3D position = state.agent.position();
        double workingY = -state.plan.workingDepthMeters();
        double newY = Math.max(position.y() - movement.diveSpeedMetersPerSecond() * stepSeconds,
                workingY);
        // Speeds that are not exact in binary (0.3 m/s) could stop a hair above the depth and
        // cost one more step than the plan counted.
        if (newY <= workingY + DEPTH_TOLERANCE_METERS) {
            // At its working depth: it starts to search, heading the way drawn from the seed.
            state.phase = DronePhase.SEARCHING;
            state.agent.update(new Vector3D(position.x(), workingY, position.z()),
                    headingVelocity(state.headingRadians, movement.cruiseSpeedMetersPerSecond()));
        } else {
            state.agent.update(new Vector3D(position.x(), newY, position.z()),
                    new Vector3D(0, -movement.diveSpeedMetersPerSecond(), 0));
        }
    }

    // Only the horizontal part of the wish counts: the depth is kept by the drone itself. The
    // drone keeps its cruise speed (a torpedo needs speed to steer) and turns towards the wish,
    // never faster than its max turn rate.
    private static void search(DroneState state, Vector3D steer, double stepSeconds,
                               World world) {
        MovementLimits movement = state.movement();
        Vector3D velocity = state.agent.velocity();
        double wishEast = velocity.x() + steer.x() * stepSeconds;
        double wishNorth = velocity.z() + steer.z() * stepSeconds;
        if (StrictMath.hypot(wishEast, wishNorth) > MIN_WISH_SPEED) {
            double turn = signedAngle(StrictMath.atan2(wishNorth, wishEast) - state.headingRadians);
            double maxTurn = Math.toRadians(movement.maxTurnRateDegreesPerSecond()) * stepSeconds;
            state.headingRadians += Math.clamp(turn, -maxTurn, maxTurn);
        }
        Vector3D newVelocity =
                headingVelocity(state.headingRadians, movement.cruiseSpeedMetersPerSecond());
        Vector3D moved = state.agent.position().add(newVelocity.scale(stepSeconds));
        // At the edge of the search area the drone stays on the edge until the search pattern
        // turns it back.
        Vector3D newPosition = world.clamp(
                new Vector3D(moved.x(), -state.plan.workingDepthMeters(), moved.z()));
        state.agent.update(newPosition, newVelocity);
    }

    private static void ascend(DroneState state, double stepSeconds) {
        double ascentSpeed = state.movement().ascentSpeedMetersPerSecond();
        Vector3D position = state.agent.position();
        double newY = Math.min(position.y() + ascentSpeed * stepSeconds, 0);
        if (newY >= -DEPTH_TOLERANCE_METERS) {
            newY = 0;
        }
        state.agent.update(new Vector3D(position.x(), newY, position.z()),
                new Vector3D(0, ascentSpeed, 0));
    }

    // Backend frame (ADR-0007): X = East, Z = North, so the heading is measured from the East
    // towards the North.
    private static Vector3D headingVelocity(double headingRadians, double speed) {
        return new Vector3D(StrictMath.cos(headingRadians) * speed, 0,
                StrictMath.sin(headingRadians) * speed);
    }

    // The same angle, between -pi and pi: the shortest way to turn.
    private static double signedAngle(double radians) {
        double angle = radians % FULL_TURN_RADIANS;
        if (angle > Math.PI) {
            angle -= FULL_TURN_RADIANS;
        }
        if (angle < -Math.PI) {
            angle += FULL_TURN_RADIANS;
        }
        return angle;
    }
}
