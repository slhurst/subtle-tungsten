package org.merrihurst.subtletungsten.engine.chance;

import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.engine.NativeEnums;
import org.merrihurst.subtletungsten.engine.NativeLibrary;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.engine.ball.NativeRow;
import org.merrihurst.subtletungsten.engine.mind.Captaincy;
import org.merrihurst.subtletungsten.engine.mind.PlayerMind;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchFitness;
import org.merrihurst.subtletungsten.model.MatchResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.players.BattingPreference;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Finds the chances {@link WinSimulator} does, with the Rust port of the engine playing the matches out
 * ({@code playout.rs}). Its matches aren't this engine's ball for ball: they're the neutral simulator's cricket, with the
 * match's own pitch, weather, ground and captains, its balls landing somewhere, and factors that make up the difference
 * on average. So its chances are near the Java's (within about three points) rather than equal to them.
 * <p>
 * The positions that playout has no rules for are played out by the port's whole engine instead ({@code full/chances.rs}), ball
 * for ball as {@link WinSimulator} plays them, so as many runs give the very same chances ({@code NativePositions}
 * compares them). It takes longer, which is why it doesn't play them all.
 * <p>
 * The app's win chances come from it when {@code subtletungsten.native-library} is the library's path. {@code NativeWinChanceComparison} sets the two
 * against each other.
 */
@Component
@ConditionalOnProperty("subtletungsten.native-library")
public final class NativeWinSimulator {

    private static final List<MatchType> FORMATS = List.of(MatchType.TEST, MatchType.FOUR_DAY, MatchType.FIFTY_OVER,
            MatchType.TWENTY_OVER, MatchType.T10, MatchType.HUNDRED);
    /**
     * How many of its matches it plays for each of the Java's. It's so much faster that it still takes a fraction of the
     * time, and with less luck in its chances they're as good as the Java's for all that its cricket is only nearly the
     * same.
     */
    static final int RUNS_FOR_EACH = 5;
    /**
     * As {@link #RUNS_FOR_EACH}, of the matches the port's whole engine plays, which plays one about three times as
     * fast as the Java, or twice for a super over. So a chart takes no longer than the Java's, and has less luck in it.
     */
    static final int EXACT_RUNS_FOR_EACH = 2;

    private static final Logger LOG = LoggerFactory.getLogger(NativeWinSimulator.class);
    private static final int NOBODY = -1;
    private static final int TALLY = 6;
    /**
     * The port's {@code MOST_FEATURES}, and what it and {@link Footmarks} take a patch of rough half worn to be and
     * {@code PitchWear} a patch noticed.
     */
    private static final int MOST_FEATURES = 12;
    private static final double WEAR_AT_HALF_DEPTH = 900;
    private static final int BALLS_TO_LEARN_A_PATCH = 2;

    private final MethodHandle chances;
    private final MethodHandle exactChances;
    private final int positionFields;

    /**
     * What came of the matches played out, and how much cricket it took.
     */
    public record Tally(long won, long drawn, long lost, long runs, long wickets, long balls) {
        Chance chance() {
            double played = won + drawn + lost;
            return new Chance(won / played, drawn / played, lost / played);
        }
    }

    @Autowired
    public NativeWinSimulator(@Value("${subtletungsten.native-library}") String library) {
        this(Path.of(library));
        LOG.info("Win chances are worked out by the native library {}", library);
    }

    public NativeWinSimulator(Path library) {
        NativeLibrary port = new NativeLibrary(library);
        chances = port.function("st_chances", FunctionDescriptor.of(ValueLayout.JAVA_LONG,
                ValueLayout.ADDRESS, ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.JAVA_LONG,
                ValueLayout.JAVA_LONG, ValueLayout.JAVA_LONG, ValueLayout.ADDRESS));
        exactChances = port.function("st_exact_chances", FunctionDescriptor.of(ValueLayout.JAVA_LONG,
                ValueLayout.ADDRESS, ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.JAVA_LONG,
                ValueLayout.JAVA_LONG, ValueLayout.JAVA_LONG, ValueLayout.ADDRESS));
        NativeEnums.check(port);
        try {
            positionFields = Math.toIntExact((long) port.function("st_position_fields",
                    FunctionDescriptor.of(ValueLayout.JAVA_LONG)).invokeExact());
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException("The native library couldn't be called: " + library, e);
        }
    }

