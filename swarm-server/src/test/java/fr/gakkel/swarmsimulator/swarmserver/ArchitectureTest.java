package fr.gakkel.swarmsimulator.swarmserver;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.AccessTarget.CodeUnitAccessTarget;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaConstructor;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.junit.ArchTests;
import com.tngtech.archunit.lang.ArchRule;
import fr.gakkel.swarmsimulator.swarmserver.domain.BoidsConfig;
import fr.gakkel.swarmsimulator.swarmserver.domain.DroneSpecification;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineDirection;
import fr.gakkel.swarmsimulator.swarmserver.domain.LineSpacing;
import fr.gakkel.swarmsimulator.swarmserver.domain.Motion;
import fr.gakkel.swarmsimulator.swarmserver.domain.MovementLimits;
import fr.gakkel.swarmsimulator.swarmserver.domain.Obstacle;
import fr.gakkel.swarmsimulator.swarmserver.domain.PlannedDrone;
import fr.gakkel.swarmsimulator.swarmserver.domain.SearchArea;
import fr.gakkel.swarmsimulator.swarmserver.domain.SeenBand;
import fr.gakkel.swarmsimulator.swarmserver.domain.Vector3D;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.AscentDecision;
import fr.gakkel.swarmsimulator.swarmserver.domain.onboard.SearchPattern;
import fr.gakkel.swarmsimulator.swarmserver.simulation.SimulationLoop;
import java.time.Clock;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.random.RandomGenerator;

/**
 * Checks the dependency rule of the server (#174): the domain is plain Java at the center,
 * the simulation engine only uses the domain, and the adapters ({@code server} for gRPC,
 * {@code config} for files and environment variables) stay outside. It also guards determinism
 * (#206): the engine uses no unseeded random, no computer clock and no non-exact {@code Math}.
 *
 * <p>The rules are grouped by theme in nested classes, each included with {@link ArchTests}.
 */
