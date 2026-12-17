package org.merrihurst.subtletungsten.engine.mind;

import org.merrihurst.subtletungsten.engine.ball.Pressure;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.CaptaincyAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.List;
import java.util.SplittableRandom;

/**
 * What the player who captains a side brings to it (see {@code docs/captaincy.md}). A side with nobody named as
 * captain gets none of it, so plays and decides exactly as every side did before captains were:
 * <ul>
 *     <li>Their management lifts the rest of the side, or lowers it (see {@link #lift}).</li>
 *     <li>Their composure, how well they handle pressure, decides whether they carry the job, playing above or below
 *     themselves, and how steady their calls are at a critical moment.</li>
 *     <li>Their tactics decide how often they make the right call. The engine's rules of thumb are the right call,
 *     which a captain of the best tactics always makes, and anyone else now and then misses (see
 *     {@link #lapses}).</li>
 * </ul>
 * The computer's captain misses more on an easy game, and on a hard one none at all, whatever their tactics (see
 * {@code Difficulty} and {@link RulebookCaptain#at}).
 * <p>
 * Nothing here draws from any match's generators. Whether a captain misses a call comes from a generator seeded from
 * the innings as it stands and the call, so asking again about the same innings gives the same answer, as a
 * {@link Captain} must.
 */
public final class Captaincy {

    /**
     * The rating points a captain of the best management lifts each of the rest of their side by, and one of the
     * worst lowers them by: about 4% on the odds, less than a typical day's form (see {@code Form}), as it's spread
     * over ten players and the whole match.
     */
    static final double MANAGEMENT_POINTS = 3;

    /**
     * The rating points a captain whose composure is {@link #COMPOSURE_POINTS} above their batting plays above
     * themselves, carrying the job, and one as far below plays below themselves, weighed down by it.
     */
    static final double BURDEN_POINTS = 4;

    /**
     * How far a captain's composure must be from their overall batting rating to carry the job, or be weighed down by
     * it, as fully as they can: as for a batter's calm under pressure ({@code Temperament.calm}), beyond the widest gap a
     * career's players are given, so none is at either end.
     */
    static final int COMPOSURE_POINTS = 20;

    /**
     * The share of calls a captain with no tactical sense at all misses. It falls evenly to none for the best, so an
     * average captain misses one in eight.
     */
    static final double MOST_LAPSES = 0.25;

    /**
     * The share of calls the computer's captain misses on an easy game, over and above any its captain would miss
     * anyway.
     */
    static final double EASY_LAPSES = 0.4;

    /** Sets the draws of an easy game's lapses apart from a captain's own. */
    private static final long EASY_SALT = 0x6A09E667F3BCC909L;

    /**
     * How many of the last overs of a limited-overs chase make a close one critical.
     */
    static final int CLOSING_OVERS = 6;

    /**
     * The most runs a ball a close chase can want and still be in doubt.
     */
    static final int RUNS_A_BALL_IN_DOUBT = 2;


    /**
     * The fewest wickets down at which a close chase in a multi-day match is critical, with the tail to come.
     */
    static final int TAIL_EXPOSED = 7;

    /**
     * The calls a captain makes, each of which they can miss on its own.
     */
    public enum Call {
        // New calls go on the end, as each one's place seeds whether it's missed
        BOWLER, BATTING, FIELD, TOSS, REVIEW, DECLARATION, NEW_BALL
    }

    /**
     * Where an innings stood when an over, or the rest of one, began: enough for a call made part way through it,
     * where the innings itself isn't to hand, as whether to review isn't (see {@code OverCalculator}).
     *
     * @param critical  whether it was a critical moment (see {@link #critical})
     * @param situation what the calls are made on (see {@link #situation}), counting the balls of the over bowled by
     *                  then
     */
    public record Juncture(boolean critical, long situation) {
        /**
         * For a test that bowls an over with no innings to seed it from, and no captain to miss a call.
         */
        public static final Juncture NONE = new Juncture(false, 0);

        /**
         * @return where the innings stands once the balls have been bowled as well, as {@link #situation} would have
         * it with them in the over in progress. It stays as critical as it was, as a captain's nerve is judged
         * between overs
         */
        public Juncture after(List<BallResult> balls) {
            long seed = situation;
            for (BallResult ball : balls) {
                seed = withBall(seed, ball);
            }
            return new Juncture(critical, seed);
        }
    }

    private Captaincy() {
    }