    /**
     * @return whether the port's approximate playout can play a match on from where it stands. It can't when the match has something it has no
     * rules for: floodlights, a super over, somebody hurt, a side short of players, a review to be decided, or a second
     * innings that rain in the first has left a different length. Nor does it play the women's game, as its factors
     * have only been measured against the men's. Those go to the port's whole engine.
     */
    static boolean plays(Match match) {
        if (match.inningses().isEmpty() || match.isSuperOver() || match.dayNight() || match.category() != Category.MEN
                || pitch(match).size() > MOST_FEATURES || !FORMATS.contains(match.type())
                || !match.injured().isEmpty()) {
            return false;
        }
        Innings latest = match.getLatestInnings();
        if (latest.getBattingTeam().players().size() != Team.FULL
                || latest.getBowlingTeam().players().size() != Team.FULL || !latest.getReplaced().isEmpty()
                || latest.getPartOver() != null && latest.getPartOver().awaitingReview()) {
            return false;
        }
        return match.type().isMultiDay() || match.inningses().size() > 1
                || latest.getStatus() == InningsStatus.COMPLETE
                || match.maxOversForNextInnings() == match.oversPerInnings();
    }

    /**
     * As {@link WinSimulator#chance}, which it leaves only what the port can't be given, or fails to play, to.
     *
     * @param runs how many times the Java would play it out, which the port does {@value #RUNS_FOR_EACH} times over, or
     *             {@value #EXACT_RUNS_FOR_EACH} with its whole engine
     */
    public Chance chance(Match match, int innings, int balls, int runs) {
        Match from = WinSimulator.at(match, innings, balls);
        if (from.isComplete()) {
            MatchResult result = from.result();
            boolean won = match.playerTeam().equals(result.winner());
            boolean lost = match.opposingTeam().equals(result.winner());
            return new Chance(won ? 1 : 0, won || lost ? 0 : 1, lost ? 1 : 0);
        }
        int threads = Math.max(1, Runtime.getRuntime().availableProcessors() - 1);
        if (plays(from)) {
            try {
                return playOut(from, runs * RUNS_FOR_EACH, threads, null).chance();
            } catch (RuntimeException e) {
                LOG.warn("The native playout couldn't find the chances in match {}, so a whole engine will", match.id(), e);
            }
        }
        if (NativePosition.crosses(from)) {
            try {
                return playOutExactly(from, runs * EXACT_RUNS_FOR_EACH, threads).chance();
            } catch (RuntimeException e) {
                LOG.warn("The native engine couldn't find the chances in match {}, so the Java one will", match.id(), e);
            }
        }
        return WinSimulator.chance(match, innings, balls, runs);
    }

    /**
     * @param from    a match {@link #plays} is true of, which isn't over
     * @param factors the wicket, scoring, boundary and six factors to play with, or {@code null} for the port's own
     */
    Tally playOut(Match from, int runs, int threads, double[] factors) {
        if (!plays(from)) {
            throw new IllegalArgumentException("The native engine has no rules for match " + from.id());
        }
        try (Arena arena = Arena.ofConfined()) {
            List<Long> balls = balls(from.getLatestInnings());
            int count = positionFields + balls.size();
            MemorySegment fields = arena.allocate(ValueLayout.JAVA_DOUBLE, count);
            NativeRow row = new NativeRow(fields);
            write(from, row);
            if (row.size() != positionFields) {
                throw new IllegalStateException("A position is " + row.size() + " numbers and the port reads "
                        + positionFields + ": build it again from this branch");
            }
            balls.forEach(row::put);
            MemorySegment tally = arena.allocate(ValueLayout.JAVA_LONG, TALLY);
            MemorySegment tuned = factors == null ? MemorySegment.NULL
                    : arena.allocateFrom(ValueLayout.JAVA_DOUBLE, factors);
            long failed = (long) chances.invokeExact(fields, (long) count, tuned, from.id(), (long) runs,
                    (long) threads, tally);
            return tally(from, failed, tally);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException("The native engine couldn't be called", e);
        }
    }

    private static Tally tally(Match from, long failed, MemorySegment tally) {
        if (failed != 0) {
            throw new IllegalStateException("The native engine couldn't play match " + from.id() + " out");
        }
        long[] found = tally.toArray(ValueLayout.JAVA_LONG);
        return new Tally(found[0], found[1], found[2], found[3], found[4], found[5]);
    }

