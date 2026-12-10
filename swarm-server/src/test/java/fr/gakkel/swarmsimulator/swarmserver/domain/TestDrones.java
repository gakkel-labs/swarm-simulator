package fr.gakkel.swarmsimulator.swarmserver.domain;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Drone specifications shared by the tests, so each test does not repeat every value. */
public final class TestDrones {

    /** The launch and recovery times of ADR-0014: 120 s to launch, 20 min to recover. */
    public static final LaunchAndRecovery ADR_14_LAUNCH_AND_RECOVERY =
            new LaunchAndRecovery(Duration.ofSeconds(120), Duration.ofMinutes(20));

    /** The values of the live demo: 5 m/s and a 10 m detection reach, like before #176. */
    public static final DroneSpecification DEMO_DETECTION_DRONE =
            detectionDrone("demo-detection-drone", 5.0, 10.0);

    private TestDrones() {}

    /** The scoring values of ADR-0011, with the dive, ascent and handling of ADR-0014. */
    public static DroneSpecification scoringDetectionDrone() {
        return new DroneSpecification("side-scan-drone", AgentType.EXPLORER,
                new MovementLimits(1.5, 10.0, 1.0, 1.5, 15.0, 6000.0),
                Duration.ofHours(16),
                15.0,
                ADR_14_LAUNCH_AND_RECOVERY,
                new SearchSensor.SideScanSonar(50.0, 15.0, new DetectionCurve(0.9, 35.0), 0.5),
                new NavigationSensors(200.0, new ForwardSonar(100.0, 120.0)),
                new AcousticModem(1000.0, 10.0, 0.15),
                false);
    }

    /**
     * The small 4-thruster drone of #196 (Girona 1000, with the missing values of the Girona 500
     * and hypotheses), with its forward imaging sonar (Oculus M750d).
     */
    public static DroneSpecification scoringHoveringDrone() {
        return new DroneSpecification("hovering-drone", AgentType.EXPLORER,
                new MovementLimits(1.0, 30.0, 0.5, 0.5, 10.0, 1000.0),
                Duration.ofHours(6),
                15.0,
                new LaunchAndRecovery(Duration.ofSeconds(60), Duration.ofSeconds(300)),
                new SearchSensor.ForwardImagingSonar(120.0, 130.0,
                        new DetectionCurve(0.9, 60.0), 0.5),
                new NavigationSensors(200.0, new ForwardSonar(100.0, 120.0)),
                new AcousticModem(1000.0, 10.0, 0.15),
                false);
    }

    /**
     * A demo detection drone at rest at {@code position}. Its id is random: tests are outside
     * the determinism rule of the engine (#206). A test that needs a known drone order gives
     * fixed ids to {@link Agent}'s constructor instead.
     */
    public static Agent droneAt(Vector3D position) {
        return droneAt(DEMO_DETECTION_DRONE, position);
    }

    /** A drone of {@code specification} at rest at {@code position}, with a random id. */
    public static Agent droneAt(DroneSpecification specification, Vector3D position) {
        return new Agent(UUID.randomUUID(), specification, position, Vector3D.ZERO);
    }

    /** A demo predator at rest at {@code position}, with a random id and the default settings. */
    public static Predator predatorAt(Vector3D position) {
        return new Predator(UUID.randomUUID(), position, Vector3D.ZERO, PredatorConfig.defaults());
    }

    /** {@code count} demo detection drones, as the drone groups of a fleet configuration. */
    public static List<DroneGroup> demoDrones(int count) {
        return List.of(new DroneGroup(DEMO_DETECTION_DRONE, count));
    }

    /** The demo drone with another role, for the drone carrier and specialised drones (#35). */
    public static DroneSpecification demoDroneWithRole(AgentType role) {
        return builder(DEMO_DETECTION_DRONE)
                .model("demo-" + role.name().toLowerCase(Locale.ROOT))
                .role(role)
                .build();
    }

    /** A detection drone with its own model name, cruise speed and sonar range. */
    public static DroneSpecification detectionDrone(String model, double cruiseSpeed,
                                                    double sonarRange) {
        return new DroneSpecification(model, AgentType.EXPLORER,
                new MovementLimits(cruiseSpeed, 10.0, 0.5, 0.5, 15.0, 6000.0),
                Duration.ofHours(16),
                15.0,
                ADR_14_LAUNCH_AND_RECOVERY,
                new SearchSensor.SideScanSonar(sonarRange, 0.0,
                        new DetectionCurve(1.0, sonarRange), 0.0),
                new NavigationSensors(200.0, new ForwardSonar(100.0, 120.0)),
                new AcousticModem(1000.0, 10.0, 0.15),
                false);
    }

    /** A builder starting from the values of {@code start}: a test changes only what it checks. */
    public static Builder builder(DroneSpecification start) {
        return new Builder(start);
    }

    /** Changes one value of a specification at a time, then builds it (checks included). */
    public static final class Builder {

        private String model;
        private AgentType role;
        private MovementLimits movement;
        private Duration endurance;
        private double energyReservePercent;
        private LaunchAndRecovery launchAndRecovery;
        private SearchSensor searchSensor;
        private NavigationSensors navigationSensors;
        private AcousticModem acousticModem;
        private boolean demoOnly;

        private Builder(DroneSpecification start) {
            model = start.model();
            role = start.role();
            movement = start.movement();
            endurance = start.endurance();
            energyReservePercent = start.energyReservePercent();
            launchAndRecovery = start.launchAndRecovery();
            searchSensor = start.searchSensor();
            navigationSensors = start.navigationSensors();
            acousticModem = start.acousticModem();
            demoOnly = start.demoOnly();
        }

        public Builder model(String value) {
            model = value;
            return this;
        }

        public Builder role(AgentType value) {
            role = value;
            return this;
        }

        public Builder movement(MovementLimits value) {
            movement = value;
            return this;
        }

        public Builder endurance(Duration value) {
            endurance = value;
            return this;
        }

        public Builder energyReservePercent(double value) {
            energyReservePercent = value;
            return this;
        }

        public Builder launchAndRecovery(LaunchAndRecovery value) {
            launchAndRecovery = value;
            return this;
        }

        public Builder searchSensor(SearchSensor value) {
            searchSensor = value;
            return this;
        }

        public Builder demoOnly(boolean value) {
            demoOnly = value;
            return this;
        }

        public DroneSpecification build() {
            return new DroneSpecification(model, role, movement, endurance, energyReservePercent,
                    launchAndRecovery, searchSensor, navigationSensors, acousticModem, demoOnly);
        }
    }
}
