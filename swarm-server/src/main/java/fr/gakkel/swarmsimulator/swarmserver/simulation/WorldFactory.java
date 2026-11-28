package fr.gakkel.swarmsimulator.swarmserver.simulation;

import fr.gakkel.swarmsimulator.swarmserver.domain.Agent;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneGroup;
import fr.gakkel.swarmsimulator.swarmserver.domain.DropPoint;
import fr.gakkel.swarmsimulator.swarmserver.domain.Obstacle;
import fr.gakkel.swarmsimulator.swarmserver.domain.Predator;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.PredatorConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import fr.gakkel.swarmsimulator.swarmserver.domain.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * Builds the starting world of a simulation: drones, obstacles and, for the live demo only, the
 * predator. Every random value (ids, positions, speeds) comes from the generator it is given, so
 * the same seed always gives the same world.
 */
public final class WorldFactory {

    private static final double INITIAL_SPEED_XY = 2.0;
    private static final double INITIAL_SPEED_Z  = 1.0;

    private WorldFactory() {}

    static World createWorld(List<DroneGroup> droneGroups, Random rng) {
        return createWorld(droneGroups, SimulationConstants.DEMO_SEARCH_AREA,
                SimulationConstants.DEMO_SEABED_DEPTH, rng);
    }

    // Obstacle/predator positions are expressed as fractions of the world dimensions, and obstacle
    // radii scale by the smallest dimension ratio so a sphere never outgrows the smallest extent.
    // At the default 100x100x50 the scale is 1.0, reproducing the original literal positions
    // (50,-50,25)/(25,-70,25)/(75,-30,25), radii (8/5/6) and predator (5,-5,5) exactly.
    static World createWorld(List<DroneGroup> droneGroups, SearchArea searchArea,
                             double seabedDepthMeters, Random rng) {
        return createWorld(droneGroups, searchArea, seabedDepthMeters,
                DemoOptions.withPredator(PredatorConfig.defaults()), rng);
    }

    // Drones are created group by group, in the order of the fleet configuration: the same
    // configuration and seed always give the same random draws, so the same world. The demo
    // predator is drawn last, so switching it off does not move the drones.
    // Inside the world, "width" is East, "height" is the water column and "depth" is North
    // (ADR-0007, renaming listed in the tech debt).
    // The obstacles and the predator come only with the options of the live demo. Placing the
    // obstacles draws no random number, so the drones are the same with or without them.
    static World createWorld(List<DroneGroup> droneGroups, SearchArea searchArea,
                             double seabedDepthMeters, DemoOptions demo, Random rng) {
        World world = new World(searchArea, seabedDepthMeters);
        double width = world.width();
        double height = world.height();
        double depth = world.depth();
        for (DroneGroup group : droneGroups) {
            for (int i = 0; i < group.count(); i++) {
                world.addAgent(createDrone(group, width, height, depth, rng));
            }
        }
        if (demo.obstacles()) {
            SearchArea demoArea = SimulationConstants.DEMO_SEARCH_AREA;
            double radiusScale = Math.min(
                    searchArea.widthEastMeters() / demoArea.widthEastMeters(),
                    Math.min(seabedDepthMeters / SimulationConstants.DEMO_SEABED_DEPTH,
                            searchArea.lengthNorthMeters() / demoArea.lengthNorthMeters()));
            world.addObstacle(new Obstacle(
                    new Vector3D(0.50 * width, -0.50 * height, 0.50 * depth), 8.0 * radiusScale));
            world.addObstacle(new Obstacle(
                    new Vector3D(0.25 * width, -0.70 * height, 0.50 * depth), 5.0 * radiusScale));
            world.addObstacle(new Obstacle(
                    new Vector3D(0.75 * width, -0.30 * height, 0.50 * depth), 6.0 * radiusScale));
        }
        demo.predator().ifPresent(predatorConfig -> {
            Vector3D predatorStart = new Vector3D(0.05 * width, -0.05 * height, 0.10 * depth);
            world.setPredator(
                    new Predator(seededId(rng), predatorStart, Vector3D.ZERO, predatorConfig));
        });
        return world;
    }

    /**
     * A drone on board the drone carrier, and the heading it takes when it starts to search,
     * in radians from the East towards the North.
     */
    record OnBoardDrone(Agent agent, double headingRadians) {}

    private static final double FULL_TURN_RADIANS = 2 * Math.PI;

    /**
     * The drones of a fleet with a drone carrier, on board, in launch order: group by group, in
     * the order of the fleet configuration (ADR-0014). They wait at the drop point, at the
     * surface; none is in the world yet. Each one draws its id, then its search heading, from
     * {@code rng}: the same seed gives the same drones.
     */
    static List<OnBoardDrone> createDronesOnBoard(List<DroneGroup> droneGroups,
                                                  DropPoint dropPoint, Random rng) {
        Vector3D atTheDropPoint = new Vector3D(dropPoint.eastMeters(), 0, dropPoint.northMeters());
        List<OnBoardDrone> onBoard = new ArrayList<>();
        for (DroneGroup group : droneGroups) {
            for (int i = 0; i < group.count(); i++) {
                Agent agent = new Agent(seededId(rng), group.specification(), atTheDropPoint,
                        Vector3D.ZERO);
                onBoard.add(new OnBoardDrone(agent, rng.nextDouble(0, FULL_TURN_RADIANS)));
            }
        }
        return onBoard;
    }

    // The order of the random draws (position, velocity, id) is kept from before #176, so the
    // demo world of a given seed did not change.
    private static Agent createDrone(DroneGroup group, double width, double height, double depth,
                                     Random rng) {
        Vector3D position = new Vector3D(
                rng.nextDouble(0, width),
                rng.nextDouble(-height, 0),
                rng.nextDouble(0, depth));
        Vector3D velocity = new Vector3D(
                rng.nextDouble(-INITIAL_SPEED_XY, INITIAL_SPEED_XY),
                rng.nextDouble(-INITIAL_SPEED_XY, INITIAL_SPEED_XY),
                rng.nextDouble(-INITIAL_SPEED_Z, INITIAL_SPEED_Z));
        return new Agent(seededId(rng), group.specification(), position, velocity);
    }

    /**
     * A random version-4 UUID drawn from {@code rng} instead of {@code UUID.randomUUID()}, which
     * has no seed: the same seed then gives the same drone ids, so "sorted by id" is the same order.
     */
    static UUID seededId(Random rng) {
        long mostSignificantBits = (rng.nextLong() & ~0xF000L) | 0x4000L;                // version 4
        long leastSignificantBits = (rng.nextLong() & ~(0x3L << 62)) | (0x2L << 62);      // IETF variant
        return new UUID(mostSignificantBits, leastSignificantBits);
    }
}