    /**
     * Has the port's whole engine play a match out, drawing what {@link WinSimulator} draws, so that as many runs give
     * the very chances it gives.
     *
     * @param from a match that {@linkplain NativePosition#crosses crosses}, which isn't over
     */
    Tally playOutExactly(Match from, int runs, int threads) {
        NativePosition position = NativePosition.of(from);
        double[] players = position.players();
        long[] row = position.row();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment tally = arena.allocate(ValueLayout.JAVA_LONG, TALLY);
            long failed = (long) exactChances.invokeExact(arena.allocateFrom(ValueLayout.JAVA_DOUBLE, players),
                    (long) players.length, arena.allocateFrom(ValueLayout.JAVA_LONG, row), (long) row.length,
                    (long) runs, (long) threads, tally);
            return tally(from, failed, tally);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException("The native engine couldn't be called", e);
        }
    }

    private static void write(Match match, NativeRow row) {
        MatchType type = match.type();
        Innings latest = match.getLatestInnings();
        boolean complete = latest.getStatus() == InningsStatus.COMPLETE;
        boolean first = match.inningses().size() == 1;
        Team us = match.asItStands(match.playerTeam());
        Team them = match.asItStands(match.opposingTeam());
        Match before = match.beforeLatestInnings();
        Weather now = match.weatherNow();
        PitchType pitch = match.surface().type();

        row.put(FORMATS.indexOf(type));
        row.put(match.category());
        row.put(type.getFollowOnLead());
        // Over two days a pitch goes all the way from fresh to worn
        row.put(pitch.at(0, 2));
        row.put(pitch.at(1, 2));
        row.put(switch (pitch) {
            case BALANCED -> 0;
            case GREEN_SEAMER -> 1;
            case DUSTBOWL -> 2;
            case ROAD -> 3;
        });
        write(match, pitch(match), row);
        row.put(now.wind().mph());
        row.put(now.wind().towards());
        row.put(switch (now.sky()) {
            case CLEAR -> 0;
            case CLOUDY -> 1;
            case OVERCAST -> 2;
        });
        row.put(now.dew());
        row.put(now.dew() || match.weather().dew() && !type.isMultiDay());
        row.put(type.isMultiDay()
                ? RainForecast.expectedLoss(now.sky(), type.getOversPerDay(), match.weather().badLight()) : 0);
        row.put(match.ground().homeTeamId().isEmpty() ? NOBODY
                : match.ground().homeTeamId().getAsLong() == us.id() ? 0 : 1);
        row.put(match.ground(), match.category());

        row.put(match.oversElapsed());
        row.put(match.inningses().size());
        row.put(before.runsFor(us));
        row.put(before.runsFor(them));
        row.put(latest.getBattingTeam().equals(us) ? 0 : 1);
        row.put(complete);
        row.put(latest.getRuns());
        row.put(latest.getOvers().size());
        // Not the innings' own most, which isn't cut for rain until the over being bowled is finished
        row.put(match.oversAvailableToLatestInnings());
        row.put(latest.getRunsToWin() == null ? NOBODY : latest.getRunsToWin());
        row.put(type.isMultiDay() ? 0 : match.maxOversForNextInnings());
        row.put(!type.isMultiDay() && first && complete ? match.target() : NOBODY);
        PartOver part = latest.getPartOver();
        for (Appeal.Side side : List.of(Appeal.Side.BATTING, Appeal.Side.BOWLING)) {
            row.put(type.reviewsPerInnings() - latest.reviewsLeft(side));
        }
        List<Player> batting = latest.getBattingTeam().players();
        row.put(complete ? NOBODY : batting.indexOf(part == null ? latest.nextStriker() : part.striker()));
        row.put(complete ? NOBODY : batting.indexOf(part == null ? latest.nextNonStriker() : part.nonStriker()));
        write(us, tiredness(match, us, them), match.fitness(), row);
        write(them, tiredness(match, them, us), match.fitness(), row);
    }

    private static List<PitchFeature> pitch(Match match) {
        return match.surface().features();
    }

    /**
     * What the match's balls have done to the pitch, then its cracks and patches and which of them have been noticed.
     */
    private static void write(Match match, List<PitchFeature> features, NativeRow row) {
        double[] wear = new double[4];
        for (Footmarks.Rough rough : match.footmarks().patches()) {
            // The port adds each ball's wear to this, so it's undone from the depth it came to
            wear[rough.end().ordinal() * 2 + (rough.centre().lineCm() < 0 ? 0 : 1)] =
                    WEAR_AT_HALF_DEPTH * rough.depth() / (1 - rough.depth());
        }
        for (double worn : wear) {
            row.put(worn);
        }
        List<PitchFeature> learnt = match.learntPatches();
        row.put(features.size());
        for (int i = 0; i < MOST_FEATURES; i++) {
            if (i >= features.size()) {
                for (int nothing = 0; nothing < 7; nothing++) {
                    row.put(0);
                }
                continue;
            }
            PitchFeature feature = features.get(i);
            row.put(switch (feature) {
                case PitchFeature.Crack _ -> 0;
                case PitchFeature.LowPatch _ -> 1;
                case PitchFeature.HighSpot _ -> 2;
            });
            row.put(feature.end().ordinal());
            row.put(feature.area().centre().fromStumpsM());
            row.put(feature.area().centre().lineCm());
            row.put(feature.area().lengthM());
            row.put(feature.area().widthCm());
            row.put(learnt.contains(feature) ? BALLS_TO_LEARN_A_PATCH : 0);
        }
    }

    /**
     * How tired each of a side is, whether or not they're the side bowling.
     */
    private static Map<Player, Workload.Tiredness> tiredness(Match match, Team side, Team other) {
        Innings latest = match.getLatestInnings();
        boolean complete = latest.getStatus() == InningsStatus.COMPLETE;
        Match bowling = complete ? match : match.beforeLatestInnings();
        return Workload.of(bowling.withInnings(new Innings(side, other, _ -> false, match.type())))
                .tiredness(side.players(), complete ? List.of() : latest.getOvers());
    }

    private static void write(Team side, Map<Player, Workload.Tiredness> tiredness, MatchFitness fitness,
                              NativeRow row) {
        for (Player player : side.players()) {
            row.put(player.battingAttributes());
            row.put(player.bowlingAttributes());
            FieldingAttributes fielding = player.fielding();
            row.put(fielding.fielding());
            row.put(fielding.keeping());
            row.put(fielding.speed());
            row.put(fielding.closeCatching());
            row.put(fielding.throwing());
            row.put(player.form());
            row.put(player.equals(side.wicketkeeper()));
            BattingPreference preference = player.preference();
            row.put(preference.none() ? NOBODY : switch (preference.role()) {
                case OPENER -> 0;
                case TOP_ORDER -> 1;
                case MIDDLE_ORDER -> 2;
                case LOWER_ORDER -> 3;
            });
            row.put(preference.strength());
            row.put(tiredness.get(player).spell());
            row.put(tiredness.get(player).workload());
            double lift = Captaincy.lift(side, player);
            double nerves = fitness.nerves().getOrDefault(player.name(), 0.0);
            row.put(lift);
            row.put(lift - PlayerMind.nervousBowling(player, nerves));
            row.put(nerves);
            row.put(fitness.confidence().getOrDefault(player.name(), 0.0));
            row.put(player.bowlingAttributes().variation());
        }
    }

    private static List<Long> balls(Innings innings) {
        List<Long> balls = new ArrayList<>();
        if (innings.getStatus() == InningsStatus.COMPLETE) {
            return balls;
        }
        List<Over> overs = innings.getOvers();
        for (int i = 0; i < overs.size(); i++) {
            write(innings, i, overs.get(i).bowler(), overs.get(i).ballResults(), balls);
        }
        PartOver part = innings.getPartOver();
        if (part != null) {
            write(innings, overs.size(), part.bowler(), part.balls(), balls);
        }
        return balls;
    }

    /**
     * Each ball as a number that a few bits of are for each part of it, as {@code ffi.rs} takes it to pieces.
     */
    private static void write(Innings innings, int over, Player bowler, List<BallResult> bowled, List<Long> balls) {
        List<Player> batting = innings.getBattingTeam().players();
        for (BallResult ball : bowled) {
            long packed = over;
            packed = packed << 4 | place(innings.getBowlingTeam().players(), bowler);
            packed = packed << 4 | place(batting, ball.nonStriker());
            packed = packed << 4 | place(batting, ball.batter());
            packed = packed << 1 | (ball.nonStrikerOut() ? 1 : 0);
            packed = packed << 3 | NativeRow.place(ball.extra());
            packed = packed << 4 | NativeRow.place(ball.wicket() ? ball.wicketType() : null);
            balls.add(packed << 6 | ball.runs());
        }
    }

    private static int place(List<Player> side, Player player) {
        int place = side.indexOf(player);
        if (place < 0) {
            throw new IllegalArgumentException(player + " isn't in the side");
        }
        return place;
    }
}
