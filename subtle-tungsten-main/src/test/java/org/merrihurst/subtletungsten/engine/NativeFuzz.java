package org.merrihurst.subtletungsten.engine;

import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.engine.ball.BallWear;
import org.merrihurst.subtletungsten.engine.ball.BatterState;
import org.merrihurst.subtletungsten.engine.ball.Confidence;
import org.merrihurst.subtletungsten.engine.ball.Delivery;
import org.merrihurst.subtletungsten.engine.ball.Farming;
import org.merrihurst.subtletungsten.engine.ball.FieldEffect;
import org.merrihurst.subtletungsten.engine.ball.GroundEffect;
import org.merrihurst.subtletungsten.engine.ball.KeeperStance;
import org.merrihurst.subtletungsten.engine.ball.Landing;
import org.merrihurst.subtletungsten.engine.ball.Leadership;
import org.merrihurst.subtletungsten.engine.ball.Pressure;
import org.merrihurst.subtletungsten.engine.ball.SetUp;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.PlayingLight;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldReading;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingDetail;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Makes up players, sides and deliveries from a seed, for the harnesses that write the Rust port's goldens. The Rust
 * tests make up the same ones from the same seed ({@code subtle-tungsten-native/tests/fuzz/mod.rs}), so the goldens
 * needn't hold them: whatever is drawn here in a new order is drawn in it there too.
 */
public final class NativeFuzz {

    /** Every format, the super over last. */
    public static final List<MatchType> TYPES = List.of(MatchType.TEST, MatchType.FOUR_DAY, MatchType.FIFTY_OVER,
            MatchType.TWENTY_OVER, MatchType.T10, MatchType.HUNDRED, MatchType.SUPER_OVER);

    private NativeFuzz() {
    }

    public static <T> T any(T[] values, SplittableRandom random) {
        return values[random.nextInt(values.length)];
    }

    /** One in {@code n}. */
    static boolean oneIn(int n, SplittableRandom random) {
        return random.nextInt(n) == 0;
    }

    private static int near(int rating, SplittableRandom random) {
        return Math.clamp(rating + random.nextInt(51) - 25, 0, 100);
    }

    /** A player, one in four of whom has nothing but overall ratings. */
    public static Player player(int id, boolean keeper, SplittableRandom random) {
        boolean flat = oneIn(4, random);
        int bat = random.nextInt(101);
        BattingHand hand = any(BattingHand.values(), random);
        BattingAttributes batting = flat ? new BattingAttributes(bat, hand)
                : new BattingAttributes(bat, near(bat, random), near(bat, random), near(bat, random),
                near(bat, random), hand, near(bat, random), near(bat, random), near(bat, random), near(bat, random));
        int bowl = random.nextInt(101);
        BowlingArm arm = any(BowlingArm.values(), random);
        BowlingStyle style = any(BowlingStyle.values(), random);
        int speed = style.typicalSpeedInMph() + random.nextInt(21) - 12;
        BowlingAttributes bowling = flat ? new BowlingAttributes(bowl, arm, style, speed)
                : new BowlingAttributes(bowl, arm, style, speed, near(bowl, random), near(bowl, random),
                near(bowl, random), near(bowl, random), new BowlingDetail(random.nextInt(41) - 20,
                random.nextInt(41) - 20, random.nextInt(41) - 20, random.nextInt(41) - 20, random.nextInt(41) - 20,
                random.nextInt(41) - 20));
        int field = random.nextInt(101);
        // Ratings out of a few, so that there are ties to settle
        FieldingAttributes fielding = flat ? new FieldingAttributes(field, near(field, random))
                : new FieldingAttributes(field / 10 * 10, near(field, random), random.nextInt(11) * 10,
                random.nextInt(11) * 10, random.nextInt(101));
        return new Player("Player " + id, batting, bowling, keeper, random.nextInt(21) - 10, fielding);
    }

