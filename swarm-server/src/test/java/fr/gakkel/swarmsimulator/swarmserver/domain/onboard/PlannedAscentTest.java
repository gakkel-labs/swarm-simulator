package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.PlannedDrone;
import fr.gakkel.swarmsimulator.swarmserver.domain.RecoverySlot;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PlannedAscentTest {

    private static final double STEP = 1.0;
    // Must be at the surface by 10,000 s; ascent at 1.5 m/s from 985 m takes about 657 s.
    private static final PlannedDrone DRONE = new PlannedDrone(0,
            TestDrones.scoringDetectionDrone(), 120, new RecoverySlot(0, 10_000), 985);
    private static final AscentDecision PLANNED = new PlannedAscent();

    @Test
    void mustAscendNow_longBeforeTheLatestAscent_isFalse() {
        assertThat(PLANNED.mustAscendNow(DRONE, 985, 5_000, STEP)).isFalse();
    }

    @Test
    void mustAscendNow_whenWaitingOneMoreStepWouldBeLate_isTrue() {
        double latestAscentStart = 10_000 - 985 / 1.5;

        assertThat(PLANNED.mustAscendNow(DRONE, 985, latestAscentStart - 0.5, STEP)).isTrue();
        assertThat(PLANNED.mustAscendNow(DRONE, 985, latestAscentStart - 1.5, STEP)).isFalse();
    }

    @Test
    void mustAscendNow_divingDrone_countsHowDeepItWouldBeAfterOneMoreStep() {
        // At 150 m it needs 100 s to come up, just in time if it left one step later from there.
        // But it dives at 1 m/s: one step later it is at 151 m and needs 101 s.
        assertThat(PLANNED.mustAscendNow(DRONE, 150, 10_000 - 101, STEP)).isTrue();
    }

    @Test
    void mustAscendNow_shallowerDrone_canWaitLonger() {
        // The time to come up is computed from the depth where the drone is now: a drone still
        // diving (here at 150 m) needs only 100 s to come back.
        double now = 10_000 - 985 / 1.5;

        assertThat(PLANNED.mustAscendNow(DRONE, 150, now, STEP)).isFalse();
        assertThat(PLANNED.mustAscendNow(DRONE, 150, 10_000 - 100.5, STEP)).isTrue();
    }
}
