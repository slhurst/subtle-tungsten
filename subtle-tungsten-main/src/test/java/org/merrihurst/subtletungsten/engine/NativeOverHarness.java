package org.merrihurst.subtletungsten.engine;

import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.engine.OverCalculator.Conditions;
import org.merrihurst.subtletungsten.engine.OverCalculator.OnWicket;
import org.merrihurst.subtletungsten.engine.OverCalculator.Result;
import org.merrihurst.subtletungsten.engine.OverCalculator.Reviews;
import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.ball.BallWear;
import org.merrihurst.subtletungsten.engine.ball.FieldEffect;
import org.merrihurst.subtletungsten.engine.mind.Captaincy;
import org.merrihurst.subtletungsten.engine.mind.MatchMinds;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Dismissals;
import org.merrihurst.subtletungsten.model.HeadToHead;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.SplittableRandom;
import java.util.stream.Stream;

/**
 * Writes the overs this engine bowls in made-up innings under made-up conditions, for the Rust port's
 * {@code full::over} to check itself against ({@code subtle-tungsten-native/tests/full_over.rs}). Run it with the
 * directory to write to, which is {@code subtle-tungsten-native/tests/golden/full}.
 */
public final class NativeOverHarness {

    static final int BATCHES = 5000;
    static final int SPELLS = 10;

    private NativeOverHarness() {
    }

    public static void main(String[] args) throws IOException {
        StringBuilder out = new StringBuilder("# For each innings: hashes of the overs bowled and of the next number"
                + " of each generator, then how many overs finished and stopped, and balls bowled, wickets fell and"
                + " appeals were reviewed\n");
        for (int batch = 0; batch < BATCHES; batch++) {
            out.append(batch(batch)).append('\n');
        }
        Files.writeString(Files.createDirectories(Path.of(args[0])).resolve("overs.txt"), out);
    }

    private static String batch(int batch) {
        SplittableRandom random = new SplittableRandom(batch);
        Team batting = NativeFuzz.team(0, random);
        Team bowling = NativeFuzz.team(batting.players().size(), random);
        MatchType type = NativeFuzz.TYPES.get(random.nextInt(NativeFuzz.TYPES.size()));
        NativeFuzz.Situation situation = NativeFuzz.innings(batting, bowling, type, random);
        Innings innings = situation.innings();
        SplittableRandom[] generators = new SplittableRandom[9];
        for (int i = 0; i < generators.length; i++) {
            generators[i] = random.split();
        }
        OverCalculator calculator = new OverCalculator(new AttributeBasedBallCalculator(batch),
                Fielding.seeded(generators[0]), Umpiring.seeded(generators[1]), Delivering.seeded(generators[2]),
                Strokeplay.seeded(generators[3]), Knocks.seeded(generators[4]), Fumbling.seeded(generators[5]),
                Variations.seeded(generators[6]), Improvising.seeded(generators[7]),
                RareLaws.seeded(generators[8], batch % 2 == 0 ? 1 : 100));
        OptionalLong home = switch (random.nextInt(3)) {
            case 0 -> OptionalLong.empty();
            case 1 -> OptionalLong.of(batting.id());
            default -> OptionalLong.of(bowling.id());
        };
        List<Player> everybody = Stream.concat(batting.players().stream(), bowling.players().stream()).toList();
        Map<String, Double> nerves = new HashMap<>();
        Map<String, Double> confidence = new HashMap<>();
        for (Player player : everybody) {
            if (random.nextInt(3) == 0) {
                nerves.put(player.name(), random.nextDouble() * 0.2);
            }
            if (random.nextInt(3) == 0) {
                confidence.put(player.name(), random.nextDouble() * 2 - 1);
            }
        }
        HeadToHead history = history(batting, bowling, random);
        RulebookCaptain captain = new RulebookCaptain();
        NativeFuzz.Hash overs = new NativeFuzz.Hash();
        int[] counts = new int[5];
        PartOver start = situation.current();
        for (int i = 0; i < SPELLS && start != null; i++) {
            for (Player player : everybody) {
                innings.setAggression(player, NativeFuzz.any(BattingAggression.values(), random));
            }
            MatchMinds minds = MatchMinds.of(innings, start, Workload.NONE, captain, captain, home, nerves,
                    confidence, history, null);
            Conditions conditions = conditions(innings, start, minds, random);
            Result result = calculator.bowl(start, conditions);
            start = switch (result) {
                case Result.UnderReview _ -> throw new IllegalStateException("The computer always decides");
                case Result.Finished(var over) -> {
                    add(over.ballResults(), over.bowler(), over.nextOverStriker(), over.nextOverNonStriker(), overs,
                            counts);
                    counts[0]++;
                    innings.addOver(over);
                    yield innings.getStatus() == InningsStatus.COMPLETE ? null
                            : PartOver.start(another(bowling, over.bowler(), random), innings.nextStriker(),
                                    innings.nextNonStriker());
                }
                case Result.Stopped(var part) -> {
                    add(part.balls(), part.bowler(), part.striker(), part.nonStriker(), overs, counts);
                    counts[1]++;
                    yield part.awaitingReplacement() != null ? null
                            : part.withNewBatter(innings.yetToBat(part).getFirst());
                }
            };
        }
        NativeFuzz.Hash next = new NativeFuzz.Hash();
        for (int i = 0; i < generators.length; i++) {
            // The port's variations only show theirs as a bowler's whim
            if (i == 6) {
                next.add(generators[i].nextDouble());
            } else {
                next.add(generators[i].nextLong());
            }
        }
        StringBuilder line = new StringBuilder(overs + " " + next);
        for (int count : counts) {
            line.append(' ').append(count);
        }
        return line.toString();
    }

