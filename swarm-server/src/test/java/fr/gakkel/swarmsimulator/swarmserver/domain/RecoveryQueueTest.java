package fr.gakkel.swarmsimulator.swarmserver.domain;

import fr.gakkel.swarmsimulator.swarmserver.domain.RecoveryQueue.Surfacing;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.OptionalDouble;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RecoveryQueueTest {

    private static final Duration TWENTY_MINUTES = Duration.ofMinutes(20);

    @Test
    void twoDronesAtTheSameTime_oneStation_theSecondWaitsForTheFirst() {
        List<Surfacing> surfacings = List.of(new Surfacing(0, 0, 100, TWENTY_MINUTES),
                new Surfacing(1, 0, 100, TWENTY_MINUTES));

        OptionalDouble end = RecoveryQueue.endOfLastRecovery(surfacings);

        assertThat(end).hasValue(100 + 2 * 1200.0);
    }

    @Test
    void aDroneAtTheSurfaceLater_isRecoveredAsSoonAsItArrives() {
        // The drone carrier recovers the first drone while the second one still searches.
        List<Surfacing> surfacings = List.of(new Surfacing(0, 0, 100, TWENTY_MINUTES),
                new Surfacing(1, 0, 5000, TWENTY_MINUTES));

        OptionalDouble end = RecoveryQueue.endOfLastRecovery(surfacings);

        assertThat(end).hasValue(5000 + 1200.0);
    }

    @Test
    void twoStations_recoverTwoDronesAtTheSameTime() {
        List<Surfacing> surfacings = List.of(new Surfacing(0, 0, 100, TWENTY_MINUTES),
                new Surfacing(1, 1, 100, TWENTY_MINUTES));

        OptionalDouble end = RecoveryQueue.endOfLastRecovery(surfacings);

        assertThat(end).hasValue(100 + 1200.0);
    }

    @Test
    void aDrone_waitsForItsOwnStation_evenWhenAnotherOneIsFree() {
        // Station 1 is free after 5 min, but drones 0 and 2 are both planned on station 0.
        List<Surfacing> surfacings = List.of(new Surfacing(0, 0, 100, TWENTY_MINUTES),
                new Surfacing(1, 1, 100, Duration.ofMinutes(5)),
                new Surfacing(2, 0, 100, Duration.ofMinutes(30)));

        OptionalDouble end = RecoveryQueue.endOfLastRecovery(surfacings);

        assertThat(end).hasValue(100 + 1200.0 + 1800.0);
    }

    @Test
    void firstAtTheSurface_isFirstRecovered_whateverItsLaunchOrder() {
        // Drone 1 comes up first: it is recovered first, then drone 0 waits for the station.
        List<Surfacing> surfacings = List.of(new Surfacing(0, 0, 100, TWENTY_MINUTES),
                new Surfacing(1, 0, 50, Duration.ofMinutes(30)));

        OptionalDouble end = RecoveryQueue.endOfLastRecovery(surfacings);

        assertThat(end).hasValue(50 + 1800.0 + 1200.0);
    }

    @Test
    void eachDrone_keepsItsOwnRecoveryTime() {
        List<Surfacing> surfacings = List.of(new Surfacing(0, 0, 0, Duration.ofMinutes(5)),
                new Surfacing(1, 0, 0, TWENTY_MINUTES));

        OptionalDouble end = RecoveryQueue.endOfLastRecovery(surfacings);

        assertThat(end).hasValue(300 + 1200.0);
    }

    @Test
    void noDroneAtTheSurface_hasNoRecovery() {
        assertThat(RecoveryQueue.endOfLastRecovery(List.of())).isEmpty();
    }

    @Test
    void surfacing_negativeRecoveryStation_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> new Surfacing(0, -1, 100, TWENTY_MINUTES))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
