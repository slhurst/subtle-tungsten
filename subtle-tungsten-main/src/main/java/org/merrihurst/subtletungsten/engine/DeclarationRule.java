package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.function.Function;

/**
 * When the computer's captain declares its side's innings closed. Like the bowler chooser, it judges the pitch by how
 * far through the match it is, rather than by the pitch itself.
 * <p>
 * Batting first, or second, the side bats on to a big total, and settles for less as the match goes on and the pitch
 * wears. Once there's only just time left to force a result, it declares on any competitive total (batting second, as
 * long as it's well ahead). Batting third, it's setting the other side a target, so it declares once the target would
 * take a scoring rate that side can't expect to reach in the time left, while leaving enough overs to bowl it out. The
 * rate falls as the pitch wears, because batting last on a worn pitch is harder. That holds after a follow-on too: the
 * side following on bats third, and only declares once it has got far enough ahead to set a target.
 * <p>
 * In a day-night match a side settles for less if that has the other face the new ball under the lights (see
 * {@link UnderLights#eveningToBowlIn}).
 */
public final class DeclarationRule {

    /**
     * What counts as a big total, a competitive one and a target worth setting in a match of a given length. A Test's
     * and a four-day match's differ, because a four-day match has fewer overs, so sides settle for less.
     *
     * @param freshPitchTotal       a big first-innings total on a fresh pitch: a side that has scored this many has enough,
     *                              whatever the time
     * @param totalFall             how much the big total falls over the whole match, so a side batting on into the third
     *                              day settles for less
     * @param lowestTotal           the least a side declares on in its first innings, so it still has a total worth
     *                              bowling at
     * @param leadToDeclareSecond   a side batting second only declares this far ahead, so it can't end up batting last
     *                              with a chase it might lose
     * @param oversToForceAResult   with no more than this many overs left a side batting first or second has to leave
     *                              itself time to force a result
     * @param competitiveTotal      the first-innings total that's worth declaring on when time is short
     * @param safeTarget            a target that's always enough to set: no side chases that many
     * @param unchaseableRate       the scoring rate the side batting last can't expect to keep up on a fresh pitch, in
     *                              runs per over
     * @param rateFall              how much that rate falls over the whole match, as the pitch wears
     * @param oversToBowlASideOut   with fewer overs than this left, there's no time to bowl the other side out, so
     *                              declaring gains nothing
     */
    record Thresholds(int freshPitchTotal, int totalFall, int lowestTotal, int leadToDeclareSecond,
                      int oversToForceAResult, int competitiveTotal, int safeTarget, double unchaseableRate,
                      double rateFall, int oversToBowlASideOut) {
        /** No Test side has ever chased 450 in the last innings. */
        static final Thresholds TEST = new Thresholds(650, 400, 400, 150, 180, 300, 450, 4.5, 1.0, 20);
        /**
         * Only the chase has been tuned (see {@code FourDayCalibrationTest}). Four-day sides score about 300 in an
         * innings, so the totals never come into it, but declaring at the Test's chase rate gave a result in nine
         * matches in ten. Asking more of a target before setting it leaves about one in four drawn.
         */
        static final Thresholds FOUR_DAY = new Thresholds(650, 400, 400, 150, 180, 300, 450, 5.0, 0.5, 20);

        static Thresholds of(MatchType type) {
            return type == MatchType.FOUR_DAY ? FOUR_DAY : TEST;
        }
    }

    /** The share of a big total that's enough with an evening under the lights to bowl in. */
    static final double EVENING_TOTAL = 0.75;

    /** The share of the usual lead a side batting second needs, or of the usual target it's safe to set, likewise. */
    static final double EVENING_LEAD = 0.9;

    /** With this many wickets down there are few runs left to give up for an evening's bowling. */
    static final int LAST_PAIR = 9;

    /** The least a last pair gives up its innings on for one. */
    static final int LAST_PAIR_TOTAL = 250;

    private DeclarationRule() {
    }

