package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.PlayingLight;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.lang.ref.Cleaner;
import java.lang.ref.Reference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Decides each ball as {@link AttributeBasedBallCalculator} does, in the Rust port of the engine
 * ({@code subtle-tungsten-native}), loaded as a library. The app uses it in place of that calculator when
 * {@code subtletungsten.native-library} is the library's path, whichever profile is active.
 * <p>
 * The port has the calculator's sums and tables but not this engine's models of the pitch, the field, the ground, the
 * wind, the ball's wear, the light, a bowler's variations and a batter's unorthodox shots, so what those make of a
 * delivery ({@link LandingEffect}, {@link FieldOdds}, {@link GroundOdds}, {@link Breeze}, {@link BallWear},
 * {@link PinkBall}, {@link VariationOdds}, {@link UnorthodoxOdds}) is worked out here and passed across with the rest
 * of it. It draws from a copy of Java's default generator, so with a seed it decides
 * every ball as the Java calculator with that seed does, which {@code NativeBallCalculatorTest} checks.
 * <p>
 * Only the calculator the app is given is replaced: the simulators that make calculators of their own (the win
 * chances, a career's other fixtures) still make the Java one.
 */
@Component
@Primary
@ConditionalOnProperty("subtletungsten.native-library")
public final class NativeBallCalculator implements BallCalculator {

    /** How many doubles a delivery crosses as, which the library must agree with. */
    private static final int FIELDS = 92;
    private static final long FAILED = -1;
    private static final WicketType[] WICKETS = {WicketType.BOWLED, WicketType.CAUGHT, WicketType.LBW,
            WicketType.RUN_OUT, WicketType.STUMPED, WicketType.RETIRED_OUT, WicketType.HIT_THE_BALL_TWICE,
            WicketType.HIT_WICKET, WicketType.OBSTRUCTING_THE_FIELD, WicketType.TIMED_OUT};
    private static final Extra[] EXTRAS = {Extra.WIDE, Extra.NO_BALL, Extra.BYE, Extra.LEG_BYE};
    private static final Cleaner CLEANER = Cleaner.create();
    private static final Logger logger = LoggerFactory.getLogger(NativeBallCalculator.class);

    private final MemorySegment calculator;
    private final MethodHandle calculate;

    /**
     * The app's calculator, which draws differently every time it's started, as the Java one does.
     */
    @Autowired
    public NativeBallCalculator(@Value("${subtletungsten.native-library}") String library) {
        this(Path.of(library), ThreadLocalRandom.current().nextLong());
        logger.info("Balls are decided by the native library {}", library);
    }

    /**
     * @param library the port's library, as {@code cargo build --release} makes it
     * @param seed    as {@link AttributeBasedBallCalculator#AttributeBasedBallCalculator(long)}'s
     */
    public NativeBallCalculator(Path library, long seed) {
        if (!Files.isRegularFile(library)) {
            throw new IllegalArgumentException("The native library isn't there: " + library);
        }
        Linker linker = Linker.nativeLinker();
        // Loaded for as long as the JVM runs, as the app's calculator lives that long anyway
        SymbolLookup symbols = SymbolLookup.libraryLookup(library, Arena.global());
        try {
            long fields = (long) handle(linker, symbols, "st_delivery_fields",
                    FunctionDescriptor.of(ValueLayout.JAVA_LONG)).invokeExact();
            if (fields != FIELDS) {
                throw new IllegalStateException("The native library reads a delivery as " + fields
                        + " numbers and this engine writes " + FIELDS + ": build it again from this branch");
            }
            this.calculator = (MemorySegment) handle(linker, symbols, "st_calculator_new",
                    FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.JAVA_LONG)).invokeExact(seed);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException("The native library couldn't be called: " + library, e);
        }
        this.calculate = handle(linker, symbols, "st_calculate_ball", FunctionDescriptor.of(ValueLayout.JAVA_LONG,
                ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_LONG));
        MethodHandle free = handle(linker, symbols, "st_calculator_free",
                FunctionDescriptor.ofVoid(ValueLayout.ADDRESS));
        MemorySegment owned = calculator;
        // The port's half of the calculator goes when this half does
        CLEANER.register(this, () -> {
            try {
                free.invokeExact(owned);
            } catch (Throwable e) {
                throw new IllegalStateException("The native calculator couldn't be freed", e);
            }
        });
    }

    private static MethodHandle handle(Linker linker, SymbolLookup symbols, String name, FunctionDescriptor type) {
        return linker.downcallHandle(symbols.find(name)
                .orElseThrow(() -> new IllegalStateException("The native library has no " + name)), type);
    }

    @Override
    public BallResult calculateBall(Delivery delivery) {
        long packed;
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment fields = arena.allocate(ValueLayout.JAVA_DOUBLE, FIELDS);
            int written = new Writer(fields).write(delivery);
            if (written != FIELDS) {
                throw new IllegalStateException("A delivery is " + written + " numbers, not " + FIELDS);
            }
            packed = (long) calculate.invokeExact(calculator, fields, (long) FIELDS);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException("The native calculator couldn't be called", e);
        } finally {
            // Until the call is over, so the port's half isn't freed under it
            Reference.reachabilityFence(this);
        }
        if (packed == FAILED) {
            throw new IllegalStateException("The native calculator couldn't decide the ball: " + delivery);
        }
        return result(packed, delivery.batter());
    }

    /**
     * The ball as the Java calculator builds it: its runs, then a byte each for the dismissal, the extra and
     * whether it was the non-striker who was run out.
     */
    private static BallResult result(long packed, Player batter) {
        int runs = (int) (packed & 0xff);
        int wicket = (int) (packed >> 8 & 0xff);
        int extra = (int) (packed >> 16 & 0xff);
        boolean nonStrikerOut = (packed >> 24 & 1) != 0;
        if (extra != 0) {
            return BallResult.extra(EXTRAS[extra - 1], runs, batter);
        }
        if (wicket == 0) {
            return new BallResult(runs, false, batter, null);
        }
        WicketType type = WICKETS[wicket - 1];
        return type == WicketType.RUN_OUT ? BallResult.runOut(runs, batter, nonStrikerOut)
                : new BallResult(0, true, batter, type);
    }

    /**
     * Writes a delivery as the port's {@code ffi.rs} reads one, number by number, so the two change together.
     */
    private static final class Writer {
        private final MemorySegment fields;
        private int next;

        Writer(MemorySegment fields) {
            this.fields = fields;
        }

        private void put(double value) {
            fields.setAtIndex(ValueLayout.JAVA_DOUBLE, next++, value);
        }

        private void put(boolean flag) {
            put(flag ? 1 : 0);
        }

        private void put(Approach approach, boolean sixes) {
            put(approach.wicketFactor());
            put(approach.scoringFactor());
            put(approach.boundaryFactor());
            if (sixes) {
                put(approach.sixFactor());
            }
        }

        /**
         * @return how many numbers were written
         */
        int write(Delivery delivery) {
            BattingAttributes batting = delivery.batter().battingAttributes();
            BowlingAttributes bowling = delivery.bowler().bowlingAttributes();
            LandingEffect landing = LandingEffect.of(delivery);
            GroundOdds ground = GroundOdds.of(delivery);

            put(switch (delivery.matchType().tempo()) {
                case LONG -> 0;
                case ONE_DAY -> 1;
                case TWENTY20 -> 2;
            });
            put(switch (delivery.category()) {
                case MEN -> 0;
                case WOMEN -> 1;
            });
            put(switch (delivery.aggression()) {
                case ATTACK -> 0;
                case NEUTRAL -> 1;
                case DEFEND -> 2;
            });
            put(switch (delivery.phase()) {
                case POWERPLAY -> 0;
                case MIDDLE_OVERS -> 1;
                case DEATH_OVERS -> 2;
                case NONE -> 3;
            });

            put(batting.overallRating());
            put(batting.seamAbility());
            put(batting.spinAbility());
            put(batting.aggressiveAbility());
            put(batting.defensiveAbility());
            put(switch (batting.hand()) {
                case RIGHT -> 0;
                case LEFT -> 1;
            });
            put(batting.runningAbility());
            put(batting.powerAbility());
            put(batting.shortBallAbility());
            put(batting.composure());
            put(delivery.batter().form());

            put(bowling.overallRating());
            put(switch (bowling.arm()) {
                case RIGHT -> 0;
                case LEFT -> 1;
            });
            put(switch (bowling.style()) {
                case FAST -> 0;
                case FAST_MEDIUM -> 1;
                case MEDIUM_FAST -> 2;
                case MEDIUM -> 3;
                case FINGER_SPIN -> 4;
                case WRIST_SPIN -> 5;
            });
            put(bowling.speedInMph());
            put(bowling.accuracy());
            put(bowling.movement());
            put(bowling.stamina());
            put(bowling.death());
            put(bowling.swing());
            put(bowling.seam());
            put(bowling.bounce());
            put(bowling.flight());
            put(bowling.composure());
            put(delivery.bowler().form());

            // Without a non-striker to go by, the striker is taken to have a partner who runs just as they do
            BattingAttributes partner = delivery.nonStriker() == null ? batting
                    : delivery.nonStriker().battingAttributes();
            put(partner.runningAbility());
            put(partner.overallRating());

            PitchAttributes surface = landing.surface();
            put(surface.seamMovement());
            put(surface.unevenBounce());
            put(surface.spin());

            put(delivery.batterState().ballsFaced());
            put(delivery.batterState().ballsSinceBreak());
            put(delivery.batterState().runs());
            put(delivery.pressure().dotBalls());
            put(delivery.pressure().partnershipBalls());
            put(delivery.pressure().quickWickets());
            put(delivery.pressure().nerves());

            put(delivery.ballAge());
            put(delivery.fatigue());
            put(delivery.keepingForByes());
            put(switch (delivery.weather().sky()) {
                case CLEAR -> 0;
                case CLOUDY -> 1;
                case OVERCAST -> 2;
            });
            put(delivery.weather().dew());
            put(delivery.arm());
            put(switch (delivery.farming()) {
                case NONE -> 0;
                case REFUSE_SINGLES -> 1;
                case LOOK_FOR_ONE -> 2;
            });

            put(delivery.landing() instanceof Landing.Pitched);
            put(landing.survivalEdge());
            put(landing.scoringEdge());
            put(landing.boundaryFactor());
            put(switch (landing.wide()) {
                case DRAWN -> 0;
                case CALLED -> 1;
                case NOT_CALLED -> 2;
            });
            put(landing.bowledFactor());
            put(landing.lbwFactor());
            put(landing.stumpedFactor());
            put(landing.noBall());

            put(delivery.setUp().survivalEdge());
            put(delivery.setUp().scoringEdge());
            put(Approach.of(delivery.reading(), batting), false);
            put(delivery.freeHit());
            put(delivery.confidence().batter());
            put(delivery.confidence().bowler());
            put(delivery.leadership().batter());
            put(delivery.leadership().bowler());

            put(FieldOdds.of(delivery), true);
            put(ground.boundaryFactor());
            put(ground.sixFactor());
            put(ground.deepCatchFactor());
            // Only a ground that isn't the reference one changes the catches in the deep, so only there is it asked
            put(ground.deepCatchFactor() == 1 ? 0 : FieldOdds.caughtInTheDeep(delivery));
            put(switch (delivery.keeperStance()) {
                case USUAL -> 0;
                case UP -> 1;
                case BACK -> 2;
            });

            // Each comes to nothing in a match without it, and adding nothing leaves the sums as they were
            PlayingLight light = delivery.weather().light();
            put(Breeze.of(delivery.weather().wind(), delivery.ground().towards()).rating(bowling, delivery.ballAge(),
                    light));
            put(bowling.style().isSpin()
                    ? AttributeBasedBallCalculator.movementFactor(bowling) * delivery.wear().spinRating() : 0);
            put(PinkBall.rating(bowling, delivery.ballAge(), light));
            put(delivery.wear().boundaryFactor());
            put(delivery.roleFit());
            VariationOdds variation = VariationOdds.of(delivery);
            put(variation.survival());
            put(variation.scoring());
            UnorthodoxOdds unorthodox = UnorthodoxOdds.of(delivery);
            put(delivery.shot() != ShotKind.ORTHODOX);
            put(unorthodox.scoring(), true);
            put(unorthodox.wickets());
            put(unorthodox.bowled());
            put(unorthodox.lbw());
            put(unorthodox.stumped());
            return next;
        }
    }
}
