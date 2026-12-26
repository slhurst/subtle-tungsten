package org.merrihurst.subtletungsten.engine;

import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.engine.ball.BatterState;
import org.merrihurst.subtletungsten.engine.ball.FieldEffect;
import org.merrihurst.subtletungsten.engine.ball.GroundEffect;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.SplittableRandom;

/**
 * Writes what this engine's fielders, umpires, fumbles, rare laws and knocks make of made-up balls, for the Rust port's
 * {@code full::fielding} to check itself against ({@code subtle-tungsten-native/tests/full_fielding.rs}). Run it with
 * the directory to write to, which is {@code subtle-tungsten-native/tests/golden/full}.
 */
public final class NativeFieldingHarness {

    static final int BATCHES = 2000;
    static final int BALLS = 200;

    private NativeFieldingHarness() {
    }

    public static void main(String[] args) throws IOException {
        StringBuilder out = new StringBuilder("# For each two hundred balls: hashes of the placements, and of each"
                + " ball and the next number of the generator after fielding, umpiring, fumbling, rare laws and knocks,"
                + " the last with the state all of them would leave a batter in, then how many wickets fell, chances"
                + " were missed, balls appealed for, fumbled, called and batters hurt\n");
        for (int batch = 0; batch < BATCHES; batch++) {
            out.append(batch(batch)).append('\n');
        }
        Files.writeString(Files.createDirectories(Path.of(args[0])).resolve("fielding_batches.txt"), out);
    }

    private static String batch(int batch) {
        SplittableRandom random = new SplittableRandom(batch);
        Team batting = NativeFuzz.team(0, random);
        Team side = NativeFuzz.team(batting.players().size(), random);
        SplittableRandom fieldingRandom = random.split();
        SplittableRandom umpiringRandom = random.split();
        SplittableRandom fumblingRandom = random.split();
        SplittableRandom rareRandom = random.split();
        SplittableRandom knocksRandom = random.split();
        Fielding fielding = Fielding.seeded(fieldingRandom);
        Umpiring umpiring = Umpiring.seeded(umpiringRandom);
        Fumbling fumbling = Fumbling.seeded(fumblingRandom);
        // Every other batch has them often enough to see plenty of each
        RareLaws rareLaws = RareLaws.seeded(rareRandom, batch % 2 == 0 ? 1 : 1000);
        double often = batch % 2 == 0 ? 1 : 20;
        Knocks knocks = Knocks.seeded(knocksRandom);
        NativeFuzz.Hash placements = new NativeFuzz.Hash();
        NativeFuzz.Hash[] hashes = new NativeFuzz.Hash[5];
        for (int i = 0; i < hashes.length; i++) {
            hashes[i] = new NativeFuzz.Hash();
        }
        int[] counts = new int[6];
        BatterState state = BatterState.NEW;
        for (int i = 0; i < BALLS; i++) {
            Player bowler = NativeFuzz.any(side.players().toArray(Player[]::new), random);
            MatchType type = NativeFuzz.TYPES.get(random.nextInt(NativeFuzz.TYPES.size()));
            Category category = NativeFuzz.any(Category.values(), random);
            GroundEffect ground = NativeFuzz.ground(category, random);
            Wind wind = NativeFuzz.wind(random);
            Field field = NativeFuzz.field(side.players().size() - 2, random);
            FieldPlacement placement = FieldPlacement.of(field, side, bowler);
            for (Position position : field.positions()) {
                placements.add(id(placement.players().get(position)));
            }
            boolean set = random.nextBoolean();
            Trajectory trajectory = random.nextBoolean() ? NativeFuzz.trajectory(random) : null;
            Zone towards = random.nextBoolean() ? NativeFuzz.any(Zone.values(), random) : null;
            ShotKind kind = NativeFuzz.any(ShotKind.values(), random);
            InTheField inTheField = InTheField.of(random.nextInt(40), 30, random.nextBoolean())
                    .withYetToBat(random.nextBoolean());
            double errors = inTheField.errors() * often;
            BallResult ball = ball(batting, random);
            ball = fielding.field(ball, side, bowler, set ? FieldEffect.of(field) : FieldEffect.STANDARD, trajectory,
                    towards, kind, ground, inTheField.errors(), wind);
            add(ball, fieldingRandom, hashes[0]);
            counts[0] += ball.wicket() ? 1 : 0;
            counts[1] += ball.missed() != null ? 1 : 0;
            ball = umpiring.umpire(ball, side, type, OverCalculator.homeCaptain(inTheField, batting, ball));
            add(ball, umpiringRandom, hashes[1]);
            counts[2] += ball.appeal() != null ? 1 : 0;
            if (random.nextInt(3) > 0) {
                ball = ball.withShot(shot(field, kind, random));
            }
            ball = fumbling.fumble(ball, side, bowler, random.nextInt(4) > 0 ? placement : null, errors);
            add(ball, fumblingRandom, hashes[2]);
            counts[3] += ball.fumble() != null ? 1 : 0;
            ball = rareLaws.call(ball, bowler, inTheField.yetToBat());
            add(ball, rareRandom, hashes[3]);
            counts[4] += ball.rareCall() != null ? 1 : 0;
            double risk = switch (random.nextInt(3)) {
                case 0 -> 0;
                case 1 -> Knocks.CAREER_RISK;
                default -> random.nextDouble();
            };
            ball = knocks.strike(ball, risk, bowler, random.nextInt(8) == 0);
            hashes[4].add(Knocks.chance(risk, bowler, ball.batter()))
                    .add(StandingUp.stance(bowler, bowler, type).ordinal());
            add(ball, knocksRandom, hashes[4]);
            state = i % 50 == 0 ? state.afterBreak() : state.after(ball);
            hashes[4].add(state.ballsFaced()).add(state.ballsSinceBreak()).add(state.runs());
            counts[5] += ball.retired() != null ? 1 : 0;
        }
        StringBuilder line = new StringBuilder(placements.toString());
        for (NativeFuzz.Hash hash : hashes) {
            line.append(' ').append(hash);
        }
        for (int count : counts) {
            line.append(' ').append(count);
        }
        return line.toString();
    }

