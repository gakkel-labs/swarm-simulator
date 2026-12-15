package fr.gakkel.swarmsimulator.swarmserver.evaluation;

import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.FleetConfiguration;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchPatternSettings;
import fr.gakkel.swarmsimulator.swarmserver.domain.SimulationEvent.EndReason;
import fr.gakkel.swarmsimulator.swarmserver.domain.TestDrones;
import fr.gakkel.swarmsimulator.swarmserver.simulation.SimulationResult;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProposedFleetsTest {

    private static RatedFleet rated(int droneCount, List<SimulationResult> results) {
        FleetConfiguration fleet = FleetConfiguration.ofOneModel(
                TestDrones.scoringDetectionDrone(), droneCount,
                new SearchPatternSettings.Boids(BoidsConfig.builder().build()));
        return RatedFleet.of(fleet, ScoreTest.MISSION, results);
    }

    private static List<SimulationResult> found(int count, double missionEndHours) {
        return Collections.nCopies(count, ScoreTest.wreckFound(missionEndHours));
    }

    private static List<SimulationResult> missed(int count) {
        return Collections.nCopies(count, ScoreTest.wreckMissed());
    }

    @SafeVarargs
    private static List<SimulationResult> runs(List<SimulationResult>... parts) {
        return Stream.of(parts).flatMap(List::stream).toList();
    }

    // 100 %, 10 h, 80 h in the water.
    private static final RatedFleet SAFE = rated(20, found(5, 10));
    // 80 %, 4 h, 44.8 h in the water.
    private static final RatedFleet QUICK = rated(10, runs(found(4, 4), missed(1)));
    // 60 %, 2 h, 48 h in the water: the fastest, but under a threshold of 70 %.
    private static final RatedFleet UNSAFE = rated(5, runs(found(3, 2), missed(2)));

    @Test
    void choose_keepsOnlyTheFleetsThatReachTheThreshold() {
        ProposedFleets proposed = ProposedFleets.choose(List.of(UNSAFE, SAFE, QUICK), 70);

        assertThat(proposed.thresholdReached()).isTrue();
        assertThat(proposed.safest()).isEqualTo(SAFE);
        assertThat(proposed.fastest()).contains(QUICK);
        assertThat(proposed.mostEconomical()).contains(QUICK);
    }

    @Test
    void choose_thresholdReachedExactly_counts() {
        ProposedFleets proposed = ProposedFleets.choose(List.of(UNSAFE), 60);

        assertThat(proposed.thresholdReached()).isTrue();
        assertThat(proposed.fastest()).contains(UNSAFE);
    }

    @Test
    void choose_noFleetReachesTheThreshold_givesTheSafestOneOnly() {
        ProposedFleets proposed = ProposedFleets.choose(List.of(UNSAFE, QUICK), 95);

        assertThat(proposed.thresholdReached()).isFalse();
        assertThat(proposed.safest()).isEqualTo(QUICK);
        assertThat(proposed.fastest()).isEmpty();
        assertThat(proposed.mostEconomical()).isEmpty();
    }

    @Test
    void choose_tie_keepsTheFleetThatLosesFewerDrones() {
        SimulationResult foundButOneDroneLost = ScoreTest.result(EndReason.TARGET_DETECTED, true,
                40, Optional.empty(), 10, 1);
        RatedFleet losesDrones = rated(15, Collections.nCopies(5, foundButOneDroneLost));

        ProposedFleets proposed = ProposedFleets.choose(List.of(losesDrones, SAFE), 70);

        assertThat(proposed.safest()).isEqualTo(SAFE);
        assertThat(proposed.fastest()).contains(SAFE);
        assertThat(proposed.mostEconomical()).contains(SAFE);
    }

    @Test
    void choose_perfectTie_keepsTheFirstFleetTried() {
        RatedFleet sameAsSafe = rated(19, found(5, 10));

        assertThat(ProposedFleets.choose(List.of(sameAsSafe, SAFE), 70).safest())
                .isEqualTo(sameAsSafe);
    }

    @Test
    void choose_noFleet_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> ProposedFleets.choose(List.of(), 80))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at least one fleet");
    }

    @Test
    void choose_thresholdOutOfRange_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> ProposedFleets.choose(List.of(SAFE), 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("success threshold");
        assertThatThrownBy(() -> ProposedFleets.choose(List.of(SAFE), 100.5))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
