package fr.gakkel.swarmsimulator.swarmserver.domain;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class SensorLookTest {

    @Nested
    class ChanceToDrawNow {

        @Test
        void firstStepOfALook_drawsTheWholeChance() {
            double chance = SensorLook.NONE.chanceToDrawNow(0.9);

            assertThat(chance).isEqualTo(0.9);
        }

        @Test
        void betterChanceLater_drawsOnlyWhatWasNotDrawnYet() {
            // 0.5 drawn and missed, then 0.9: 1 - (1 - 0.5)(1 - 0.8) = 0.9 over the look.
            SensorLook afterHalf = SensorLook.NONE.seeing(0.5);

            double chance = afterHalf.chanceToDrawNow(0.9);

            assertThat(chance).isCloseTo(0.8, within(1e-12));
        }

        @Test
        void sameOrLowerChance_drawsNothing() {
            SensorLook afterNinety = SensorLook.NONE.seeing(0.9);

            assertThat(afterNinety.chanceToDrawNow(0.9)).isZero();
            assertThat(afterNinety.chanceToDrawNow(0.3)).isZero();
        }

        @Test
        void aWholeLook_givesTheBestChanceOfTheLook() {
            // A drone that comes closer and closer: the chance of detection over the look is
            // the best chance it reached, whatever the number of steps.
            double[] chancesStepByStep = {0.01, 0.2, 0.45, 0.9, 0.9, 0.6};
            SensorLook look = SensorLook.NONE;
            double chanceOfMissingSoFar = 1.0;
            for (double chanceNow : chancesStepByStep) {
                chanceOfMissingSoFar *= 1.0 - look.chanceToDrawNow(chanceNow);
                look = look.seeing(chanceNow);
            }

            assertThat(1.0 - chanceOfMissingSoFar).isCloseTo(0.9, within(1e-12));
        }
    }

    @Test
    void seeing_keepsTheBestChance() {
        SensorLook look = SensorLook.NONE.seeing(0.6).seeing(0.3);

        assertThat(look.bestChance()).isEqualTo(0.6);
    }
}
