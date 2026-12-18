package fr.gakkel.swarmsimulator.swarmserver.config;

import fr.gakkel.swarmsimulator.swarmserver.domain.AgentType;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCarrierSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneCatalog;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.LaunchAndRecovery;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchSensor;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JsonDroneCatalogRepositoryTest {

    // One drone with the scoring values of ADR-0011 and ADR-0014.
    private static final String SIDE_SCAN_DRONE = """
            {
              "model": "side-scan-drone",
              "role": "detection-drone",
              "movement": {
                "cruiseSpeedMetersPerSecond": 1.5,
                "maxTurnRateDegreesPerSecond": 10,
                "diveSpeedMetersPerSecond": 1.0,
                "ascentSpeedMetersPerSecond": 1.5,
                "workingAltitudeMeters": 15,
                "maxDepthMeters": 6000
              },
              "enduranceHours": 16,
              "energyReservePercent": 15,
              "launchTimeSeconds": 120,
              "recoveryTimeSeconds": 1200,
              "searchSensor": {
                "type": "side-scan-sonar",
                "rangePerSideMeters": 50,
                "nadirHalfWidthMeters": 15,
                "detectionProbability": 0.9,
                "fullProbabilityUntilMeters": 35,
                "falseContactsPerSquareKilometer": 0.5
              },
              "navigationSensors": {
                "altimeterMaxRangeMeters": 200,
                "forwardSonar": { "rangeMeters": 100, "fieldOfViewDegrees": 120 }
              },
              "acousticModem": {
                "rangeMeters": 1000,
                "messagePeriodSeconds": 10,
                "messageLossRate": 0.15
              }
            }
            """;

    @Test
    void load_oneSideScanDrone_buildsTheSpecificationOfTheAdr() {
        JsonDroneCatalogRepository repository = repositoryOf(catalogOf(SIDE_SCAN_DRONE));

        DroneCatalog catalog = repository.load();

        assertThat(catalog.specification("side-scan-drone"))
                .isEqualTo(TestDrones.scoringDetectionDrone());
    }

    @Test
    void load_twoModels_keepsBothInTheFileOrder() {
        String fastDrone = SIDE_SCAN_DRONE.replace("side-scan-drone", "fast-drone")
                .replace("\"cruiseSpeedMetersPerSecond\": 1.5",
                        "\"cruiseSpeedMetersPerSecond\": 2.5");
        JsonDroneCatalogRepository repository =
                repositoryOf(catalogOf(SIDE_SCAN_DRONE + "," + fastDrone));

        DroneCatalog catalog = repository.load();

        assertThat(catalog.models()).containsExactly("side-scan-drone", "fast-drone");
        assertThat(catalog.specification("fast-drone").cruiseSpeedMetersPerSecond())
                .isEqualTo(2.5);
    }

    @Test
    void load_fractionalEndurance_keepsTheMinutes() {
        String shortDrone = SIDE_SCAN_DRONE.replace("\"enduranceHours\": 16",
                "\"enduranceHours\": 1.5");
        JsonDroneCatalogRepository repository = repositoryOf(catalogOf(shortDrone));

        DroneSpecification specification = repository.load().specification("side-scan-drone");

        assertThat(specification.endurance()).isEqualTo(Duration.ofMinutes(90));
        assertThat(specification.role()).isEqualTo(AgentType.EXPLORER);
        assertThat(specification.searchSensor()).isInstanceOf(SearchSensor.SideScanSonar.class);
    }

    @Test
    void load_missingValue_throwsNamingTheModelAndTheField() {
        String noSpeed = SIDE_SCAN_DRONE.replace("\"cruiseSpeedMetersPerSecond\": 1.5,", "");
        JsonDroneCatalogRepository repository = repositoryOf(catalogOf(noSpeed));

        assertThatThrownBy(repository::load)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("test-catalog.json")
                .hasMessageContaining("'side-scan-drone'")
                .hasMessageContaining("movement.cruiseSpeedMetersPerSecond");
    }

    @Test
    void load_textInsteadOfNumber_throwsNamingTheField() {
        String textSpeed = SIDE_SCAN_DRONE.replace("\"cruiseSpeedMetersPerSecond\": 1.5",
                "\"cruiseSpeedMetersPerSecond\": \"fast\"");
        JsonDroneCatalogRepository repository = repositoryOf(catalogOf(textSpeed));

        assertThatThrownBy(repository::load)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("movement.cruiseSpeedMetersPerSecond");
    }

    @Test
    void load_negativeSpeed_throwsNamingTheModelAndTheReason() {
        String negativeSpeed = SIDE_SCAN_DRONE.replace("\"cruiseSpeedMetersPerSecond\": 1.5",
                "\"cruiseSpeedMetersPerSecond\": -1.5");
        JsonDroneCatalogRepository repository = repositoryOf(catalogOf(negativeSpeed));

        assertThatThrownBy(repository::load)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("'side-scan-drone'")
                .hasMessageContaining("cruiseSpeedMetersPerSecond must be positive");
    }

    @Test
    void load_unknownSensorType_throwsListingTheKnownTypes() {
        String camera = SIDE_SCAN_DRONE.replace("\"side-scan-sonar\"", "\"camera\"");
        JsonDroneCatalogRepository repository = repositoryOf(catalogOf(camera));

        assertThatThrownBy(repository::load)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("'camera'")
                .hasMessageContaining("side-scan-sonar")
                .hasMessageContaining("forward-imaging-sonar");
    }

    @Test
    void load_roleNotSupportedYet_throwsNamingTheRole() {
        // Drone carrier and specialised drones come with #35.
        String carrier = SIDE_SCAN_DRONE.replace("\"detection-drone\"", "\"drone-carrier\"");
        JsonDroneCatalogRepository repository = repositoryOf(catalogOf(carrier));

        assertThatThrownBy(repository::load)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("'drone-carrier'")
                .hasMessageContaining("detection-drone");
    }

    @Test
    void load_sameModelTwice_throwsNamingTheModel() {
        JsonDroneCatalogRepository repository =
                repositoryOf(catalogOf(SIDE_SCAN_DRONE + "," + SIDE_SCAN_DRONE));

        assertThatThrownBy(repository::load)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("'side-scan-drone'");
    }

    @Test
    void load_noDronesList_throwsIllegalStateException() {
        JsonDroneCatalogRepository repository = repositoryOf("{ \"models\": [] }");

        assertThatThrownBy(repository::load)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("drones");
    }

    @Test
    void load_brokenJson_throwsNamingTheSource() {
        JsonDroneCatalogRepository repository = repositoryOf("{ \"drones\": [ ");

        assertThatThrownBy(repository::load)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("test-catalog.json");
    }

    @Test
    void load_missingClasspathResource_throwsNamingTheResource() {
        JsonDroneCatalogRepository repository =
                JsonDroneCatalogRepository.fromLocation("classpath:no-such-catalog.json");

        assertThatThrownBy(repository::load)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no-such-catalog.json");
    }

    @Nested
    class DiveAscentAndHandling {

        @Test
        void load_launchAndRecoveryInSeconds_buildsTheDurations() {
            String quickDrone = SIDE_SCAN_DRONE
                    .replace("\"launchTimeSeconds\": 120", "\"launchTimeSeconds\": 7.5")
                    .replace("\"recoveryTimeSeconds\": 1200", "\"recoveryTimeSeconds\": 90");
            JsonDroneCatalogRepository repository = repositoryOf(catalogOf(quickDrone));

            DroneSpecification specification =
                    repository.load().specification("side-scan-drone");

            assertThat(specification.launchAndRecovery()).isEqualTo(new LaunchAndRecovery(
                    Duration.ofMillis(7500), Duration.ofSeconds(90)));
        }

        @Test
        void load_oldSingleVerticalSpeed_throwsNamingTheDiveSpeed() {
            // A catalog written before ADR-0014 has one vertical speed: it must be split.
            String oldDrone = SIDE_SCAN_DRONE
                    .replace("\"diveSpeedMetersPerSecond\": 1.0,",
                            "\"verticalSpeedMetersPerSecond\": 0.5,")
                    .replace("\"ascentSpeedMetersPerSecond\": 1.5,", "");
            JsonDroneCatalogRepository repository = repositoryOf(catalogOf(oldDrone));

            assertThatThrownBy(repository::load)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("'side-scan-drone'")
                    .hasMessageContaining("movement.diveSpeedMetersPerSecond");
        }

        @Test
        void load_missingEnergyReserve_throwsNamingTheField() {
            String noReserve = SIDE_SCAN_DRONE.replace("\"energyReservePercent\": 15,", "");
            JsonDroneCatalogRepository repository = repositoryOf(catalogOf(noReserve));

            assertThatThrownBy(repository::load)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("'side-scan-drone'")
                    .hasMessageContaining("energyReservePercent");
        }

        @Test
        void load_fullEnergyReserve_throwsNamingTheModelAndTheReason() {
            String fullReserve = SIDE_SCAN_DRONE.replace("\"energyReservePercent\": 15",
                    "\"energyReservePercent\": 100");
            JsonDroneCatalogRepository repository = repositoryOf(catalogOf(fullReserve));

            assertThatThrownBy(repository::load)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("'side-scan-drone'")
                    .hasMessageContaining("energyReservePercent must be from 0");
        }

        @Test
        void load_missingRecoveryTime_throwsNamingTheField() {
            String noRecovery = SIDE_SCAN_DRONE.replace("\"recoveryTimeSeconds\": 1200,", "");
            JsonDroneCatalogRepository repository = repositoryOf(catalogOf(noRecovery));

            assertThatThrownBy(repository::load)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("recoveryTimeSeconds");
        }

        @Test
        void load_zeroLaunchTime_throwsNamingTheModelAndTheReason() {
            String noLaunchTime = SIDE_SCAN_DRONE.replace("\"launchTimeSeconds\": 120",
                    "\"launchTimeSeconds\": 0");
            JsonDroneCatalogRepository repository = repositoryOf(catalogOf(noLaunchTime));

            assertThatThrownBy(repository::load)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("'side-scan-drone'")
                    .hasMessageContaining("launch time must be positive");
        }
    }

    @Nested
    class DroneCarriers {

        private static final String SWARM_CARRIER = """
                {
                  "model": "swarm-carrier",
                  "capacity": 20,
                  "launchStations": 1,
                  "recoveryStations": 1
                }
                """;

        @Test
        void load_oneDroneCarrier_buildsItsSpecification() {
            JsonDroneCatalogRepository repository =
                    repositoryOf(catalogOf(SIDE_SCAN_DRONE, SWARM_CARRIER));

            DroneCatalog catalog = repository.load();

            assertThat(catalog.droneCarrier("swarm-carrier"))
                    .isEqualTo(new DroneCarrierSpecification("swarm-carrier", 20, 1, 1));
        }

        @Test
        void load_noDroneCarriersList_givesACatalogWithoutDroneCarrier() {
            // The catalog of the live demo has drones only.
            JsonDroneCatalogRepository repository = repositoryOf(catalogOf(SIDE_SCAN_DRONE));

            assertThat(repository.load().droneCarrierModels()).isEmpty();
        }

        @Test
        void load_droneCarriersNotAList_throwsIllegalStateException() {
            JsonDroneCatalogRepository repository = repositoryOf(
                    "{ \"drones\": [" + SIDE_SCAN_DRONE + "], \"droneCarriers\": {} }");

            assertThatThrownBy(repository::load)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("droneCarriers");
        }

        @Test
        void load_missingCapacity_throwsNamingTheCarrierAndTheField() {
            String noCapacity = SWARM_CARRIER.replace("\"capacity\": 20,", "");
            JsonDroneCatalogRepository repository =
                    repositoryOf(catalogOf(SIDE_SCAN_DRONE, noCapacity));

            assertThatThrownBy(repository::load)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("drone carrier 'swarm-carrier'")
                    .hasMessageContaining("missing whole number 'capacity'");
        }

        @Test
        void load_wholeNumberWrittenWithADecimalPoint_isAccepted() {
            // 20.0 is read as a decimal number by JSON, but it is still 20 drones.
            String decimalCapacity = SWARM_CARRIER.replace("\"capacity\": 20",
                    "\"capacity\": 20.0");
            JsonDroneCatalogRepository repository =
                    repositoryOf(catalogOf(SIDE_SCAN_DRONE, decimalCapacity));

            assertThat(repository.load().droneCarrier("swarm-carrier").capacity()).isEqualTo(20);
        }

        @Test
        void load_fractionalStations_throwsAskingForAWholeNumber() {
            String halfStation = SWARM_CARRIER.replace("\"launchStations\": 1",
                    "\"launchStations\": 1.5");
            JsonDroneCatalogRepository repository =
                    repositoryOf(catalogOf(SIDE_SCAN_DRONE, halfStation));

            assertThatThrownBy(repository::load)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("launchStations")
                    .hasMessageContaining("whole number");
        }

        @Test
        void load_noRecoveryStation_throwsNamingTheCarrierAndTheReason() {
            String noStation = SWARM_CARRIER.replace("\"recoveryStations\": 1",
                    "\"recoveryStations\": 0");
            JsonDroneCatalogRepository repository =
                    repositoryOf(catalogOf(SIDE_SCAN_DRONE, noStation));

            assertThatThrownBy(repository::load)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("drone carrier 'swarm-carrier'")
                    .hasMessageContaining("recoveryStations must be >= 1");
        }

        @Test
        void load_sameDroneCarrierTwice_throwsNamingTheModel() {
            JsonDroneCatalogRepository repository = repositoryOf(
                    catalogOf(SIDE_SCAN_DRONE, SWARM_CARRIER + "," + SWARM_CARRIER));

            assertThatThrownBy(repository::load)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("drone carrier model 'swarm-carrier'");
        }
    }

    @Nested
    class HoveringDrone {

        // The small 4-thruster drone of #196, with its forward imaging sonar.
        private static final String HOVERING_DRONE = """
                {
                  "model": "hovering-drone",
                  "role": "detection-drone",
                  "movement": {
                    "cruiseSpeedMetersPerSecond": 1.0,
                    "maxTurnRateDegreesPerSecond": 30,
                    "diveSpeedMetersPerSecond": 0.5,
                    "ascentSpeedMetersPerSecond": 0.5,
                    "workingAltitudeMeters": 10,
                    "maxDepthMeters": 1000
                  },
                  "enduranceHours": 6,
                  "energyReservePercent": 15,
                  "launchTimeSeconds": 60,
                  "recoveryTimeSeconds": 300,
                  "searchSensor": {
                    "type": "forward-imaging-sonar",
                    "rangeMeters": 120,
                    "fieldOfViewDegrees": 130,
                    "detectionProbability": 0.9,
                    "fullProbabilityUntilMeters": 60,
                    "falseContactsPerSquareKilometer": 0.5
                  },
                  "navigationSensors": {
                    "altimeterMaxRangeMeters": 200,
                    "forwardSonar": { "rangeMeters": 100, "fieldOfViewDegrees": 120 }
                  },
                  "acousticModem": {
                    "rangeMeters": 1000,
                    "messagePeriodSeconds": 10,
                    "messageLossRate": 0.15
                  }
                }
                """;

        @Test
        void load_forwardImagingSonar_buildsTheHoveringDrone() {
            JsonDroneCatalogRepository repository = repositoryOf(catalogOf(HOVERING_DRONE));

            DroneCatalog catalog = repository.load();

            assertThat(catalog.specification("hovering-drone"))
                    .isEqualTo(TestDrones.scoringHoveringDrone());
        }

        @Test
        void load_missingFieldOfView_throwsNamingTheModelAndTheField() {
            String noFieldOfView =
                    HOVERING_DRONE.replace("\"fieldOfViewDegrees\": 130,", "");
            JsonDroneCatalogRepository repository = repositoryOf(catalogOf(noFieldOfView));

            assertThatThrownBy(repository::load)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("'hovering-drone'")
                    .hasMessageContaining("searchSensor.fieldOfViewDegrees");
        }

        @Test
        void load_sideScanFieldsOnAForwardImagingSonar_throwsNamingTheMissingRange() {
            String mixedUp = HOVERING_DRONE.replace("\"rangeMeters\": 120",
                    "\"rangePerSideMeters\": 120");
            JsonDroneCatalogRepository repository = repositoryOf(catalogOf(mixedUp));

            assertThatThrownBy(repository::load)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("'hovering-drone'")
                    .hasMessageContaining("searchSensor.rangeMeters");
        }

        @Test
        void load_fullProbabilityBeyondRange_throwsNamingTheModelAndTheReason() {
            String tooFar = HOVERING_DRONE.replace("\"fullProbabilityUntilMeters\": 60",
                    "\"fullProbabilityUntilMeters\": 150");
            JsonDroneCatalogRepository repository = repositoryOf(catalogOf(tooFar));

            assertThatThrownBy(repository::load)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("'hovering-drone'")
                    .hasMessageContaining("fullProbabilityUntilMeters");
        }
    }

    @Nested
    class DemoOnly {

        private String sideScanDroneWith(String demoOnlyLine) {
            return SIDE_SCAN_DRONE.replace("\"model\": \"side-scan-drone\",",
                    "\"model\": \"side-scan-drone\", " + demoOnlyLine);
        }

        @Test
        void load_demoOnlyTrue_marksTheModelForTheLiveDemoOnly() {
            JsonDroneCatalogRepository repository =
                    repositoryOf(catalogOf(sideScanDroneWith("\"demoOnly\": true,")));

            DroneSpecification specification = repository.load().specification("side-scan-drone");

            assertThat(specification.demoOnly()).isTrue();
        }

        @Test
        void load_noDemoOnly_isARealModel() {
            // The field is optional: a catalog written before #204 stays valid.
            JsonDroneCatalogRepository repository = repositoryOf(catalogOf(SIDE_SCAN_DRONE));

            DroneSpecification specification = repository.load().specification("side-scan-drone");

            assertThat(specification.demoOnly()).isFalse();
        }

        @Test
        void load_demoOnlyNotABoolean_throwsNamingTheDroneAndTheField() {
            JsonDroneCatalogRepository repository =
                    repositoryOf(catalogOf(sideScanDroneWith("\"demoOnly\": \"yes\",")));

            assertThatThrownBy(repository::load)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("'side-scan-drone'")
                    .hasMessageContaining("demoOnly");
        }
    }

    @Nested
    class OneCatalogOfTheServer {

        private static final String ONE_CATALOG = "classpath:drone-catalog.json";

        @Test
        void load_holdsTheModelsOfTheAdrsAndTheDroneCarrier() {
            DroneCatalog catalog = JsonDroneCatalogRepository.fromLocation(ONE_CATALOG).load();

            assertThat(catalog.specification("side-scan-drone"))
                    .isEqualTo(TestDrones.scoringDetectionDrone());
            assertThat(catalog.specification("hovering-drone"))
                    .isEqualTo(TestDrones.scoringHoveringDrone());
            assertThat(catalog.droneCarrier("swarm-carrier"))
                    .isEqualTo(new DroneCarrierSpecification("swarm-carrier", 20, 1, 1));
        }

        @Test
        void load_holdsALargerDroneCarrier_toCompareTwoShips() {
            DroneCatalog catalog = JsonDroneCatalogRepository.fromLocation(ONE_CATALOG).load();

            // An evaluation plan can try both ships, each with its own fleets (#239).
            assertThat(catalog.droneCarrierModels())
                    .containsExactly("swarm-carrier", "large-swarm-carrier");
            assertThat(catalog.droneCarrier("large-swarm-carrier"))
                    .isEqualTo(new DroneCarrierSpecification("large-swarm-carrier", 40, 2, 2));
        }

        @Test
        void load_holdsTheDemoModelsUnderTheirOwnNames() {
            DroneCatalog catalog = JsonDroneCatalogRepository.fromLocation(ONE_CATALOG).load();

            // One name means one thing (#204): the demo drones keep the look of the live demo,
            // 5 m/s and a 10 m detection reach, under names of their own.
            // The live demo starts with Settings.DEMO_DRONE_MODEL: the catalog must hold it.
            DroneSpecification sideScan = catalog.specification(Settings.DEMO_DRONE_MODEL);
            DroneSpecification hovering = catalog.specification("demo-hovering-drone");
            assertThat(sideScan.cruiseSpeedMetersPerSecond()).isEqualTo(5.0);
            assertThat(sideScan.searchSensor()).isInstanceOf(SearchSensor.SideScanSonar.class);
            assertThat(sideScan.searchSensor().maxRangeMeters()).isEqualTo(10.0);
            assertThat(hovering.cruiseSpeedMetersPerSecond()).isEqualTo(5.0);
            assertThat(hovering.searchSensor())
                    .isInstanceOf(SearchSensor.ForwardImagingSonar.class);
            assertThat(hovering.searchSensor().maxRangeMeters()).isEqualTo(10.0);
        }

        @Test
        void load_marksOnlyTheDemoModelsAsDemoOnly() {
            DroneCatalog catalog = JsonDroneCatalogRepository.fromLocation(ONE_CATALOG).load();

            assertThat(catalog.specification("demo-side-scan-drone").demoOnly()).isTrue();
            assertThat(catalog.specification("demo-hovering-drone").demoOnly()).isTrue();
            assertThat(catalog.specification("side-scan-drone").demoOnly()).isFalse();
            assertThat(catalog.specification("hovering-drone").demoOnly()).isFalse();
        }
    }

    private static String catalogOf(String drones) {
        return "{ \"drones\": [" + drones + "] }";
    }

    private static String catalogOf(String drones, String droneCarriers) {
        return "{ \"drones\": [" + drones + "], \"droneCarriers\": [" + droneCarriers + "] }";
    }

    private static JsonDroneCatalogRepository repositoryOf(String json) {
        return new JsonDroneCatalogRepository("test-catalog.json", () -> new StringReader(json));
    }
}
