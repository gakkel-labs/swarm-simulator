package fr.gakkel.swarmsimulator.swarmserver.domain.onboard;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PerDroneRandomTest {

    private static final long SEED = 42;

    private static double[] threeDraws(Random random) {
        return new double[] {random.nextDouble(), random.nextDouble(), random.nextDouble()};
    }

    @Test
    void of_sameSeedAndSameDrone_givesTheSameDraws() {
        assertThat(threeDraws(new PerDroneRandom(SEED).of(3)))
                .isEqualTo(threeDraws(new PerDroneRandom(SEED).of(3)));
    }

    @Test
    void of_anotherSeed_givesOtherDraws() {
        assertThat(threeDraws(new PerDroneRandom(SEED + 1).of(3)))
                .isNotEqualTo(threeDraws(new PerDroneRandom(SEED).of(3)));
    }

    @Test
    void of_sameDroneAskedTwice_goesOnWithItsDraws() {
        PerDroneRandom perDrone = new PerDroneRandom(SEED);

        assertThat(perDrone.of(3)).isSameAs(perDrone.of(3));
    }

    @Test
    void of_otherDronesDrawingBefore_doesNotChangeTheDraws() {
        PerDroneRandom crowded = new PerDroneRandom(SEED);
        threeDraws(crowded.of(0));
        threeDraws(crowded.of(7));

        assertThat(threeDraws(crowded.of(3)))
                .isEqualTo(threeDraws(new PerDroneRandom(SEED).of(3)));
    }

    @Test
    void of_dronesThatFollowEachOther_spreadTheirFirstDraws() {
        // new Random(42), new Random(43)... all start near the same number: the seeds are mixed.
        PerDroneRandom perDrone = new PerDroneRandom(SEED);
        Set<Integer> tenths = new HashSet<>();

        for (int launchIndex = 0; launchIndex < 100; launchIndex++) {
            tenths.add((int) (perDrone.of(launchIndex).nextDouble() * 10));
        }

        assertThat(tenths).hasSize(10);
    }

    @Test
    void of_droneId_givesEachDroneItsOwnDraws() {
        UUID first = new UUID(1, 2);
        UUID second = new UUID(2, 1);
        PerDroneRandom crowded = new PerDroneRandom(SEED);
        double[] drawsOfFirst = threeDraws(crowded.of(first));

        assertThat(threeDraws(crowded.of(second)))
                .isNotEqualTo(drawsOfFirst)
                .isEqualTo(threeDraws(new PerDroneRandom(SEED).of(second)));
    }
}
