package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import fr.gakkel.swarmsimulator.swarmserver.domain.PlannedDrone;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PlannedAscentTest {

    private static final double STEP = 1.0;
    // Must be at the surface by 10,000 s; ascent at 1.5 m/s from 985 m takes about 657 s.
    private static final PlannedDrone DRONE = new PlannedDrone(0,
            TestDrones.scoringDetectionDrone(), 0, 120, 10_000, 985);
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
    void mustAscendNow_shallowerDrone_canWaitLonger() {
        // The time to come up is computed from the depth where the drone is now: a drone still
        // diving (here at 150 m) needs only 100 s to come back.
        double now = 10_000 - 985 / 1.5;

        assertThat(PLANNED.mustAscendNow(DRONE, 150, now, STEP)).isFalse();
        assertThat(PLANNED.mustAscendNow(DRONE, 150, 10_000 - 100.5, STEP)).isTrue();
    }
}
