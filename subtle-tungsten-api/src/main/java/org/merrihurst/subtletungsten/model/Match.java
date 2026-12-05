package org.merrihurst.subtletungsten.model;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.Objects;

/**
 * @param toss    the toss, or {@code null} until the coin has been tossed
 * @param weather the weather for the whole match, drawn when it was made
 */
public record Match(long id, ImmutableList<Innings> inningses, Team playerTeam, Team opposingTeam, MatchType type,
                    Toss toss, MatchWeather weather) {

    /**
     * The time lost to changing innings in a multi-day match, in overs
     */
    public static final int CHANGEOVER_OVERS = 2;

    /**
     * A match before the toss.
     */
    public Match(long id, ImmutableList<Innings> inningses, Team playerTeam, Team opposingTeam, MatchType type) {
        this(id, inningses, playerTeam, opposingTeam, type, null);
    }

    /**
     * A match in {@link MatchWeather#NEUTRAL} weather, which plays as matches did before the weather counted.
     */
    public Match(long id, ImmutableList<Innings> inningses, Team playerTeam, Team opposingTeam, MatchType type,
                 Toss toss) {
        this(id, inningses, playerTeam, opposingTeam, type, toss, MatchWeather.NEUTRAL);
    }

    public Match {
        Objects.requireNonNull(weather, "weather");
    }

    public Innings getLatestInnings() {
        return inningses.isEmpty() ? null : inningses.getLast();
    }

    public Match withInnings(Innings innings) {
        ImmutableList<Innings> newInningses = ImmutableList.<Innings>builder()
                .addAll(inningses)
                .add(innings)
                .build();
        return new Match(id, newInningses, playerTeam, opposingTeam, type, toss, weather);
    }

    public Match withToss(Toss toss) {
        return new Match(id, inningses, playerTeam, opposingTeam, type, toss, weather);
    }

    /**
     * The weather for the next delivery. The sky is the day's, and the dew, if any falls, is on for the second innings
     * of a limited-overs match (see {@link #isDewTime()}).
     */
    public Weather weatherNow() {
        return weather.at(day(), isDewTime());
    }

    /**
     * @return whether dew will settle later in the match, once the second innings is under way
     */
    public boolean isDewToCome() {
        return weather.dew() && !type.isMultiDay() && !isDewTime();
    }

    /**
     * Whether the next delivery comes once any dew has settled: in the second innings of a limited-overs match, which
     * in a day/night match is bowled under lights. A match with only one innings so far is still in its first, even
     * between inningses, as the next delivery can't be bowled until the second has started. It relies on a
     * limited-overs match having only two inningses: anything played after them, such as a super over, would be in the
     * dew too.
     */
    private boolean isDewTime() {
        return !type.isMultiDay() && inningses.size() > 1;
    }

    /**
     * A match is over once every innings has been played, or when the side that has batted fewer times is still
     * ahead after the other side has finished batting (an innings victory), so it need not bat again. A multi-day
     * match is also over once its last day's overs have been bowled.
     */
    public boolean isComplete() {
        return isDecided() || isOutOfTime();
    }

    /**
     * @return the result, or {@code null} while the match is still in progress
     */
    public MatchResult result() {
        if (!isComplete()) {
            return null;
        }
        int playerRuns = runsFor(playerTeam);
        int opposingRuns = runsFor(opposingTeam);
        if (!isDecided()) {
            return new MatchResult(null, null, playerRuns, opposingRuns, "", true);
        }
        if (playerRuns == opposingRuns) {
            return new MatchResult(null, null, playerRuns, opposingRuns, "");
        }
        Team winner = playerRuns > opposingRuns ? playerTeam : opposingTeam;
        Team loser = winner.equals(playerTeam) ? opposingTeam : playerTeam;
        int winnerRuns = Math.max(playerRuns, opposingRuns);
        int loserRuns = Math.min(playerRuns, opposingRuns);
        int difference = winnerRuns - loserRuns;

        String margin;
        if (inningses.size() < totalInningses()) {
            margin = "by an innings and " + plural(difference, "run");
        } else if (getLatestInnings().getBattingTeam().equals(winner)) {
            // The side batting last won by passing the target, so count the wickets it had left
            int wicketsInHand = winner.players().size() - 1 - getLatestInnings().getWickets();
            margin = "by " + plural(wicketsInHand, "wicket");
        } else {
            margin = "by " + plural(difference, "run");
        }
        return new MatchResult(winner, loser, winnerRuns, loserRuns, margin);
    }

    /**
     * Describes where the match stands, whether an innings is in progress or has just finished: what the side
     * chasing needs to win, or who leads by how much.
     *
     * @return the summary, or an empty string if there's nothing meaningful to say yet
     */
    public String situation() {
        if (inningses.isEmpty()) {
            return "";
        }
        Innings latest = getLatestInnings();
        Team lastBatting = latest.getBattingTeam();
        Team other = lastBatting.equals(playerTeam) ? opposingTeam : playerTeam;
        boolean inProgress = latest.getStatus() != InningsStatus.COMPLETE;
        if (inProgress && inningses.size() == totalInningses()) {
            return needs(lastBatting, other);
        }
        if (!inProgress && isFinalInningsNext()) {
            return needs(other, lastBatting);
        }
        boolean otherHasBatted = inningses.stream().anyMatch(i -> i.getBattingTeam().equals(other));
        if (inProgress && !otherHasBatted) {
            return "";
        }
        int difference = runsFor(lastBatting) - runsFor(other);
        if (difference == 0) {
            return "Scores are level";
        }
        Team leader = difference > 0 ? lastBatting : other;
        Team trailer = leader.equals(lastBatting) ? other : lastBatting;
        return leader.name() + " lead " + trailer.name() + " by " + Math.abs(difference);
    }

    /**
     * What the side chasing the target needs to score per remaining over, e.g. {@code 7.10}. The overs left are those
     * the chasing side can still bowl: its innings' limit, less the overs bowled, or in a multi-day match the time
     * left in the match if that is less. The rate can be large, or a curiosity in a Test with plenty of time left, and
     * it isn't adjusted for wickets in hand or how far the target is out of reach.
     *
     * @return the required rate, or {@code null} if nobody is chasing a target that can still be reached
     */
    public String requiredRunRate() {
        if (inningses.isEmpty() || inningses.size() != totalInningses()) {
            return null;
        }
        Innings latest = getLatestInnings();
        if (latest.getStatus() == InningsStatus.COMPLETE) {
            return null;
        }
        Team chasing = latest.getBattingTeam();
        Team defending = chasing.equals(playerTeam) ? opposingTeam : playerTeam;
        int needed = runsNeeded(chasing, defending);
        // A Test's innings limit is Integer.MAX_VALUE, so this difference is only safe to multiply by six once the
        // multi-day match's time left caps it below. Don't drop that min
        int inningsOversLeft = latest.getMaxOvers() - latest.getOvers().size();
        int oversLeft = type.isMultiDay() ? Math.min(inningsOversLeft, oversLeftInMatch()) : inningsOversLeft;
        // The over being bowled is part of the overs left, so the balls already bowled in it come off the total
        int partOverBalls = latest.getPartOver() == null ? 0 : latest.getPartOver().legalBalls();
        int ballsLeft = oversLeft * 6 - partOverBalls;
        if (needed <= 0 || ballsLeft <= 0) {
            return null;
        }
        return Scorecard.formatRunsPerOver(needed, ballsLeft);
    }

    /**
     * @return the runs the chasing side must score to pass the defending side's total, which may be zero or less once it has
     */
    private int runsNeeded(Team chasing, Team defending) {
        return runsFor(defending) - runsFor(chasing) + 1;
    }

    private String needs(Team chasing, Team defending) {
        int needed = runsNeeded(chasing, defending);
        return chasing.name() + " need " + plural(needed, "run") + " to win";
    }

    /**
     * The first innings is up to whoever won the toss. After that the sides take turns to bat, except that a side made
     * to follow on bats twice running. The user's captain decides whether to enforce the follow-on. The computer's
     * always does: a big first-innings lead is its best chance of winning, and it has no tired bowlers to rest.
     *
     * @return the side due to bat next, or {@code null} when either may: before the toss, once the user has won it
     * and has yet to choose, or when the user's side can enforce the follow-on
     */
    public Team nextBattingTeam() {
        if (inningses.isEmpty()) {
            return toss == null ? null : toss.battingFirst();
        }
        if (isFollowOnAvailable()) {
            return inningses.getFirst().getBattingTeam().equals(playerTeam) ? null : playerTeam;
        }
        return getLatestInnings().getBattingTeam().equals(playerTeam) ? opposingTeam : playerTeam;
    }

    /**
     * The side that batted first may make the other follow on, batting again straight away, once both have finished
     * their first innings and it leads by at least {@link MatchType#getFollowOnLead()}.
     */
    public boolean isFollowOnAvailable() {
        int lead = type.getFollowOnLead();
        if (lead == 0 || inningses.size() != 2 || isComplete()) {
            return false;
        }
        Innings second = inningses.getLast();
        return second.getStatus() == InningsStatus.COMPLETE && inningses.getFirst().getRuns() - second.getRuns() >= lead;
    }

    /**
     * @return the total runs scored by the team across all its innings so far
     */
    public int runsFor(Team team) {
        return inningses.stream().filter(i -> i.getBattingTeam().equals(team)).mapToInt(Innings::getRuns).sum();
    }

    /**
     * @return whether the next innings is the last one in the match
     */
    public boolean isFinalInningsNext() {
        return inningses.size() == totalInningses() - 1;
    }

    /**
     * @return the overs bowled so far across every innings of the match
     */
    public int oversBowled() {
        return inningses.stream().mapToInt(i -> i.getOvers().size()).sum();
    }

    /**
     * How much of a multi-day match's time has gone, in overs: the overs bowled, plus {@link #CHANGEOVER_OVERS} for
     * each change of innings. A change of innings that falls at a break costs nothing, and one that would run into a
     * break brings the break forward instead.
     *
     * @return the overs elapsed, which is just the overs bowled if the match isn't split into days
     */
    public int oversElapsed() {
        return oversElapsedBefore(inningses.size());
    }

    /**
     * How much of the match's time had gone when an innings started, counted as {@link #oversElapsed()} counts it.
     *
     * @param inningsIndex the innings, counting from 0. The number of inningses so far gives the time gone now
     * @return the overs elapsed before that innings
     */
    public int oversElapsedBefore(int inningsIndex) {
        if (!type.isMultiDay()) {
            return inningses.subList(0, inningsIndex).stream().mapToInt(i -> i.getOvers().size()).sum();
        }
        int oversPerSession = oversPerSession();
        int elapsed = 0;
        for (int i = 0; i < inningsIndex; i++) {
            Innings innings = inningses.get(i);
            elapsed += innings.getOvers().size();
            boolean anotherInningsFollows = innings.getStatus() == InningsStatus.COMPLETE
                    && (i < inningses.size() - 1 || !isDecided());
            if (anotherInningsFollows && elapsed % oversPerSession != 0) {
                int nextBreak = (elapsed / oversPerSession + 1) * oversPerSession;
                elapsed = Math.min(elapsed + CHANGEOVER_OVERS, nextBreak);
            }
        }
        return elapsed;
    }

    /**
     * @return the most overs the next innings can last: the match type's per-innings limit, or less if a multi-day
     * match will run out of time before then
     */
    public int maxOversForNextInnings() {
        if (!type.isMultiDay()) {
            return type.getMaxOvers();
        }
        return Math.min(type.getMaxOvers(), oversLeftInMatch());
    }

    /**
     * The pitch wears as the match goes on, in proportion to how much of the match's scheduled overs have elapsed.
     * A limited-overs match is scheduled for every innings to run its full length, so one that finishes early ends
     * before the pitch is fully worn. In a multi-day match the seam movement also follows the days (see
     * {@link PitchAttributes#at(double, int)}).
     *
     * @return how the pitch is playing now
     */
    public PitchAttributes pitch() {
        return PitchAttributes.at(progress(), type.isMultiDay() ? type.getDays() : 1);
    }

    /**
     * How far through its scheduled time the match is: the overs elapsed as a share of the overs it's scheduled for.
     * Anyone watching can see this, unlike {@link #pitch()}, so the computer's captain can judge the conditions by it.
     *
     * @return from 0 at the start to 1 at the end
     */
    public double progress() {
        return (double) oversElapsed() / scheduledOvers();
    }

    private int scheduledOvers() {
        return type.isMultiDay() ? type.getDays() * type.getOversPerDay() : totalInningses() * type.getMaxOvers();
    }

    private int oversLeftInMatch() {
        return Math.max(0, scheduledOvers() - oversElapsed());
    }

    /**
     * @return the day on which the next over will be bowled, counting from 1, or 0 if the match isn't split into days
     */
    public int day() {
        if (!type.isMultiDay()) {
            return 0;
        }
        return Math.min(oversElapsed() / type.getOversPerDay() + 1, type.getDays());
    }

    /**
     * Each day's overs are split evenly into sessions, one for each kind of {@link Interval}: lunch and tea, then
     * stumps at the close of play.
     *
     * @return the break that the last over bowled, or the change of innings after it, has brought about, or
     * {@code null} if play goes straight on
     */
    public Interval currentInterval() {
        if (!type.isMultiDay()) {
            return null;
        }
        int overs = oversElapsed();
        int oversPerSession = oversPerSession();
        if (overs == 0 || isComplete() || overs % oversPerSession != 0) {
            return null;
        }
        Interval.Kind[] kinds = Interval.Kind.values();
        int session = overs / oversPerSession - 1;
        return new Interval(kinds[session % kinds.length], session / kinds.length + 1);
    }

    /**
     * @return whether the next over will be bowled in the first session of a day, before lunch; always {@code false}
     * if the match isn't split into days
     */
    public boolean isFirstSessionOfDay() {
        return type.isMultiDay() && oversElapsed() % type.getOversPerDay() < oversPerSession();
    }

    /**
     * @return how many overs of play are left before the next break, or 0 if the match isn't split into days or is over
     */
    public int oversUntilBreak() {
        if (!type.isMultiDay() || isComplete()) {
            return 0;
        }
        int oversPerSession = oversPerSession();
        int overs = oversElapsed();
        return (overs / oversPerSession + 1) * oversPerSession - overs;
    }

    /**
     * @return the next break and how far off it is, e.g. {@code "Lunch in 12 overs"}, or an empty string if the match
     * isn't split into days or is over
     */
    public String nextBreakSummary() {
        if (!type.isMultiDay() || isComplete()) {
            return "";
        }
        Interval.Kind[] kinds = Interval.Kind.values();
        // The next break ends the session after the one now being played, so its index is the overs elapsed per session
        Interval.Kind kind = kinds[(oversElapsed() / oversPerSession()) % kinds.length];
        return kind.label() + " in " + plural(oversUntilBreak(), "over");
    }

    /**
     * @return how many overs each session of a day lasts, or 0 if the match isn't split into days
     */
    public int oversPerSession() {
        if (!type.isMultiDay()) {
            return 0;
        }
        return type.getOversPerDay() / Interval.Kind.values().length;
    }

    /**
     * Whether the match has been won or tied, rather than drawn: every innings has been played to its end, or the
     * final innings isn't needed.
     */
    private boolean isDecided() {
        if (isInningsVictory()) {
            return true;
        }
        if (inningses.size() < totalInningses()) {
            return false;
        }
        Innings last = getLatestInnings();
        if (last.getStatus() != InningsStatus.COMPLETE) {
            return false;
        }
        // The final innings can also end because time ran out, which only decides the match if the chase was finished
        Team chasing = last.getBattingTeam();
        Team defending = chasing.equals(playerTeam) ? opposingTeam : playerTeam;
        return !type.isMultiDay() || last.isAllOut() || runsFor(chasing) > runsFor(defending);
    }

    private boolean isOutOfTime() {
        return type.isMultiDay() && oversLeftInMatch() == 0;
    }

    private int totalInningses() {
        return type.getMaxInningsesPerTeam() * 2;
    }

    private boolean isInningsVictory() {
        // An innings that ended because time ran out doesn't count: the side wasn't beaten. One it declared does
        Innings latest = getLatestInnings();
        if (!isFinalInningsNext() || latest.getStatus() != InningsStatus.COMPLETE || !(latest.isAllOut() || latest.isDeclared())) {
            return false;
        }
        // The team still to bat has batted once fewer than the other, which has finished
        Team yetToBat = inningses.getLast().getBattingTeam().equals(playerTeam) ? opposingTeam : playerTeam;
        Team finished = yetToBat.equals(playerTeam) ? opposingTeam : playerTeam;
        return runsFor(finished) < runsFor(yetToBat);
    }

    private static String plural(int count, String noun) {
        return count + " " + noun + (count == 1 ? "" : "s");
    }
}