    /**
     * @return the rating points {@code player} plays above themselves for their side's captain, or below if negative:
     * the captain's management for the rest of the side, and for the captain themselves how well they carry the job.
     * 0 in a side with no captain, which changes nothing
     */
    public static double lift(Team side, Player player) {
        // Management is out of 100 and its average half that, so this is never more than MANAGEMENT_POINTS either way
        Player captain = side.captain();
        if (captain == null) {
            return 0;
        }
        if (captain.equals(player)) {
            return Math.clamp(composureGap(captain) / (double) COMPOSURE_POINTS, -1, 1) * BURDEN_POINTS;
        }
        return (captain.captaincy().management() - CaptaincyAttributes.AVERAGE_RATING)
                / (double) CaptaincyAttributes.AVERAGE_RATING * MANAGEMENT_POINTS;
    }

    /**
     * @return the chance that the captain misses a call: from their tactics, and at a critical moment as much again
     * for one easily rattled, or none at all for the steadiest
     */
    public static double lapseChance(Player captain, boolean critical) {
        double chance = MOST_LAPSES * (100 - captain.captaincy().tactics()) / 100.0;
        return critical ? chance * calm(captain) : chance;
    }

    /**
     * @param side      the side whose captain makes the call
     * @param critical  whether it's a critical moment (see {@link #critical})
     * @param situation what the call is made on, which seeds whether it's missed, so that the same situation always
     *                  gives the same answer (see {@link #situation})
     * @return whether the side's captain misses the call: never in a side with no captain
     */
    public static boolean lapses(Team side, Call call, boolean critical, long situation) {
        Player captain = side.captain();
        if (captain == null) {
            return false;
        }
        long seed = (situation * 31 + call.ordinal()) * 31 + captain.name().hashCode();
        return new SplittableRandom(seed).nextDouble() < lapseChance(captain, critical);
    }

    /**
     * @return whether the computer's captain of the side misses the call for the game being an easy one, which like
     * {@link #lapses(Team, Call, boolean, long)} draws nothing from any match's generators
     */
    static boolean easedOff(Team side, Call call, long situation) {
        long seed = (situation * 31 + call.ordinal()) * 31 + side.id();
        return new SplittableRandom(seed ^ EASY_SALT).nextDouble() < EASY_LAPSES;
    }

    /**
     * As {@link #lapses(Team, Call, boolean, long)}, for a call made on the innings as it stands.
     *
     * @param current the over about to be bowled or in progress, which the innings needn't know of yet, or
     *                {@code null} for the innings' own
     */
    public static boolean lapses(Team side, Call call, Innings innings, PartOver current) {
        // Nothing is worked out for a side with no captain, which never misses a call
        return side.captain() != null && lapses(side, call, critical(innings), situation(innings, current));
    }

    /**
     * Gives the same juncture however much of the over the innings has been told of: an over bowled in one go, one
     * resumed after a wicket or a retirement, and one stopped for the user to review, whose part-over the innings
     * holds. So it goes by the finished overs, which are the same in each, and adds the balls of {@code current}, as
     * {@link Juncture#after} adds the balls bowled since; {@link #situation(Innings, PartOver)} goes by the innings'
     * score, which counts any part-over it holds.
     *
     * The situation is worked out whether or not either side has a captain, as an easy game's lapses are seeded from
     * it for a side without one too, and a constant seed would have such a side miss every review or none. It's only
     * arithmetic on the score, which draws nothing. Whether the moment is critical counts only for a captain's nerve,
     * so it isn't looked for when nobody captains.
     *
     * @param current the over about to be bowled or in progress, which the innings needn't know of yet
     * @return where the innings stands for the calls of the over
     */
    public static Juncture juncture(Innings innings, PartOver current) {
        boolean captained = innings.getBattingTeam().captain() != null || innings.getBowlingTeam().captain() != null;
        List<Over> overs = innings.getOvers();
        int runs = innings.getRunsInFinishedOvers();
        int wickets = innings.getWickets();
        PartOver held = innings.getPartOver();
        if (held != null) {
            for (BallResult ball : held.balls()) {
                wickets -= ball.wicket() ? 1 : 0;
            }
        }
        boolean critical = captained && critical(innings.getMatchType(), overs, runs, wickets,
                innings.getRunsToWin(), innings.getMaxOvers());
        Juncture between = new Juncture(critical,
                situation(innings.getBattingTeam(), innings.getBowlingTeam(), overs.size(), runs, wickets));
        return current == null ? between : between.after(current.balls());
    }