    private static void add(List<BallResult> balls, Player bowler, Player striker, Player nonStriker,
                            NativeFuzz.Hash hash, int[] counts) {
        hash.add(balls.size());
        for (BallResult ball : balls) {
            NativeFieldingHarness.ball(ball, hash);
            counts[2]++;
            counts[3] += ball.wicket() ? 1 : 0;
            counts[4] += ball.appeal() != null && ball.appeal().status().ordinal() > 1 ? 1 : 0;
        }
        hash.add(NativeFieldingHarness.id(bowler)).add(NativeFieldingHarness.id(striker))
                .add(NativeFieldingHarness.id(nonStriker));
    }

    private static Player another(Team bowling, Player last, SplittableRandom random) {
        while (true) {
            Player bowler = bowling.players().get(random.nextInt(bowling.players().size()));
            if (!bowler.equals(last) && !bowler.equals(bowling.wicketkeeper())) {
                return bowler;
            }
        }
    }

    /** Each bowler has something against somebody, so that enough of the balls are to a batter they've got out. */
    private static HeadToHead history(Team batting, Team bowling, SplittableRandom random) {
        Map<String, Map<String, Dismissals>> byBatter = new HashMap<>();
        for (Player bowler : bowling.players()) {
            Player batter = batting.players().get(random.nextInt(batting.players().size()));
            int times = 1 + random.nextInt(4);
            byBatter.computeIfAbsent(batter.name(), _ -> new HashMap<>())
                    .put(bowler.name(), new Dismissals(times, random.nextInt(times + 1)));
        }
        return new HeadToHead(byBatter);
    }

    private static Conditions conditions(Innings innings, PartOver start, MatchMinds minds,
                                         SplittableRandom random) {
        Team bowling = innings.getBowlingTeam();
        MatchType type = innings.getMatchType();
        OptionalInt needed = random.nextInt(3) == 0 ? OptionalInt.of(1 + random.nextInt(12)) : OptionalInt.empty();
        OnWicket onWicket = NativeFuzz.any(OnWicket.values(), random);
        int ballAge = random.nextInt(90);
        End end = NativeFuzz.any(End.values(), random);
        Category category = NativeFuzz.any(Category.values(), random);
        Conditions conditions = Conditions.of(type, innings.yetToBat(start), bowling, needed, onWicket,
                        NativeFuzz.pitch(random), minds)
                .withBallAge(ballAge)
                .withWeather(NativeFuzz.weather(random))
                .withPhase(NativeFuzz.any(InningsPhase.values(), random))
                .withReviews(new Reviews(random.nextInt(3), random.nextInt(3),
                        new Captaincy.Juncture(random.nextBoolean(), random.nextLong())))
                .withCategory(category)
                .withGround(NativeFuzz.ground(category, random))
                .withFreeHits(random.nextBoolean())
                .withKnockRisk(switch (random.nextInt(3)) {
                    case 0 -> 0;
                    case 1 -> Knocks.CAREER_RISK;
                    default -> 0.03;
                });
        // A side short of players only ever plays with a field that's been set for so many
        if (bowling.fielders() < 9 || random.nextInt(4) > 0) {
            conditions = conditions.withField(FieldEffect.of(NativeFuzz.field(bowling.fielders(), random)));
        }
        if (random.nextInt(4) > 0) {
            conditions = conditions.withInTheField(InTheField.of(random.nextInt(40), InTheField.SESSION_OVERS,
                    random.nextBoolean()).withYetToBat(random.nextBoolean()));
        }
        if (random.nextBoolean()) {
            conditions = conditions.withWear(BallWear.of(type, ballAge));
        }
        if (random.nextInt(6) > 0) {
            return conditions.withLandingOn(pitchInPlay(random), end);
        }
        return conditions;
    }

    private static PitchInPlay pitchInPlay(SplittableRandom random) {
        PitchType type = NativeFuzz.any(PitchType.values(), random);
        List<PitchFeature> features = new ArrayList<>();
        List<PitchFeature> learnt = new ArrayList<>();
        int count = random.nextInt(5);
        for (int i = 0; i < count; i++) {
            End end = NativeFuzz.any(End.values(), random);
            PitchSpot centre = new PitchSpot(3 + random.nextDouble() * 6, random.nextDouble() * 60 - 30);
            PitchArea area = new PitchArea(centre, 1 + random.nextDouble() * 3, 10 + random.nextDouble() * 40);
            PitchFeature feature = switch (random.nextInt(3)) {
                case 0 -> new PitchFeature.Crack(end, area);
                case 1 -> new PitchFeature.LowPatch(end, area);
                default -> new PitchFeature.HighSpot(end, area);
            };
            features.add(feature);
            if (random.nextBoolean() && !(feature instanceof PitchFeature.Crack)) {
                learnt.add(feature);
            }
        }
        Footmarks footmarks = NativeFuzz.footmarks(random);
        double progress = random.nextDouble();
        return new PitchInPlay(new PitchSurface(type, features), footmarks, progress, 1 + random.nextInt(5), learnt);
    }
}
