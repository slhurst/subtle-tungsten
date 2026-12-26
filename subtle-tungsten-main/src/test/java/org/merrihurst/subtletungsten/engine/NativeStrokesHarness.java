package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.engine.ball.Delivery;
import org.merrihurst.subtletungsten.engine.ball.GroundEffect;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldReading;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchWear;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.merrihurst.career.model.Category;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Writes where this engine's batters hit the ball, and how the balls of an innings wear a pitch, for the Rust port to
 * check itself against ({@code subtle-tungsten-native/tests/full_bowling.rs}), as {@link NativePitchAndBowlingHarness}
 * does and with the same argument.
 */
public final class NativeStrokesHarness {
    /** How many are in the side, whose players are followed by the batter. */
    private static final int SIDE = 11;

    private NativeStrokesHarness() {
    }

    public static void main(String[] args) throws IOException {
        Path directory = Files.createDirectories(Path.of(args[0]));
        NativePitchAndBowlingHarness.write(directory, "strokes_shots.txt", 2000, NativeStrokesHarness::shots);
        NativePitchAndBowlingHarness.write(directory, "surface_wear.txt", 300, NativeStrokesHarness::wear);
    }

    private static List<Player> players(SplittableRandom random) {
        List<Player> players = new ArrayList<>();
        for (int i = 0; i <= SIDE; i++) {
            Player player = NativePitchAndBowlingHarness.player(random, "P" + i);
            players.add(new Player(player.name(), player.battingAttributes(), player.bowlingAttributes(), i == 5,
                    player.form()));
        }
        return players;
    }

    private static Team side(List<Player> players, Player keeper) {
        return new Team(players.subList(0, SIDE), "Side", 1, keeper, null);
    }

    private static <T> T pick(SplittableRandom random, T[] from) {
        return from[random.nextInt(from.length)];
    }

    private static String shots(int seed) {
        SplittableRandom random = new SplittableRandom(seed);
        List<Player> players = players(random);
        Player batter = players.get(SIDE);
        Player bowler = players.get(random.nextInt(4));
        Player keeper = random.nextInt(8) == 0 ? null : players.get(5);
        MatchType type = random.nextInt(8) == 0 ? MatchType.SUPER_OVER
                : NativePitchAndBowlingHarness.TYPES.get(random.nextInt(6));
        InningsPhase phase = type.isMultiDay() ? InningsPhase.NONE : InningsPhase.values()[random.nextInt(3)];
        Field field = NativePitchAndBowlingHarness.field(random, phase, bowler.bowlingAttributes().style());
        FieldPlacement placement = FieldPlacement.of(field, side(players, keeper), bowler);
        PitchSpot landed = new PitchSpot(random.nextDouble() * 12 - 0.5, random.nextDouble() * 120 - 60);
        Trajectory trajectory = new Trajectory(Angle.OVER_THE_WICKET, landed, landed, 0, 0, Bounce.TRUE);
        Category category = Category.values()[random.nextInt(2)];
        int mph = random.nextInt(3) == 0 ? 0 : random.nextInt(29);
        Wind wind = new Wind(mph, random.nextInt(360));
        BattingAggression aggression = pick(random, BattingAggression.values());
        Delivery delivery = Delivery.of(bowler, batter, type).withPhase(phase).withCategory(category)
                .withAggression(aggression).withReading(pick(random, FieldReading.values()))
                .withWeather(Weather.NEUTRAL.withWind(wind))
                .withGround(new GroundEffect(Boundary.REFERENCE, pick(random, End.values())));

        SplittableRandom strokes = random.split();
        Strokeplay strokeplay = Strokeplay.seeded(strokes);
        StringBuilder out = new StringBuilder();
        Zone towards = strokeplay.aim(trajectory, field, delivery);
        out.append(towards.ordinal()).append(' ');
        SplittableRandom improvising = random.split();
        List<UnorthodoxShots.Option> options = UnorthodoxShots.options(new UnorthodoxShots.Ball(trajectory,
                        bowler.bowlingAttributes(), category, field, type, phase, random.nextInt(8) == 0),
                batter.battingAttributes(), aggression, random.nextInt(20));
        for (UnorthodoxShots.Option option : options) {
            out.append(option.shot().ordinal()).append(option.towards().ordinal()).append(' ')
                    .append(NativePitchAndBowlingHarness.hex(option.chance()));
        }
        UnorthodoxShots.Option chosen = Improvising.seeded(improvising).choose(options);
        out.append(chosen == null ? "-" : options.indexOf(chosen)).append(' ');
        for (int i = 0; i < 4; i++) {
            Shot shot = strokeplay.place(ball(random, players), pick(random, Zone.values()),
                    pick(random, ShotKind.values()), placement, bowler, keeper);
            out.append(shot.angle()).append(',').append(shot.reach()).append(',').append(shot.aerial() ? 1 : 0)
                    .append(',').append(shot.fielder() == null ? "-" : shot.fielder().ordinal()).append(',')
                    .append(shot.kind().ordinal()).append(' ');
        }
        return out.toString() + strokes.nextLong() + " " + improvising.nextLong();
    }

