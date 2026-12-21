package fr.gakkel.swarmsimulator.swarmserver.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.offset;

import java.util.List;
import org.junit.jupiter.api.Test;

class ForcedLossesTest {

    private static final double MISSION_END_SECONDS = 9000;
    private static final long SEED = 42L;

    private static List<Double> lossTimes(ForcedLosses forcedLosses) {
        return forcedLosses.losses().stream().map(ForcedLoss::atSeconds).toList();
    }

    @Test
    void none_hasNoLoss() {
        assertThat(ForcedLosses.none().losses()).isEmpty();
    }

    @Test
    void draw_start_putsEveryLossInTheFirstThirdOfTheMission() {
        ForcedLosses forcedLosses =
                ForcedLosses.draw(ForcedLossProfile.START, 3, MISSION_END_SECONDS, SEED);

        assertThat(forcedLosses.losses()).hasSize(3).allSatisfy(loss -> {
            assertThat(loss.atSeconds()).isGreaterThanOrEqualTo(0).isLessThan(3000);
            assertThat(loss.latestSeconds()).isEqualTo(3000);
        });
    }

    @Test
    void draw_middle_putsEveryLossInTheSecondThirdOfTheMission() {
        ForcedLosses forcedLosses =
                ForcedLosses.draw(ForcedLossProfile.MIDDLE, 3, MISSION_END_SECONDS, SEED);

        assertThat(lossTimes(forcedLosses)).allSatisfy(atSeconds ->
                assertThat(atSeconds).isGreaterThanOrEqualTo(3000).isLessThan(6000));
    }

    @Test
    void draw_end_putsEveryLossInTheLastThirdOfTheMission() {
        ForcedLosses forcedLosses =
                ForcedLosses.draw(ForcedLossProfile.END, 3, MISSION_END_SECONDS, SEED);

        assertThat(forcedLosses.losses()).allSatisfy(loss -> {
            assertThat(loss.atSeconds()).isGreaterThanOrEqualTo(6000).isLessThan(9000);
            assertThat(loss.latestSeconds()).isEqualTo(9000);
        });
    }

    @Test
    void draw_spread_putsOneLossInEachSliceOfTheMission() {
        ForcedLosses forcedLosses =
                ForcedLosses.draw(ForcedLossProfile.SPREAD, 3, MISSION_END_SECONDS, SEED);

        List<ForcedLoss> losses = forcedLosses.losses();
        assertThat(losses.get(0).atSeconds()).isGreaterThanOrEqualTo(0).isLessThan(3000);
        assertThat(losses.get(1).atSeconds()).isGreaterThanOrEqualTo(3000).isLessThan(6000);
        assertThat(losses.get(2).atSeconds()).isGreaterThanOrEqualTo(6000).isLessThan(9000);
        assertThat(losses.get(1).latestSeconds()).isEqualTo(6000);
    }

    @Test
    void draw_oneDroneMore_keepsTheLossesOfOneDroneLess() {
        ForcedLosses two = ForcedLosses.draw(ForcedLossProfile.MIDDLE, 2, MISSION_END_SECONDS,
                SEED);
        ForcedLosses three = ForcedLosses.draw(ForcedLossProfile.MIDDLE, 3, MISSION_END_SECONDS,
                SEED);

        assertThat(three.losses().subList(0, 2)).isEqualTo(two.losses());
    }

    @Test
    void draw_spreadWithMoreDrones_keepsTheDroneDrawsOfFewerDrones() {
        ForcedLosses two = ForcedLosses.draw(ForcedLossProfile.SPREAD, 2, MISSION_END_SECONDS,
                SEED);
        ForcedLosses three = ForcedLosses.draw(ForcedLossProfile.SPREAD, 3, MISSION_END_SECONDS,
                SEED);

        assertThat(three.losses().subList(0, 2)).extracting(ForcedLoss::droneDraw)
                .isEqualTo(two.losses().stream().map(ForcedLoss::droneDraw).toList());
    }

    @Test
    void draw_sameSeed_givesTheSameLossesAndAnotherSeedOtherLosses() {
        ForcedLosses first = ForcedLosses.draw(ForcedLossProfile.SPREAD, 3, MISSION_END_SECONDS,
                SEED);
        ForcedLosses again = ForcedLosses.draw(ForcedLossProfile.SPREAD, 3, MISSION_END_SECONDS,
                SEED);
        ForcedLosses other = ForcedLosses.draw(ForcedLossProfile.SPREAD, 3, MISSION_END_SECONDS,
                SEED + 1);

        assertThat(again).isEqualTo(first);
        assertThat(other).isNotEqualTo(first);
    }

    @Test
    void draw_scalesTheSameDrawsToTheMissionEndOfEachFleet() {
        ForcedLosses shortMission = ForcedLosses.draw(ForcedLossProfile.END, 1, 3000, SEED);
        ForcedLosses longMission = ForcedLosses.draw(ForcedLossProfile.END, 1, 6000, SEED);

        assertThat(lossTimes(longMission).get(0))
                .isCloseTo(2 * lossTimes(shortMission).get(0), offset(1e-9));
    }

    @Test
    void draw_droneDraws_areFromZeroToOne() {
        ForcedLosses forcedLosses =
                ForcedLosses.draw(ForcedLossProfile.SPREAD, 5, MISSION_END_SECONDS, SEED);

        assertThat(forcedLosses.losses()).extracting(ForcedLoss::droneDraw).allSatisfy(draw ->
                assertThat(draw).isGreaterThanOrEqualTo(0).isLessThan(1));
    }

    @Test
    void draw_noMissionTime_isRefused() {
        assertThatThrownBy(() -> ForcedLosses.draw(ForcedLossProfile.START, 1, 0, SEED))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("mission end");
    }

    @Test
    void draw_negativeDroneCount_isRefused() {
        assertThatThrownBy(() -> ForcedLosses.draw(ForcedLossProfile.START, -1,
                MISSION_END_SECONDS, SEED))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("drone count");
    }

    @Test
    void forcedLoss_latestBeforeTheLoss_isRefused() {
        assertThatThrownBy(() -> new ForcedLoss(100, 50, 0.5))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void forcedLoss_droneDrawOfOne_isRefused() {
        assertThatThrownBy(() -> new ForcedLoss(100, 200, 1.0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void profileFromSetting_knownName_givesTheProfile() {
        assertThat(ForcedLossProfile.fromSetting(" Spread ")).isEqualTo(ForcedLossProfile.SPREAD);
    }

    @Test
    void profileFromSetting_unknownName_listsTheProfiles() {
        assertThatThrownBy(() -> ForcedLossProfile.fromSetting("late"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("start, middle, end, spread");
    }
}