    /** A side of eight to eleven, numbered from {@code first}, one in six of which has no keeper. */
    public static Team team(int first, SplittableRandom random) {
        int size = oneIn(3, random) ? Team.FEWEST + random.nextInt(4) : Team.FULL;
        int keeper = oneIn(6, random) ? -1 : random.nextInt(size);
        List<Player> players = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            players.add(player(first + i, i == keeper, random));
        }
        Team team = new Team(players, "Side " + first, first + 1);
        return oneIn(2, random) ? team.captainedBy(players.get(random.nextInt(size))) : team;
    }

    public static Boundary boundary(SplittableRandom random) {
        Boundary boundary = switch (random.nextInt(3)) {
            case 0 -> Boundary.REFERENCE;
            case 1 -> Boundary.round(45 + random.nextInt(41));
            default -> {
                List<Double> radii = new ArrayList<>();
                for (int i = 0; i < Boundary.BEARINGS; i++) {
                    radii.add(48 + random.nextDouble() * 38);
                }
                yield new Boundary(radii);
            }
        };
        return oneIn(4, random) ? boundary.forWomen() : boundary;
    }

    public static GroundEffect ground(Category category, SplittableRandom random) {
        return new GroundEffect(boundary(random)).judgedAs(category).bowledTowards(any(End.values(), random));
    }

    public static Wind wind(SplittableRandom random) {
        return random.nextBoolean() ? Wind.CALM : new Wind(random.nextDouble() * 40, random.nextInt(360));
    }

    public static Weather weather(SplittableRandom random) {
        return new Weather(any(Weather.Sky.values(), random), oneIn(4, random), any(PlayingLight.values(), random),
                wind(random));
    }

    /** A field of so many: one a preset gives, or one nobody would set. */
    public static Field field(int fielders, SplittableRandom random) {
        if (!oneIn(3, random)) {
            return any(FieldPreset.values(), random).field(any(InningsPhase.values(), random),
                    any(BowlingStyle.values(), random)).thinnedTo(fielders);
        }
        List<Position> positions = new ArrayList<>();
        while (positions.size() < fielders) {
            Position position = any(Position.values(), random);
            if (!positions.contains(position)) {
                positions.add(position);
            }
        }
        return new Field(positions);
    }

    public static PitchAttributes pitch(SplittableRandom random) {
        return new PitchAttributes(random.nextInt(101), random.nextInt(101), random.nextInt(101));
    }

    public static Trajectory trajectory(SplittableRandom random) {
        Angle angle = any(Angle.values(), random);
        PitchSpot target = new PitchSpot(random.nextDouble() * 12, random.nextDouble() * 100 - 50);
        PitchSpot landed = new PitchSpot(random.nextDouble() * 14 - 1, random.nextDouble() * 140 - 70);
        double swing = random.nextDouble() * 40 - 20;
        double deviation = random.nextDouble() * 60 - 30;
        Bounce bounce = any(Bounce.values(), random);
        Variation.Kind kind = any(Variation.Kind.values(), random);
        boolean picked = random.nextBoolean();
        return new Trajectory(angle, target, landed, swing, deviation, bounce,
                new Variation(kind, kind != Variation.Kind.STOCK && picked));
    }

    /** A delivery with whatever combination of influences comes up. */
    public static Delivery delivery(List<Player> players, SplittableRandom random) {
        Player bowler = players.get(random.nextInt(players.size()));
        Player batter = players.get(random.nextInt(players.size()));
        MatchType type = TYPES.get(random.nextInt(TYPES.size()));
        int faced = random.nextInt(300);
        Category category = any(Category.values(), random);
        Delivery delivery = Delivery.of(bowler, batter, type)
                .withCategory(category)
                .withAggression(any(BattingAggression.values(), random))
                .withPitch(pitch(random))
                .withBatterState(new BatterState(faced, random.nextInt(faced + 1), random.nextInt(230)))
                .withBallAge(random.nextInt(120))
                .withFatigue(oneIn(3, random) ? random.nextDouble() * 20 : 0)
                .withKeeping(random.nextInt(101))
                .withPressure(new Pressure(random.nextInt(12), random.nextInt(80),
                        random.nextBoolean() ? 0 : random.nextDouble() * 0.2, random.nextInt(4)))
                .withWeather(weather(random))
                .withPhase(any(InningsPhase.values(), random))
                .withReading(any(FieldReading.values(), random))
                .withArm(oneIn(3, random) ? random.nextDouble() * 30 - 15 : 0)
                .withFarming(any(Farming.values(), random))
                .withFreeHit(oneIn(10, random))
                .withKeeperStance(any(KeeperStance.values(), random))
                .withGround(ground(category, random))
                .withBouncersBowled(random.nextInt(4));
        if (random.nextBoolean()) {
            delivery = delivery.withNonStriker(players.get(random.nextInt(players.size())));
        }
        if (random.nextBoolean()) {
            delivery = delivery.withField(FieldEffect.of(field(6 + random.nextInt(4), random)));
        }
        if (oneIn(3, random)) {
            delivery = delivery.withSetUp(new SetUp(any(SetUp.Kind.values(), random), random.nextDouble()));
        }
        if (oneIn(3, random)) {
            delivery = delivery.withConfidence(new Confidence(random.nextDouble() * 2 - 1,
                    random.nextDouble() * 2 - 1));
        }
        if (oneIn(3, random)) {
            delivery = delivery.withLeadership(new Leadership(random.nextDouble() * 6 - 3,
                    random.nextDouble() * 6 - 3));
        }
        if (random.nextBoolean()) {
            delivery = delivery.withWear(BallWear.of(type, delivery.ballAge()));
        }
        if (oneIn(3, random)) {
            delivery = delivery.withRoleFit(random.nextDouble() * 6 - 5);
        }
        if (random.nextInt(4) > 0) {
            Trajectory trajectory = trajectory(random);
            PitchAttributes surface = random.nextBoolean() ? delivery.pitch() : pitch(random);
            delivery = delivery.withLanding(new Landing.Pitched(trajectory, surface), any(Zone.values(), random));
            // Only a ball that lands somewhere is ever played an unorthodox shot
            delivery = delivery.withShot(any(ShotKind.values(), random));
        }
        return delivery;
    }

    /** A running hash of numbers, which the Rust tests work out alike. */
    public static final class Hash {
        private long hash = 0xcbf29ce484222325L;

        public Hash add(long value) {
            hash = (hash ^ value) * 0x100000001b3L;
            // Folded, as a multiplication carries nothing down from the top bits, where a double's differences may be
            hash ^= hash >>> 32;
            return this;
        }

        public Hash add(double value) {
            // Both zeros are the same number to everything that reads one
            return add(Double.doubleToRawLongBits(value + 0.0));
        }

        @Override
        public String toString() {
            return Long.toHexString(hash);
        }
    }
}
