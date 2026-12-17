package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import fr.gakkel.swarmsimulator.swarmserver.domain.MovementLimits;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class KnownStripsTest {

    private static final MovementLimits MOVEMENT = new MovementLimits(1.5, 10, 1, 1.5, 15, 6000);
    private static final SearchArea SEARCH_AREA = new SearchArea(1000, 4000);
    private static final double SILENCE_SECONDS = 1800;
    private static final int DRONE_COUNT = 5;

    private static KnownStrips stripsOf(int launchIndex) {
        return new KnownStrips(new DroneIdentity(launchIndex, DRONE_COUNT, MOVEMENT), SEARCH_AREA,
                SILENCE_SECONDS, 0);
    }

    /** The planned middles of the five strips: 100, 300, 500, 700 and 900 m. */
    private static DroneMessage planned(int launchIndex) {
        return new DroneMessage.StripCenter(launchIndex, 100 + 200 * launchIndex);
    }

    private static List<DroneMessage> plannedBut(int... missing) {
        List<DroneMessage> messages = new ArrayList<>();
        for (int launchIndex = 0; launchIndex < DRONE_COUNT; launchIndex++) {
            final int index = launchIndex;
            if (Arrays.stream(missing).noneMatch(gone -> gone == index)) {
                messages.add(planned(launchIndex));
            }
        }
        return messages;
    }

    @Test
    void stripAt_everyDroneHeard_givesEqualStrips() {
        KnownStrips middle = stripsOf(2);

        middle.hear(plannedBut(2), 60);
        KnownStrips.Strip strip = middle.stripAt(60);

        assertThat(strip.westMeters()).isCloseTo(400, within(1e-9));
        assertThat(strip.eastMeters()).isCloseTo(600, within(1e-9));
        assertThat(middle.centerEastMeters()).isCloseTo(500, within(1e-9));
    }

    @Test
    void stripAt_westernmostDrone_startsAtTheWestSide() {
        KnownStrips western = stripsOf(0);

        western.hear(plannedBut(0), 60);
        KnownStrips.Strip strip = western.stripAt(60);

        assertThat(strip.westMeters()).isZero();
        assertThat(strip.eastMeters()).isCloseTo(200, within(1e-9));
    }

    @Test
    void stripAt_neighborSilentForLessThanTheWait_keepsItsPlace() {
        KnownStrips second = stripsOf(1);
        second.hear(plannedBut(1), 60);

        second.hear(plannedBut(1, 2), 60 + SILENCE_SECONDS);
        KnownStrips.Strip strip = second.stripAt(60 + SILENCE_SECONDS);

        assertThat(strip.eastMeters()).isCloseTo(400, within(1e-9));
    }

    @Test
    void stripAt_neighborSilentForLongerThanTheWait_takesHalfOfItsWidth() {
        KnownStrips second = stripsOf(1);
        second.hear(plannedBut(1), 60);

        second.hear(plannedBut(1, 2), 61 + SILENCE_SECONDS);
        KnownStrips.Strip strip = second.stripAt(61 + SILENCE_SECONDS);

        // Middle between the drones 0 (100 m) and 3 (700 m).
        assertThat(second.centerEastMeters()).isCloseTo(400, within(1e-9));
        assertThat(strip.westMeters()).isCloseTo(250, within(1e-9));
        assertThat(strip.eastMeters()).isCloseTo(550, within(1e-9));
    }

    @Test
    void stripAt_silentNeighborHeardAgain_comesBack() {
        KnownStrips second = stripsOf(1);
        second.hear(plannedBut(1), 60);
        second.hear(plannedBut(1, 2), 61 + SILENCE_SECONDS);
        second.stripAt(61 + SILENCE_SECONDS);

        second.hear(plannedBut(1), 62 + SILENCE_SECONDS);
        KnownStrips.Strip strip = second.stripAt(62 + SILENCE_SECONDS);

        assertThat(strip.eastMeters()).isCloseTo(400, within(1e-9));
    }

    @Test
    void stripAt_droneNeverHeardYet_waitsWhileTheOneBeforeItJustStarted() {
        KnownStrips western = stripsOf(0);

        // Drones 3 and 4 still dive: drone 2, launched just before 3, has just started.
        western.hear(List.of(planned(1), planned(2)), 10 * SILENCE_SECONDS);
        western.stripAt(10 * SILENCE_SECONDS);

        assertThat(western.centerEastMeters()).isCloseTo(100, within(1e-9));
    }

    @Test
    void stripAt_lastDroneNeverHeard_isForgottenAfterTheWaitFromTheOneBeforeIt() {
        KnownStrips fourth = stripsOf(3);
        fourth.hear(plannedBut(3, 4), 60);

        // Drone 4, the last launched, was lost while it dived: it never talks.
        fourth.hear(plannedBut(3, 4), 61 + SILENCE_SECONDS);
        KnownStrips.Strip strip = fourth.stripAt(61 + SILENCE_SECONDS);

        assertThat(strip.eastMeters()).isEqualTo(1000);
    }

    @Test
    void stripAt_droneNeverHeardWhileALaterOneIs_isForgottenAfterTheWait() {
        KnownStrips second = stripsOf(1);
        // Drone 3 searches, so drone 2, launched before it, should search too.
        second.hear(plannedBut(1, 2), 60);

        second.hear(plannedBut(1, 2), 61 + SILENCE_SECONDS);
        second.stripAt(61 + SILENCE_SECONDS);

        assertThat(second.centerEastMeters()).isCloseTo(400, within(1e-9));
    }

    @Test
    void stripAt_threeDronesLostInARow_theTwoLeftShareTheWholeWidth() {
        KnownStrips western = stripsOf(0);
        KnownStrips eastern = stripsOf(4);
        western.hear(plannedBut(0), 60);
        eastern.hear(plannedBut(4), 60);
        double now = 61 + SILENCE_SECONDS;

        // They tell each other the middle of their strip at each step, until it settles.
        for (int step = 0; step < 100; step++) {
            now++;
            western.hear(List.of(new DroneMessage.StripCenter(4, eastern.centerEastMeters())), now);
            eastern.hear(List.of(new DroneMessage.StripCenter(0, western.centerEastMeters())), now);
            western.stripAt(now);
            eastern.stripAt(now);
        }

        assertThat(western.stripAt(now).westMeters()).isZero();
        assertThat(western.stripAt(now).eastMeters()).isCloseTo(500, within(1e-6));
        assertThat(eastern.stripAt(now).westMeters()).isCloseTo(500, within(1e-6));
        assertThat(eastern.stripAt(now).eastMeters()).isEqualTo(1000);
    }

    @Test
    void stripAt_aloneLeft_takesTheWholeWidth() {
        KnownStrips middle = stripsOf(2);
        middle.hear(plannedBut(2), 60);

        middle.hear(List.of(), 61 + SILENCE_SECONDS);
        KnownStrips.Strip strip = middle.stripAt(61 + SILENCE_SECONDS);

        assertThat(strip.westMeters()).isZero();
        assertThat(strip.eastMeters()).isEqualTo(1000);
    }
}