    /**
     * @return whether the innings is at a critical moment, when a captain's nerve tells on their calls: the side
     * batting is in a collapse, or is chasing and the end is close with the result still in doubt. In a limited-overs
     * match, that's from the start of the last {@value #CLOSING_OVERS} overs with no more than
     * {@value #RUNS_A_BALL_IN_DOUBT} runs a ball wanted; in a multi-day match, once {@value #TAIL_EXPOSED} wickets
     * are down. It's as critical for the side bowling as for the side batting, as either can win or lose the match by
     * a wrong call then, so both captains feel it alike
     */
    public static boolean critical(Innings innings) {
        return critical(innings.getMatchType(), innings.getOvers(), innings.getRuns(), innings.getWickets(),
                innings.getRunsToWin(), innings.getMaxOvers());
    }

    /**
     * As {@link #critical(Innings)}, for a call made on the overs of an innings rather than the innings itself, as the
     * new ball is (see {@code NewBallRule}).
     *
     * @param runsToWin the runs the side batting needs to win, or {@code null} if it isn't chasing
     */
    static boolean critical(MatchType type, List<Over> overs, int runs, int wickets, Integer runsToWin, int maxOvers) {
        if (collapsing(overs)) {
            return true;
        }
        if (runsToWin == null) {
            return false;
        }
        int needed = runsToWin - runs;
        if (needed <= 0) {
            return false;
        }
        if (type.isMultiDay()) {
            return wickets >= TAIL_EXPOSED;
        }
        int oversLeft = maxOvers - overs.size();
        return oversLeft <= CLOSING_OVERS && needed <= RUNS_A_BALL_IN_DOUBT * type.ballsPerOver() * oversLeft;
    }

    /**
     * @return whether the side batting is in a collapse, with two or more quick wickets, as {@code Pressure} counts
     * them: the only critical moment for a side that isn't chasing, such as one deciding whether to declare
     */
    static boolean collapsing(List<Over> overs) {
        return Pressure.quickWicketsAfter(overs) >= 2;
    }

    /**
     * @return a number for where the innings has got to, which differs from one over to the next and with each ball
     * of an over in progress, for {@link #lapses} to be seeded with. It's coarse on purpose: who's batting and
     * bowling don't come into it, as a call is the captain's, not theirs
     *
     * @param current the over about to be bowled or in progress, which the innings needn't know of yet, or
     *                {@code null} for the innings' own
     */
    static long situation(Innings innings, PartOver current) {
        long seed = situation(innings.getBattingTeam(), innings.getBowlingTeam(), innings.getOvers().size(),
                innings.getRuns(), innings.getWickets());
        PartOver over = current == null ? innings.getPartOver() : current;
        if (over != null) {
            for (BallResult ball : over.balls()) {
                seed = withBall(seed, ball);
            }
        }
        return seed;
    }

    /**
     * As {@link #situation(Innings, PartOver)}, between overs, for a call made on the overs of an innings rather than
     * the innings itself, as a declaration and the new ball are.
     *
     * @param overs how many overs have been bowled
     */
    static long situation(Team batting, Team bowling, int overs, int runs, int wickets) {
        long seed = batting.id();
        seed = seed * 31 + bowling.id();
        seed = seed * 31 + overs;
        seed = seed * 31 + runs;
        return seed * 31 + wickets;
    }

    /**
     * As {@link #situation(Team, Team, int, int, int)}, worked out from the overs themselves.
     */
    static long situation(Team batting, Team bowling, List<Over> overs) {
        int runs = 0;
        int wickets = 0;
        for (Over over : overs) {
            for (BallResult ball : over.ballResults()) {
                runs += ball.runs();
                wickets += ball.wicket() ? 1 : 0;
            }
        }
        return situation(batting, bowling, overs.size(), runs, wickets);
    }

    private static long withBall(long seed, BallResult ball) {
        return seed * 31 + ball.runs() + (ball.wicket() ? 1000 : 0);
    }

    /**
     * @return how many rating points the captain's composure is above their batting, or below it if negative: their
     * temperament, which the same gap measures for a batter under pressure
     */
    static int composureGap(Player captain) {
        BattingAttributes batting = captain.battingAttributes();
        return batting.composure() - batting.overallRating();
    }

    /**
     * @return how much of a critical moment's pressure tells on the captain's calls: 1 for one whose composure equals
     * their batting, falling evenly to none {@link #COMPOSURE_POINTS} above it and rising to twice as much as far below
     */
    static double calm(Player captain) {
        return Math.clamp(1 - composureGap(captain) / (double) COMPOSURE_POINTS, 0, 2);
    }
}
