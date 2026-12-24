package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Interval;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Who the computer's captain sends in when a wicket falls. It's usually the next in the batting order, except that:
 * <ul>
 *     <li>close to stumps in a multi-day match, a lower-order batter who can defend goes in as nightwatchman, so a
 *     specialist needn't face the last few overs of the day, or a few more of them under the lights of a
 *     day-night match (see {@link UnderLights});</li>
 *     <li>when runs are needed quickly (in the death overs, or chasing well above a normal rate), a power hitter from
 *     further down the order is promoted.</li>
 * </ul>
 * It's worked out from the scorecard and the clock, so draws no random numbers. A side whose batters' power equals
 * their overall rating has no hitters to promote.
 */
public final class BattingOrderCaptain {

    /**
     * A wicket with no more than this many overs left in the day, counting the one being bowled, brings in a
     * nightwatchman.
     */
    static final int NIGHTWATCH_OVERS = 8;

    /**
     * A batter rated at least this is a specialist, worth protecting from the end of the day, and too good to be a
     * nightwatchman.
     */
    static final int SPECIALIST_RATING = 60;

    /**
     * The least defensive ability a nightwatchman needs: someone who can't defend would only lose a second wicket.
     */
    static final int NIGHTWATCHMAN_DEFENCE = 30;

    /**
     * How much more power than the next in the order a hitter needs to be worth changing the order for.
     */
    static final int POWER_TO_PROMOTE = 5;

    /**
     * How far below the next in the order a promoted hitter's overall rating may be, so a slogger from the tail
     * doesn't go in ahead of a much better batter.
     */
    static final int MOST_RATING_GIVEN_UP = 20;

    private BattingOrderCaptain() {
    }

    /**
     * @param innings  the innings, whose finished overs don't include the one stopped
     * @param stopped  the over a wicket has stopped, with at least one batter still to come in
     * @param workload the clock, which says how far off stumps is
     * @return who should come in
     */
    public static Player nextBatter(Innings innings, PartOver stopped, Workload workload) {
        List<Player> waiting = innings.yetToBat(stopped);
        if (isNearlyStumps(innings, stopped, workload)) {
            // No hitter is promoted either, as this is no time to send in someone to take risks
            return nightwatchman(innings, stopped, waiting);
        }
        return needsRunsQuickly(innings, stopped) ? hitter(waiting) : waiting.getFirst();
    }

    /**
     * Whether play is about to end for the day, with more days to come. A wicket on the day's last ball doesn't count,
     * as there's nothing left to protect anyone from.
     */
    private static boolean isNearlyStumps(Innings innings, PartOver stopped, Workload workload) {
        MatchType type = innings.getMatchType();
        int oversPerDay = workload.oversPerSession() * Interval.Kind.values().length;
        if (!type.isMultiDay() || oversPerDay == 0) {
            return false;
        }
        int elapsed = workload.elapsedAfter(innings.getOvers().size());
        int leftToday = oversPerDay - elapsed % oversPerDay;
        int watch = innings.getDayNight() == null ? NIGHTWATCH_OVERS : UnderLights.NIGHTWATCH_OVERS;
        boolean lastBallOfDay = leftToday == 1 && stopped.legalBalls() == type.ballsPerOver();
        return elapsed / oversPerDay < type.getDays() - 1 && leftToday <= watch && !lastBallOfDay;
    }

    private static Player nightwatchman(Innings innings, PartOver stopped, List<Player> waiting) {
        Player next = waiting.getFirst();
        Player survivor = stopped.striker() != null ? stopped.striker() : stopped.nonStriker();
        // With a tail-ender already in, whether as nightwatchman or not, there's no case for sending in another
        if (!isSpecialist(next) || !isSpecialist(survivor)) {
            return next;
        }
        return waiting.stream()
                .filter(p -> !isSpecialist(p) && !p.equals(innings.getBattingTeam().wicketkeeper())
                        && p.battingAttributes().defensiveAbility() >= NIGHTWATCHMAN_DEFENCE)
                .max(Comparator.comparingInt(p -> p.battingAttributes().defensiveAbility()))
                .orElse(next);
    }

    private static boolean isSpecialist(Player player) {
        return player.battingAttributes().overallRating() >= SPECIALIST_RATING;
    }

    /**
     * Judged by the same rates as {@link SituationalBattingApproachChooser}, ball by ball. A Test chase that's out of
     * reach, or without the wickets to risk it, is being saved rather than won.
     */
    private static boolean needsRunsQuickly(Innings innings, PartOver stopped) {
        MatchType type = innings.getMatchType();
        if (InningsPhase.of(type, innings.getMaxOvers(), innings.getOvers().size()) == InningsPhase.DEATH_OVERS) {
            return true;
        }
        Integer runsToWin = innings.getRunsToWin();
        if (runsToWin == null) {
            return false;
        }
        List<BallResult> balls = new ArrayList<>();
        innings.getOvers().forEach(o -> balls.addAll(o.ballResults()));
        balls.addAll(stopped.balls());
        int runs = balls.stream().mapToInt(BallResult::runs).sum();
        long ballsLeft = ((long) innings.getMaxOvers() - innings.getOvers().size()) * type.ballsPerOver()
                - stopped.legalBalls();
        // Per over of the format, as the par rate is
        double share = (runsToWin - runs) * (double) type.ballsPerOver() / Math.max(1, ballsLeft)
                / SituationalBattingApproachChooser.parRate(type);
        if (share <= SituationalBattingApproachChooser.BEHIND) {
            return false;
        }
        if (!type.isMultiDay()) {
            return true;
        }
        long wicketsInHand = innings.getBattingTeam().players().size() - 1
                - balls.stream().filter(BallResult::wicket).count();
        return !SituationalBattingApproachChooser.isSavingTheMatch(share, wicketsInHand);
    }

    /**
     * @return the most powerful hitter worth promoting, or the next in the order if there's none. Only a batter with
     * more power than their overall rating counts as a hitter
     */
    private static Player hitter(List<Player> waiting) {
        Player next = waiting.getFirst();
        BattingAttributes nextIn = next.battingAttributes();
        return waiting.stream()
                .filter(p -> {
                    BattingAttributes batting = p.battingAttributes();
                    return batting.powerAbility() > batting.overallRating()
                            && batting.powerAbility() >= nextIn.powerAbility() + POWER_TO_PROMOTE
                            && batting.overallRating() >= nextIn.overallRating() - MOST_RATING_GIVEN_UP;
                })
                .max(Comparator.comparingInt(p -> p.battingAttributes().powerAbility()))
                .orElse(next);
    }
}
