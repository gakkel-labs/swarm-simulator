package fr.gakkel.swarmsimulator.swarmserver;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Checks that the determinism rules of {@link ArchitectureTest} (#206) really catch what they
 * forbid, and let through what is allowed. Each small class below uses one thing.
 */
class DeterminismRulesTest {

    private static final ArchRule NO_UNSEEDED_RANDOM_OR_COMPUTER_CLOCK =
            noClasses().should().accessTargetWhere(
                    ArchitectureTest.UNSEEDED_RANDOM_OR_COMPUTER_CLOCK);

    private static final ArchRule NO_NON_EXACT_MATH =
            noClasses().should().accessTargetWhere(ArchitectureTest.NON_EXACT_MATH_FUNCTION);

    @ParameterizedTest
    @ValueSource(classes = {
        UsesRandomUuid.class, UsesRandomUuidReference.class, UsesUnseededRandom.class,
        UsesSecureRandom.class, UsesSplittableRandom.class, UsesDefaultRandomGenerator.class,
        UsesMathRandom.class, UsesStrictMathRandom.class, UsesShuffleWithoutRandom.class,
        UsesCurrentTimeMillis.class, UsesNanoTime.class, UsesInstantNow.class,
        UsesLocalDateTimeNow.class, UsesSystemClockOfAZone.class
    })
    void unseededRandomOrComputerClock_isForbidden(Class<?> offender) {
        JavaClasses classes = new ClassFileImporter().importClasses(offender);

        assertThat(NO_UNSEEDED_RANDOM_OR_COMPUTER_CLOCK.evaluate(classes).hasViolation())
                .isTrue();
    }

    @Test
    void seededRandomAndGivenClock_areAllowed() {
        JavaClasses classes = new ClassFileImporter().importClasses(UsesSeedAndGivenClock.class);

        assertThat(NO_UNSEEDED_RANDOM_OR_COMPUTER_CLOCK.evaluate(classes).hasViolation())
                .isFalse();
    }

    @ParameterizedTest
    @ValueSource(classes = {UsesMathExp.class, UsesMathSinReference.class})
    void nonExactMath_isForbidden(Class<?> offender) {
        JavaClasses classes = new ClassFileImporter().importClasses(offender);

        assertThat(NO_NON_EXACT_MATH.evaluate(classes).hasViolation()).isTrue();
    }

    @Test
    void strictMathAndExactMath_areAllowed() {
        JavaClasses classes = new ClassFileImporter().importClasses(UsesStrictMathAndSqrt.class);

        assertThat(NO_NON_EXACT_MATH.evaluate(classes).hasViolation()).isFalse();
    }

    // The classes below are only read by ArchUnit, never run.

    static class UsesRandomUuid {
        Object use() { return UUID.randomUUID(); }
    }

    static class UsesRandomUuidReference {
        Supplier<UUID> use() { return UUID::randomUUID; }
    }

    static class UsesUnseededRandom {
        Object use() { return new Random(); }
    }

    static class UsesSecureRandom {
        Object use() { return new SecureRandom(); }
    }

    static class UsesSplittableRandom {
        Object use() { return new SplittableRandom(); }
    }

    static class UsesDefaultRandomGenerator {
        Object use() { return RandomGenerator.getDefault(); }
    }

    static class UsesMathRandom {
        double use() { return Math.random(); }
    }

    static class UsesStrictMathRandom {
        double use() { return StrictMath.random(); }
    }

    static class UsesShuffleWithoutRandom {
        void use(List<String> drones) { Collections.shuffle(drones); }
    }

    static class UsesCurrentTimeMillis {
        long use() { return System.currentTimeMillis(); }
    }

    static class UsesNanoTime {
        long use() { return System.nanoTime(); }
    }

    static class UsesInstantNow {
        Object use() { return Instant.now(); }
    }

    static class UsesLocalDateTimeNow {
        Object use() { return LocalDateTime.now(); }
    }

    static class UsesSystemClockOfAZone {
        Object use() { return Clock.system(ZoneOffset.UTC); }
    }

    static class UsesSeedAndGivenClock {
        Object seeded() { return new Random(42L); }
        Object seededSplittable() { return new SplittableRandom(42L); }
        void seededShuffle(List<String> drones, Random seeded) {
            Collections.shuffle(drones, seeded);
        }
        Object instantOfGivenClock(Clock givenClock) { return Instant.now(givenClock); }
        long millisOfGivenClock(Clock givenClock) { return givenClock.millis(); }
    }

    static class UsesMathExp {
        double use(double value) { return Math.exp(value); }
    }

    static class UsesMathSinReference {
        DoubleUnaryOperator use() { return Math::sin; }
    }

    static class UsesStrictMathAndSqrt {
        double use(double value) { return StrictMath.sin(value) + Math.sqrt(value); }
    }
}