    /** A ball as the calculator leaves it. */
    private static BallResult ball(Team batting, SplittableRandom random) {
        Player batter = batting.players().get(random.nextInt(batting.players().size()));
        return switch (random.nextInt(4)) {
            case 0 -> new BallResult(0, true, batter, NativeFuzz.any(WicketType.values(), random));
            case 1 -> {
                int runs = random.nextInt(3);
                yield BallResult.runOut(runs, batter, random.nextBoolean());
            }
            case 2 -> {
                Extra extra = NativeFuzz.any(Extra.values(), random);
                yield new BallResult(1 + random.nextInt(4), false, batter, null, null, extra);
            }
            default -> new BallResult(random.nextInt(7), false, batter, null);
        };
    }

    private static Shot shot(Field field, ShotKind kind, SplittableRandom random) {
        if (random.nextInt(4) == 0) {
            return Shot.NOWHERE;
        }
        int angle = random.nextInt(361) - 180;
        int reach = 1 + random.nextInt(90);
        boolean aerial = random.nextBoolean();
        Position fielder = random.nextBoolean()
                ? field.positions().get(random.nextInt(field.positions().size())) : null;
        return new Shot(angle, reach, aerial, fielder, kind);
    }

    static void add(BallResult ball, SplittableRandom generator, NativeFuzz.Hash hash) {
        ball(ball, hash);
        hash.add(generator.nextLong());
    }

    /** Every field of a ball, players by the number in their name, and whatever it hasn't got as -1. */
    static void ball(BallResult ball, NativeFuzz.Hash hash) {
        hash.add(ball.runs()).add(ball.wicket() ? 1 : 0).add(id(ball.batter())).add(ordinal(ball.wicketType()))
                .add(id(ball.fielder())).add(ordinal(ball.extra())).add(id(ball.nonStriker()))
                .add(ball.nonStrikerOut() ? 1 : 0);
        if (ball.missed() != null) {
            hash.add(ordinal(ball.missed().type())).add(id(ball.missed().fielder()));
        }
        Appeal appeal = ball.appeal();
        if (appeal != null) {
            hash.add(ordinal(appeal.type())).add(id(appeal.fielder())).add(appeal.givenOut() ? 1 : 0)
                    .add(appeal.out() ? 1 : 0).add(appeal.doubt()).add(ordinal(appeal.status()));
        }
        Trajectory trajectory = ball.trajectory();
        if (trajectory != null) {
            hash.add(ordinal(trajectory.angle())).add(trajectory.target().fromStumpsM())
                    .add(trajectory.target().lineCm()).add(trajectory.landed().fromStumpsM())
                    .add(trajectory.landed().lineCm()).add(trajectory.swingCm()).add(trajectory.deviationCm())
                    .add(ordinal(trajectory.bounce())).add(ordinal(trajectory.variation().kind()))
                    .add(trajectory.variation().picked() ? 1 : 0);
        }
        Shot shot = ball.shot();
        if (shot != null) {
            hash.add(shot.angle()).add(shot.reach()).add(shot.aerial() ? 1 : 0).add(ordinal(shot.fielder()))
                    .add(ordinal(shot.kind()));
        }
        if (ball.retired() != null) {
            hash.add(ordinal(ball.retired().injury())).add(id(ball.retired().replacement()));
        }
        if (ball.fumble() != null) {
            hash.add(ordinal(ball.fumble().kind())).add(id(ball.fumble().fielder())).add(ball.fumble().runs());
        }
        hash.add(ordinal(ball.rareCall()));
    }

    static int id(Player player) {
        return player == null ? -1 : Integer.parseInt(player.name().substring("Player ".length()));
    }

    private static int ordinal(Enum<?> value) {
        return value == null ? -1 : value.ordinal();
    }
}
