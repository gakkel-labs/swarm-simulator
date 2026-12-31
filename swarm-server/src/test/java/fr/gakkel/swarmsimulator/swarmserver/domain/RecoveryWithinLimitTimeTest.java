package fr.gakkel.swarmsimulator.swarmserver.domain;

import fr.gakkel.swarmsimulator.swarmserver.domain.RecoveryQueue.Surfacing;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Random;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The promise of the {@link DropAndRecoveryPlan} (#219, ADR-0029): when each drone is at the
 * surface in time, the {@link RecoveryQueue} ends within the limit time of the mission.
 */
class RecoveryWithinLimitTimeTest {

    private static final double HOUR = 3600.0;
    private static final double LIMIT_TIME_SECONDS = 12 * HOUR;
    private static final double ROUNDING_SECONDS = 1e-6;
    private static final Mission MISSION = new Mission(new SearchArea(2000, 2000), 100,
            LossRiskLevel.NONE, Optional.of(new DropPoint(1000, 1000)),
            Optional.of(Duration.ofHours(12)));

    @Test
    void differentRecoveryTimes_twoStations_endAtTheLimitTime() {
        // The example of #219: 1 h, 1 h and 2 h to recover, all at the surface 2 h before the
        // limit time. On the first free station, the third drone would end 1 h too late.
        DropAndRecoveryPlan plan = plan(List.of(60, 60, 120), 2);
        List<Surfacing> surfacings = plan.drones().stream()
                .map(drone -> surfacing(drone, 10 * HOUR))
                .toList();

        OptionalDouble end = RecoveryQueue.endOfLastRecovery(surfacings);

        assertThat(plan.isPossible()).isTrue();
        assertThat(end).hasValue(LIMIT_TIME_SECONDS);
    }

    @Test
    void anyFleetThatFits_surfacingInTime_isRecoveredWithinTheLimitTime() {
        // Many small fleets: 1 to 3 stations, mixed recovery times, drones that come back early
        // or are lost. The fixed seed draws the same fleets every time.
        Random random = new Random(42L);
        int fleetsRecovered = 0;
        for (int fleet = 0; fleet < 5_000; fleet++) {
            int stations = 1 + random.nextInt(3);
            List<Integer> recoveryMinutes = IntStream.range(0, 2 + random.nextInt(8))
                    .mapToObj(drone -> 10 * (1 + random.nextInt(9)))
                    .toList();
            DropAndRecoveryPlan plan = plan(recoveryMinutes, stations);
            if (!plan.isPossible()) {
                continue;
            }
            List<Surfacing> surfacings = new ArrayList<>();
            for (PlannedDrone drone : plan.drones()) {
                boolean lost = random.nextInt(10) == 0;
                double earlySeconds = random.nextDouble() * HOUR;
                if (!lost) {
                    surfacings.add(surfacing(drone, Math.max(drone.inWaterAtSeconds(),
                            drone.mustBeAtSurfaceBySeconds() - earlySeconds)));
                }
            }

            OptionalDouble end = RecoveryQueue.endOfLastRecovery(surfacings);

            if (end.isPresent()) {
                fleetsRecovered++;
                assertThat(end.getAsDouble())
                        .as("%d stations, recovery times %s min, %s", stations, recoveryMinutes,
                                surfacings)
                        .isLessThanOrEqualTo(LIMIT_TIME_SECONDS + ROUNDING_SECONDS);
            }
        }
        assertThat(fleetsRecovered).isGreaterThan(4_000);
    }

    private static DropAndRecoveryPlan plan(List<Integer> recoveryMinutes, int stations) {
        List<DroneSpecification> launchOrder = recoveryMinutes.stream()
                .map(minutes -> TestDrones.builder(TestDrones.scoringDetectionDrone())
                        .launchAndRecovery(new LaunchAndRecovery(Duration.ofSeconds(120),
                                Duration.ofMinutes(minutes)))
                        .build())
                .toList();
        return DropAndRecoveryPlan.of(launchOrder,
                new DroneCarrierSpecification("ramps", 30, 1, stations), MISSION);
    }

    private static Surfacing surfacing(PlannedDrone drone, double atSeconds) {
        return new Surfacing(drone.launchIndex(), drone.recoverySlot().station(), atSeconds,
                drone.specification().launchAndRecovery().recoveryTime());
    }
}