    /**
     * Where the match stands after an over in the declaring side's innings.
     *
     * @param inningsOfMatch which innings of the match this is, counting from 1
     * @param inningsRuns    the runs the side has scored in this innings
     * @param lead           the runs the side is ahead in the match, counting this innings; negative if it's behind
     * @param oversLeft      the overs left in the match
     * @param progress       how far through its scheduled time the match is, from 0 at the start to 1 at the end
     * @param wickets        the wickets the side has lost in this innings
     * @param evening        how many overs declaring now would give the side to bowl under the lights today, or 0 if
     *                       that isn't worth declaring for, as in any match but a day-night one
     */
    public record Situation(int inningsOfMatch, int inningsRuns, int lead, int oversLeft, double progress,
                            int wickets, int evening) {
        /**
         * Where a match that has no evening to declare for stands.
         */
        public Situation(int inningsOfMatch, int inningsRuns, int lead, int oversLeft, double progress) {
            this(inningsOfMatch, inningsRuns, lead, oversLeft, progress, 0, 0);
        }
    }

    /**
     * @return whether the batting side should declare now, in a Test
     */
    public static boolean shouldDeclare(Situation situation) {
        return shouldDeclare(MatchType.TEST, situation);
    }

    /**
     * @return whether the batting side should declare now, in a match of the given type
     */
    public static boolean shouldDeclare(MatchType type, Situation situation) {
        Thresholds t = Thresholds.of(type);
        return situation.evening() > 0 && worthAnEvening(type, situation) || switch (situation.inningsOfMatch()) {
            case 1 -> situation.inningsRuns() >= bigTotal(t, situation.progress())
                    || (isShortOfTime(t, situation) && situation.inningsRuns() >= t.competitiveTotal());
            case 2 -> situation.lead() >= t.leadToDeclareSecond()
                    && (situation.inningsRuns() >= bigTotal(t, situation.progress()) || isShortOfTime(t, situation));
            case 3 -> situation.oversLeft() >= t.oversToBowlASideOut()
                    && situation.lead() >= leadToDeclare(type, situation.oversLeft(), situation.progress());
            // The side batting last is chasing a target, so it can't declare
            default -> false;
        };
    }

    /**
     * Whether the side has enough to stop at for the sake of an evening's bowling under the lights: most of what it
     * would otherwise bat on to, or in its first innings a decent score and only its last pair in.
     */
    private static boolean worthAnEvening(MatchType type, Situation situation) {
        Thresholds t = Thresholds.of(type);
        double enough = EVENING_TOTAL * bigTotal(t, situation.progress());
        boolean lastPair = situation.wickets() >= LAST_PAIR && situation.inningsRuns() >= LAST_PAIR_TOTAL;
        return switch (situation.inningsOfMatch()) {
            case 1 -> situation.inningsRuns() >= enough || lastPair;
            case 2 -> situation.lead() >= t.leadToDeclareSecond() * EVENING_LEAD && situation.inningsRuns() >= enough
                    || lastPair && situation.lead() >= 0;
            case 3 -> situation.oversLeft() >= t.oversToBowlASideOut() && situation.lead() >= EVENING_LEAD
                    * leadToDeclare(type, situation.oversLeft(), situation.progress());
            default -> false;
        };
    }

    /**
     * @return the lead a side batting third declares on, with this many overs left and the match this far through
     */
    static double leadToDeclare(MatchType type, double oversLeft, double progress) {
        Thresholds t = Thresholds.of(type);
        return Math.min(t.safeTarget(), oversLeft * unchaseableRate(t, progress));
    }

    /**
     * Whether time is short for forcing a result, but not so short that there's no longer any point in trying.
     */
    private static boolean isShortOfTime(Thresholds t, Situation situation) {
        return situation.oversLeft() <= t.oversToForceAResult() && situation.oversLeft() >= t.oversToBowlASideOut();
    }

    private static double bigTotal(Thresholds t, double progress) {
        return Math.max(t.lowestTotal(), t.freshPitchTotal() - t.totalFall() * progress);
    }

    private static double unchaseableRate(Thresholds t, double progress) {
        return t.unchaseableRate() - t.rateFall() * progress;
    }

