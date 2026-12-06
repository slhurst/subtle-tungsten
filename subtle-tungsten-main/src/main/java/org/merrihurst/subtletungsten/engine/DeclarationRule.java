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
 */
public final class DeclarationRule {

    /**
     * A big first-innings total on a fresh pitch: a side that has scored this many has enough, whatever the time.
     */
    static final int FRESH_PITCH_TOTAL = 650;
    /**
     * How much the big total falls over the whole match, so a side batting on into the third day settles for less.
     */
    static final int TOTAL_FALL_OVER_MATCH = 400;
    /**
     * The least a side declares on in its first innings, so it still has a total worth bowling at.
     */
    static final int LOWEST_TOTAL = 400;
    /**
     * A side batting second only declares this far ahead, so it can't end up batting last with a chase it might lose.
     */
    static final int LEAD_TO_DECLARE_SECOND = 150;
    /**
     * With no more than this many overs left, two days' play, a side batting first or second has to leave itself time
     * to force a result.
     */
    static final int OVERS_TO_FORCE_A_RESULT = 180;
    /**
     * The first-innings total that's worth declaring on when time is short.
     */
    static final int COMPETITIVE_TOTAL = 300;
    /**
     * No side has ever chased this many in the last innings of a Test, so it's always enough to set.
     */
    static final int SAFE_TARGET = 450;
    /**
     * The scoring rate the side batting last can't expect to keep up on a fresh pitch, in runs per over.
     */
    static final double FRESH_PITCH_UNCHASEABLE_RATE = 4.5;
    /**
     * How much that rate falls over the whole match, as the pitch wears.
     */
    static final double RATE_FALL_OVER_MATCH = 1.0;
    /**
     * With fewer overs than this left, there's no time to bowl the other side out, so declaring gains nothing.
     */
    static final int OVERS_TO_BOWL_A_SIDE_OUT = 20;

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
     */
    public record Situation(int inningsOfMatch, int inningsRuns, int lead, int oversLeft, double progress) {
    }

    /**
     * @return whether the batting side should declare now
     */
    public static boolean shouldDeclare(Situation situation) {
        return switch (situation.inningsOfMatch()) {
            case 1 -> situation.inningsRuns() >= bigTotal(situation.progress())
                    || (isShortOfTime(situation) && situation.inningsRuns() >= COMPETITIVE_TOTAL);
            case 2 -> situation.lead() >= LEAD_TO_DECLARE_SECOND
                    && (situation.inningsRuns() >= bigTotal(situation.progress()) || isShortOfTime(situation));
            case 3 -> situation.oversLeft() >= OVERS_TO_BOWL_A_SIDE_OUT
                    && situation.lead() >= Math.min(SAFE_TARGET, situation.oversLeft() * unchaseableRate(situation.progress()));
            // The side batting last is chasing a target, so it can't declare
            default -> false;
        };
    }

    /**
     * Whether time is short for forcing a result, but not so short that there's no longer any point in trying.
     */
    private static boolean isShortOfTime(Situation situation) {
        return situation.oversLeft() <= OVERS_TO_FORCE_A_RESULT && situation.oversLeft() >= OVERS_TO_BOWL_A_SIDE_OUT;
    }

    private static double bigTotal(double progress) {
        return Math.max(LOWEST_TOTAL, FRESH_PITCH_TOTAL - TOTAL_FALL_OVER_MATCH * progress);
    }

    private static double unchaseableRate(double progress) {
        return FRESH_PITCH_UNCHASEABLE_RATE - RATE_FALL_OVER_MATCH * progress;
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
        int elapsedBefore = match.oversElapsed();
        int oversLeftBefore = match.maxOversForNextInnings();
        double scheduled = elapsedBefore + oversLeftBefore;
        return overs -> {
            int runs = runs(overs);
            // The captain knows the time the weather has cost so far, but not what's to come
            int elapsed = elapsedBefore;
            for (int over = 0; over < overs.size(); over++) {
                elapsed = Stoppage.playResumes(match.weather().stoppages(), elapsed + 1);
            }
            return shouldDeclare(new Situation(inningsOfMatch, runs, leadBefore + runs,
                    oversLeftBefore - (elapsed - elapsedBefore), elapsed / scheduled));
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
        return overs -> {
            int runs = runs(overs);
            return shouldDeclare(new Situation(1, runs, runs, scheduled - overs.size(),
                    (double) overs.size() / scheduled));
        };
    }

    private static int runs(ImmutableList<Over> overs) {
        return overs.stream().flatMap(o -> o.ballResults().stream()).mapToInt(BallResult::runs).sum();
    }
}