    private static BallResult ball(SplittableRandom random, List<Player> players) {
        Player batter = players.get(SIDE);
        // Now and then it's nobody in the side, whom the field has no place for
        Player fielder = players.get(random.nextInt(SIDE + 1));
        int runs = random.nextInt(7);
        return switch (random.nextInt(16)) {
            case 0 -> new BallResult(0, true, batter, WicketType.CAUGHT, fielder, null);
            case 1 -> new BallResult(runs % 3, true, batter, WicketType.RUN_OUT, fielder, null);
            case 2 -> new BallResult(0, true, batter, WicketType.BOWLED);
            case 3 -> BallResult.missedChance(batter, new MissedChance(WicketType.CAUGHT, fielder));
            case 4 -> BallResult.missedChance(batter, new MissedChance(WicketType.STUMPED, fielder));
            case 5 -> new BallResult(0, false, batter, null)
                    .withAppeal(Appeal.pending(WicketType.LBW, null, false, true, 10));
            case 6 -> BallResult.extra(Extra.WIDE, 1 + runs % 5, batter);
            case 7 -> BallResult.extra(Extra.BYE, 1 + runs % 4, batter);
            case 8 -> BallResult.extra(Extra.LEG_BYE, 1 + runs % 4, batter);
            case 9 -> BallResult.extra(Extra.NO_BALL, 1 + runs, batter);
            default -> new BallResult(runs, false, batter, null);
        };
    }

    /** The rough and the patches learnt as each innings of a match ends, with a part-over left in some of them. */
    private static String wear(int seed) {
        SplittableRandom random = new SplittableRandom(seed);
        List<Player> players = players(random);
        Team side = side(players, players.get(5));
        PitchSurface surface = PitchPreparation.draw(random.split());
        List<Innings> inningses = new ArrayList<>();
        StringBuilder out = new StringBuilder();
        for (int n = 1 + random.nextInt(4); n > 0; n--) {
            Innings innings = new Innings(side, side, _ -> false, MatchType.TEST);
            inningses.add(innings);
            for (int over = random.nextInt(40); over > 0; over--) {
                innings.addOver(new Over(players.get(random.nextInt(SIDE)), balls(random, players, surface, 6),
                        players.get(0), players.get(1)));
            }
            if (random.nextBoolean()) {
                innings.setPartOver(new PartOver(players.get(random.nextInt(SIDE)),
                        balls(random, players, surface, 1 + random.nextInt(5)), players.get(0), players.get(1)));
            }
            for (Footmarks.Rough rough : PitchWear.footmarks(inningses).patches()) {
                out.append(NativePitchAndBowlingHarness.hex(rough.depth()));
            }
            for (PitchFeature patch : PitchWear.learntPatches(surface, inningses)) {
                out.append(surface.features().indexOf(patch));
            }
            out.append("; ");
        }
        return out.toString();
    }

    private static ImmutableList<BallResult> balls(SplittableRandom random, List<Player> players,
                                                   PitchSurface surface, int count) {
        ImmutableList.Builder<BallResult> balls = ImmutableList.builder();
        for (int i = 0; i < count; i++) {
            BallResult dot = new BallResult(0, false, players.get(SIDE), null);
            if (random.nextInt(8) == 0) {
                balls.add(dot);
                continue;
            }
            PitchSpot spot = new PitchSpot(random.nextDouble() * 10, random.nextDouble() * 60 - 30);
            if (!surface.features().isEmpty() && random.nextInt(8) == 0) {
                PitchArea area = surface.features().get(random.nextInt(surface.features().size())).area();
                spot = area.centre();
            }
            balls.add(dot.withTrajectory(new Trajectory(pick(random, Angle.values()), spot, spot, 0, 0,
                    random.nextInt(4) == 0 ? pick(random, Bounce.values()) : Bounce.TRUE)));
        }
        return balls.build();
    }
}