    /**
     * When the side batting in the next innings of a match declares of its own accord. The user declares their own
     * side's innings when they choose; the computer's captain decides for its side.
     *
     * @param battingTeam the side about to bat
     * @return never for the user's side, otherwise {@link #forNextInnings}
     */
    public static Function<ImmutableList<Over>, Boolean> forCaptainOf(Match match, Team battingTeam) {
        return battingTeam.equals(match.playerTeam()) ? _ -> false : forNextInnings(match, battingTeam);
    }

    /**
     * The rule for the computer's side in the next innings of a match. It's worked out from the match as it stands
     * before that innings starts, plus the overs bowled in it, so it needn't see the innings itself.
     *
     * @param battingTeam the side about to bat
     * @return whether the side should declare, given the overs bowled in its innings so far. Never, in a match where
     * each side bats once
     */
    public static Function<ImmutableList<Over>, Boolean> forNextInnings(Match match, Team battingTeam) {
        if (match.type().getMaxInningsesPerTeam() < 2) {
            return _ -> false;
        }
        Team bowlingTeam = battingTeam.equals(match.playerTeam()) ? match.opposingTeam() : match.playerTeam();
        int inningsOfMatch = match.inningses().size() + 1;
        int leadBefore = match.runsFor(battingTeam) - match.runsFor(bowlingTeam);
        int openingPenalties = match.penaltiesOwedTo(battingTeam);
        int elapsedBefore = match.oversElapsed();
        int oversLeftBefore = match.maxOversForNextInnings();
        double scheduled = elapsedBefore + oversLeftBefore;
        // Those a short side is without are as good as out, so that its last pair is known for one
        int missing = Team.FULL - battingTeam.players().size();
        RunsSoFar scored = new RunsSoFar();
        return overs -> {
            int runs = openingPenalties + scored.in(overs);
            // The captain knows the time the weather has cost so far, but not what's to come
            int elapsed = Stoppage.elapsedAfter(match.weather().stoppages(), elapsedBefore, overs.size());
            return shouldDeclare(match.type(), new Situation(inningsOfMatch, runs, leadBefore + runs,
                    oversLeftBefore - (elapsed - elapsedBefore), elapsed / scheduled, scored.wickets + missing,
                    UnderLights.eveningToBowlIn(match, elapsed)));
        };
    }

    /**
     * The rule for an innings played on its own, as in the batch simulator: taken as the first innings of a match
     * that starts with it, so the side bats on to a big total.
     */
    public static Function<ImmutableList<Over>, Boolean> forSingleInnings(MatchType type) {
        if (type.getMaxInningsesPerTeam() < 2) {
            return _ -> false;
        }
        int scheduled = type.getDays() * type.getOversPerDay();
        RunsSoFar scored = new RunsSoFar();
        return overs -> {
            int runs = scored.in(overs);
            return shouldDeclare(type, new Situation(1, runs, runs, scheduled - overs.size(),
                    (double) overs.size() / scheduled));
        };
    }

    /**
     * The runs and wickets of the innings a rule is asked about, kept from one over to the next: the rule is asked after every
     * over, and adding up every ball of the innings each time made a long one cost the square of its length. A rule is
     * made for one innings, whose overs only ever have more added and never change once bowled, and shown anything
     * else this starts again. It isn't safe to share between threads, and an innings is only added to under its lock.
     */
    private static final class RunsSoFar {
        private int counted;
        private Over lastCounted;
        private int runs;
        private int wickets;

        int in(ImmutableList<Over> overs) {
            // The same overs with more added: the last one counted is still in its place
            if (overs.size() < counted || (counted > 0 && overs.get(counted - 1) != lastCounted)) {
                counted = 0;
                runs = 0;
                wickets = 0;
            }
            while (counted < overs.size()) {
                lastCounted = overs.get(counted++);
                for (BallResult ball : lastCounted.ballResults()) {
                    runs += ball.runs();
                    wickets += ball.wicket() ? 1 : 0;
                }
            }
            return runs;
        }
    }
}