@AnalyzeClasses(
        packages = "fr.gakkel.swarmsimulator.swarmserver",
        importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final String DOMAIN = "..swarmserver.domain..";
    private static final String ONBOARD = "..swarmserver.domain.onboard..";
    private static final String SIMULATION = "..swarmserver.simulation..";
    private static final String SERVER = "..swarmserver.server..";
    private static final String CONFIG = "..swarmserver.config..";
    private static final String EVALUATION = "..swarmserver.evaluation..";
    private static final String SCORING = "..swarmserver.scoring..";

    private static final String GRPC = "io.grpc..";
    private static final String PROTOBUF = "com.google.protobuf..";
    private static final String SPRING = "org.springframework..";

    /**
     * Classes generated from the protobuf contract (module {@code contracts}): one package for
     * each {@code java_package} in {@code contracts/src/main/proto/}. Add a new one here.
     */
    private static final String[] GENERATED_CONTRACT = {
        "io.gakkel.swarm.contracts..", "fr.gakkel.swarmsimulator.contracts.."
    };

    private static final Set<String> NON_EXACT_MATH_FUNCTIONS = Set.of(
            "exp", "expm1", "log", "log10", "log1p", "pow", "cbrt", "hypot",
            "sin", "cos", "tan", "asin", "acos", "atan", "atan2", "sinh", "cosh", "tanh");

    /** Clock factories that read the computer clock: {@code system}, {@code systemUTC}... */
    private static final Set<String> COMPUTER_CLOCK_FACTORIES = Set.of(
            "system", "systemUTC", "systemDefaultZone", "tickMillis", "tickSeconds", "tickMinutes");

    /**
     * A call or a method reference ({@code UUID::randomUUID}) that draws a number with no seed.
     * Seeded generators ({@code new Random(seed)}) stay allowed. Checked by
     * {@link DeterminismRulesTest}.
     */
    static final DescribedPredicate<JavaAccess<?>> UNSEEDED_RANDOM =
            DescribedPredicate.describe("unseeded random", ArchitectureTest::isUnseededRandom);

    /**
     * A call or a method reference that reads the computer clock. A clock given by the caller
     * ({@code Instant.now(clock)}) stays allowed. Checked by {@link DeterminismRulesTest}.
     */
    static final DescribedPredicate<JavaAccess<?>> COMPUTER_CLOCK =
            DescribedPredicate.describe("the computer clock", ArchitectureTest::isComputerClock);

    static final DescribedPredicate<JavaAccess<?>> UNSEEDED_RANDOM_OR_COMPUTER_CLOCK =
            UNSEEDED_RANDOM.or(COMPUTER_CLOCK).as("unseeded random or the computer clock");

    /**
     * A call or a method reference ({@code Math::sin}) to a function of {@link Math} whose result
     * may differ in the last bit from one JVM to another: the Javadoc of {@code Math} allows
     * 1 ulp of error for them. Exact functions ({@code sqrt}, {@code abs}, {@code floor}...) are
     * not listed. Checked by {@link DeterminismRulesTest}.
     */
    static final DescribedPredicate<JavaAccess<?>> NON_EXACT_MATH_FUNCTION =
            DescribedPredicate.describe("a non-exact function of Math, use StrictMath",
                    access -> access.getTargetOwner().isEquivalentTo(Math.class)
                            && NON_EXACT_MATH_FUNCTIONS.contains(access.getName()));

    /**
     * What the software of a drone may use (#216, ADR-0016): its own package, plain Java, and the
     * few domain classes that tell nothing about the simulated world. A list of what is allowed,
     * not of what is forbidden: a new class of the engine is forbidden from its first day. Add a
     * class here only if a real drone has this information on board. Checked by
     * {@link OnboardRulesTest}.
     */
    static final DescribedPredicate<JavaClass> ON_BOARD_A_DRONE =
            JavaClass.Predicates.resideInAnyPackage(ONBOARD, "java..")
                    .or(JavaClass.Predicates.belongToAnyOf(
                            Vector3D.class, Motion.class, SearchArea.class, Obstacle.class,
                            BoidsConfig.class, LineSpacing.class, LineDirection.class,
                            SeenBand.class,
                            // The plan from the drone carrier, and the drone's own data sheet.
                            PlannedDrone.class, DroneSpecification.class,
                            MovementLimits.class))
                    .as("are on board a drone");

    private static boolean isUnseededRandom(JavaAccess<?> access) {
        JavaClass owner = access.getTargetOwner();
        String name = access.getName();
        List<JavaClass> parameters = parametersOf(access);
        boolean isConstructor = name.equals(JavaConstructor.CONSTRUCTOR_NAME);
        return (owner.isEquivalentTo(UUID.class) && name.equals("randomUUID"))
                || ((owner.isEquivalentTo(Math.class) || owner.isEquivalentTo(StrictMath.class))
                        && name.equals("random"))
                || (owner.isEquivalentTo(ThreadLocalRandom.class) && name.equals("current"))
                || (owner.isEquivalentTo(RandomGenerator.class)
                        && (name.equals("getDefault") || name.equals("of")))
                || (isConstructor && parameters.isEmpty()
                        && owner.isAssignableTo(RandomGenerator.class))
                || (owner.isEquivalentTo(Collections.class) && name.equals("shuffle")
                        && parameters.size() == 1);
    }

    private static boolean isComputerClock(JavaAccess<?> access) {
        JavaClass owner = access.getTargetOwner();
        String name = access.getName();
        return (owner.isEquivalentTo(System.class)
                        && (name.equals("currentTimeMillis") || name.equals("nanoTime")))
                || (owner.getPackageName().equals("java.time") && name.equals("now")
                        && !isOneClock(parametersOf(access)))
                || (owner.isEquivalentTo(Clock.class) && COMPUTER_CLOCK_FACTORIES.contains(name));
    }

    private static List<JavaClass> parametersOf(JavaAccess<?> access) {
        return access.getTarget() instanceof CodeUnitAccessTarget target
                ? target.getRawParameterTypes()
                : List.of();
    }

    private static boolean isOneClock(List<JavaClass> parameters) {
        return parameters.size() == 1 && parameters.get(0).isEquivalentTo(Clock.class);
    }

    @ArchTest
    static final ArchTests domain = ArchTests.in(DomainRules.class);

    @ArchTest
    static final ArchTests onboard = ArchTests.in(OnboardRules.class);

    @ArchTest
    static final ArchTests engine = ArchTests.in(EngineRules.class);

    @ArchTest
    static final ArchTests evaluation = ArchTests.in(EvaluationRules.class);

    @ArchTest
    static final ArchTests scoring = ArchTests.in(ScoringRules.class);

    @ArchTest
    static final ArchTests adapters = ArchTests.in(AdapterRules.class);

    @ArchTest
    static final ArchRule server_packages_have_no_cycles =
            slices().matching("fr.gakkel.swarmsimulator.swarmserver.(*)..")
                    .should().beFreeOfCycles();

    /** The domain is at the center: it knows no other package of the server. */
    static final class DomainRules {

        @ArchTest
        static final ArchRule domain_depends_on_no_other_server_package =
                noClasses().that().resideInAPackage(DOMAIN)
                        .should().dependOnClassesThat()
                        .resideInAnyPackage(SIMULATION, EVALUATION, SERVER, CONFIG, SCORING);
    }

    /**
     * A drone decides only from what a real drone knows (#216, ADR-0016): never from the wreck,
     * the true positions or the simulated world.
     */
    static final class OnboardRules {

        @ArchTest
        static final ArchRule onboard_software_uses_only_what_a_drone_has =
                classes().that().resideInAPackage(ONBOARD)
                        .should().onlyDependOnClassesThat(ON_BOARD_A_DRONE);

        @ArchTest
        static final ArchRule search_patterns_and_ascent_decisions_are_on_board =
                classes().that().areAssignableTo(SearchPattern.class)
                        .or().areAssignableTo(AscentDecision.class)
                        .should().resideInAPackage(ONBOARD);
    }

    /** The engine (domain and simulation) runs alone: no adapter, framework or thread. */
    static final class EngineRules {

        @ArchTest
        static final ArchRule simulation_does_not_depend_on_evaluation_or_adapters =
                noClasses().that().resideInAPackage(SIMULATION)
                        .should().dependOnClassesThat()
                        .resideInAnyPackage(EVALUATION, SERVER, CONFIG, SCORING);

        @ArchTest
        static final ArchRule engine_does_not_use_grpc_or_frameworks =
                noClasses().that().resideInAnyPackage(DOMAIN, SIMULATION)
                        .should().dependOnClassesThat()
                        .resideInAnyPackage(GRPC, PROTOBUF, SPRING);

        /**
         * Known exception: {@link SimulationLoop} is the live clock that paces the simulation
         * for Unity, not engine logic. It will move out of the engine in #186; then remove this
         * exception.
         */
        @ArchTest
        static final ArchRule engine_does_not_use_threads_or_schedulers =
                noClasses().that().resideInAnyPackage(DOMAIN, SIMULATION)
                        .and().doNotBelongToAnyOf(SimulationLoop.class)
                        .should().dependOnClassesThat().areAssignableTo(Executor.class)
                        .orShould().dependOnClassesThat()
                        .belongToAnyOf(Executors.class, Thread.class, CompletableFuture.class);

        /**
         * Same seed, same result (#80, #206): the engine draws its random numbers only from
         * generators built from the seed, and reads time only from the simulation clock. The
         * computer time of the cohesion CSV comes as a {@link Clock} from {@code server}.
         */
        @ArchTest
        static final ArchRule engine_uses_no_unseeded_random_or_computer_clock =
                noClasses().that().resideInAnyPackage(DOMAIN, SIMULATION)
                        .should().accessTargetWhere(UNSEEDED_RANDOM_OR_COMPUTER_CLOCK);

        /**
         * Same result on every JVM (#206): these functions of {@link Math} may use an
         * instruction of the processor and differ in the last bit from one machine to another.
         * {@link StrictMath} always runs the same algorithm (fdlibm). {@code Math.sqrt} and the
         * basic operations are exact, so they stay allowed.
         */
        @ArchTest
        static final ArchRule engine_uses_strict_math_for_non_exact_functions =
                noClasses().that().resideInAnyPackage(DOMAIN, SIMULATION)
                        .should().accessTargetWhere(NON_EXACT_MATH_FUNCTION);
    }

    /**
     * The evaluation judges a fleet configuration from many simulations (#82): it may use the
     * engine, never the reverse. It follows the rules of the engine: no adapter, no thread, and
     * the same score for the same seed on every machine.
     */
    static final class EvaluationRules {

        @ArchTest
        static final ArchRule evaluation_does_not_depend_on_adapters =
                noClasses().that().resideInAPackage(EVALUATION)
                        .should().dependOnClassesThat()
                        .resideInAnyPackage(SERVER, CONFIG, SCORING, GRPC, PROTOBUF, SPRING);

        @ArchTest
        static final ArchRule evaluation_does_not_use_threads_or_schedulers =
                noClasses().that().resideInAPackage(EVALUATION)
                        .should().dependOnClassesThat().areAssignableTo(Executor.class)
                        .orShould().dependOnClassesThat()
                        .belongToAnyOf(Executors.class, Thread.class, CompletableFuture.class);

        @ArchTest
        static final ArchRule evaluation_uses_no_unseeded_random_or_computer_clock =
                noClasses().that().resideInAPackage(EVALUATION)
                        .should().accessTargetWhere(UNSEEDED_RANDOM_OR_COMPUTER_CLOCK);

        @ArchTest
        static final ArchRule evaluation_uses_strict_math_for_non_exact_functions =
                noClasses().that().resideInAPackage(EVALUATION)
                        .should().accessTargetWhere(NON_EXACT_MATH_FUNCTION);
    }

    /**
     * The scoring runs the 300 simulations of a fleet configuration on several threads, and must
     * give the same score for the same seed on every machine (#206). It may read the computer
     * clock: only to show the progress and the computation time, never in a score.
     */
    static final class ScoringRules {

        @ArchTest
        static final ArchRule scoring_uses_no_unseeded_random =
                noClasses().that().resideInAPackage(SCORING)
                        .should().accessTargetWhere(UNSEEDED_RANDOM);

        @ArchTest
        static final ArchRule scoring_uses_strict_math_for_non_exact_functions =
                noClasses().that().resideInAPackage(SCORING)
                        .should().accessTargetWhere(NON_EXACT_MATH_FUNCTION);
    }

    /**
     * The adapters stay apart: only server speaks the contract, config never calls server or
     * scoring.
     */
    static final class AdapterRules {

        @ArchTest
        static final ArchRule only_server_uses_the_generated_contract =
                noClasses().that().resideOutsideOfPackage(SERVER)
                        .should().dependOnClassesThat()
                        .resideInAnyPackage(GENERATED_CONTRACT);

        @ArchTest
        static final ArchRule config_does_not_depend_on_server_evaluation_or_scoring =
                noClasses().that().resideInAPackage(CONFIG)
                        .should().dependOnClassesThat()
                        .resideInAnyPackage(SERVER, EVALUATION, SCORING);
    }
}
