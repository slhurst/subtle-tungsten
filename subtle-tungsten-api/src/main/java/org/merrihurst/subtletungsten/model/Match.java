package org.merrihurst.subtletungsten.model;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchWear;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * @param toss    the toss, or {@code null} until the coin has been tossed
 * @param weather the weather for the whole match, drawn when it was made
 * @param surface the pitch's type and features, chosen when the match was made. {@link #pitch()} is how it plays now
 * @param fitness what the players bring into the match from earlier ones, as a league's do
 * @param ground   where it's played, chosen when it was made. Its home side, if it has one, is one of the two playing
 * @param category whose game it is. Both sides are of it, as no team is mixed
 * @param reserves who each side can bring on to replace a concussed batter
 * @param difficulty how well the computer's captain plays against the user
 */
public record Match(long id, ImmutableList<Innings> inningses, Team playerTeam, Team opposingTeam, MatchType type,
                    Toss toss, MatchWeather weather, PitchSurface surface, MatchFitness fitness, MatchGround ground,
                    Category category, Reserves reserves, Difficulty difficulty) {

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

    /**
     * A match on {@link PitchSurface#NEUTRAL}, the pitch every match was played on before they differed.
     */
    public Match(long id, ImmutableList<Innings> inningses, Team playerTeam, Team opposingTeam, MatchType type,
                 Toss toss, MatchWeather weather) {
        this(id, inningses, playerTeam, opposingTeam, type, toss, weather, PitchSurface.NEUTRAL);
    }

    /**
     * A match whose players bring nothing into it: everyone starts fresh, and nobody is hurt.
     */
    public Match(long id, ImmutableList<Innings> inningses, Team playerTeam, Team opposingTeam, MatchType type,
                 Toss toss, MatchWeather weather, PitchSurface surface) {
        this(id, inningses, playerTeam, opposingTeam, type, toss, weather, surface, MatchFitness.NONE);
    }

    /**
     * A match at {@link MatchGround#NEUTRAL}, where every match was played before grounds were kept.
     */
    public Match(long id, ImmutableList<Innings> inningses, Team playerTeam, Team opposingTeam, MatchType type,
                 Toss toss, MatchWeather weather, PitchSurface surface, MatchFitness fitness) {
        this(id, inningses, playerTeam, opposingTeam, type, toss, weather, surface, fitness, MatchGround.NEUTRAL);
    }

    /**
     * A men's match, as every match was before women's cricket was played.
     */
    public Match(long id, ImmutableList<Innings> inningses, Team playerTeam, Team opposingTeam, MatchType type,
                 Toss toss, MatchWeather weather, PitchSurface surface, MatchFitness fitness, MatchGround ground) {
        this(id, inningses, playerTeam, opposingTeam, type, toss, weather, surface, fitness, ground, Category.MEN);
    }

    /**
     * A match with nobody in reserve, as every match had before concussions were replaced.
     */
    public Match(long id, ImmutableList<Innings> inningses, Team playerTeam, Team opposingTeam, MatchType type,
                 Toss toss, MatchWeather weather, PitchSurface surface, MatchFitness fitness, MatchGround ground,
                 Category category) {
        this(id, inningses, playerTeam, opposingTeam, type, toss, weather, surface, fitness, ground, category,
                Reserves.NONE);
    }

    /**
     * A match against the computer's captain as they ordinarily play, as every match was before there was a choice.
     */
    public Match(long id, ImmutableList<Innings> inningses, Team playerTeam, Team opposingTeam, MatchType type,
                 Toss toss, MatchWeather weather, PitchSurface surface, MatchFitness fitness, MatchGround ground,
                 Category category, Reserves reserves) {
        this(id, inningses, playerTeam, opposingTeam, type, toss, weather, surface, fitness, ground, category,
                reserves, Difficulty.NORMAL);
    }

    public Match {
        Objects.requireNonNull(difficulty, "difficulty");
        Objects.requireNonNull(reserves, "reserves");
        Objects.requireNonNull(weather, "weather");
        Objects.requireNonNull(surface, "surface");
        Objects.requireNonNull(fitness, "fitness");
        Objects.requireNonNull(ground, "ground");
        Objects.requireNonNull(category, "category");
        if (ground.homeTeamId().isPresent()) {
            long home = ground.homeTeamId().getAsLong();
            if (home != playerTeam.id() && home != opposingTeam.id()) {
                throw new IllegalArgumentException("The ground's home side, team " + home + ", isn't playing");
            }
        }
    }

    /**
     * @return this match under another id, as a match brought in from a file needs one no other of the client's has
     */
    public Match withId(long newId) {
        return new Match(newId, inningses, playerTeam, opposingTeam, type, toss, weather, surface, fitness, ground,
                category, reserves);
    }

    public Innings getLatestInnings() {
        return inningses.isEmpty() ? null : inningses.getLast();
    }

    public Match withInnings(Innings innings) {
        ImmutableList<Innings> newInningses = ImmutableList.<Innings>builder()
                .addAll(inningses)
                .add(innings)
                .build();
        return new Match(id, newInningses, playerTeam, opposingTeam, type, toss, weather, surface, fitness, ground,
                category, reserves, difficulty);
    }

    /**
     * @return the match as it stood before its latest innings began, e.g. for a rule worked out at the start of an
     * innings
     * @throws IllegalStateException if no innings has started
     */
    public Match beforeLatestInnings() {
        if (inningses.isEmpty()) {
            throw new IllegalStateException("No innings has started");
        }
        return new Match(id, inningses.subList(0, inningses.size() - 1), playerTeam, opposingTeam, type, toss, weather,
                surface, fitness, ground, category, reserves, difficulty);
    }

    public Match withToss(Toss toss) {
        return new Match(id, inningses, playerTeam, opposingTeam, type, toss, weather, surface, fitness, ground,
                category, reserves, difficulty);
    }

    public Match withFitness(MatchFitness fitness) {
        return new Match(id, inningses, playerTeam, opposingTeam, type, toss, weather, surface, fitness, ground,
                category, reserves, difficulty);
    }

    public Match withGround(MatchGround ground) {
        return new Match(id, inningses, playerTeam, opposingTeam, type, toss, weather, surface, fitness, ground,
                category, reserves, difficulty);
    }

    public Match withReserves(Reserves reserves) {
        return new Match(id, inningses, playerTeam, opposingTeam, type, toss, weather, surface, fitness, ground,
                category, reserves, difficulty);
    }

    public Match withCategory(Category category) {
        return new Match(id, inningses, playerTeam, opposingTeam, type, toss, weather, surface, fitness, ground,
                category, reserves, difficulty);
    }

    public Match withDifficulty(Difficulty difficulty) {
        return new Match(id, inningses, playerTeam, opposingTeam, type, toss, weather, surface, fitness, ground,
                category, reserves, difficulty);
    }

    /**
     * Those hurt so far in the match, who bat on if they can but bowl no more in it: bowlers who broke down, and
     * batters who retired hurt and couldn't come back, concussed or not. Call it while holding the latest innings'
     * lock, or once the match is over.
     */
    public Set<Player> injured() {
        Set<Player> injured = new HashSet<>();
        inningses.forEach(innings -> {
            injured.addAll(innings.getUnfit());
            injured.addAll(innings.getHurt());
        });
        return Set.copyOf(injured);
    }

    /**
     * @param team one of the two sides, as it started the match
     * @return the side as it stands, with every concussed batter replaced so far. Call it while holding the latest
     * innings' lock, or once the match is over
     */
    public Team asItStands(Team team) {
        for (Innings innings : inningses.reverse()) {
            if (innings.getBattingTeam().equals(team)) {
                return innings.getBattingTeam();
            }
            if (innings.getBowlingTeam().equals(team)) {
                return innings.getBowlingTeam();
            }
        }
        return team;
    }

    /**
     * @return both sides' reserves who can still replace a concussed batter, as {@link #reservesLeft(Team)} has them
     */
    public Reserves reservesLeft() {
        if (reserves.sides().isEmpty()) {
            return reserves;
        }
        return new Reserves(Map.of(playerTeam.id(), reservesLeft(playerTeam), opposingTeam.id(),
                reservesLeft(opposingTeam)));
    }

    /**
     * @param team one of the two sides
     * @return the side's reserves who can still replace a concussed batter: those who haven't come on yet. Call it
     * while holding the latest innings' lock, or once the match is over
     */
    public List<Player> reservesLeft(Team team) {
        List<Player> reserves = this.reserves.of(team);
        if (reserves.isEmpty()) {
            return reserves;
        }
        Set<Player> used = new HashSet<>(asItStands(team).players());
        inningses.forEach(innings -> used.addAll(innings.getReplaced()));
        return reserves.stream().filter(p -> !used.contains(p)).toList();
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
     * The weather for anything played once the match is over, such as a super over to settle a tie. It comes after the
     * second innings, under the same lights, so in any dew that was forecast, even if rain stopped the second innings
     * from starting.
     */
    public Weather weatherAfterPlay() {
        return weather.at(day(), !type.isMultiDay());
    }

    /**
     * Whether the next delivery comes once any dew has settled: from the second innings of a limited-overs match on,
     * which in a day/night match is bowled under lights. A match with only one innings so far is still in its first,
     * even between inningses, as the next delivery can't be bowled until the second has started. Every innings after
     * the first counts, so an innings beyond the second would be in the dew too; a super over isn't one of the match's
     * inningses, and asks {@link #weatherAfterPlay()} instead.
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
        return isRainedOff() || isDecided() || isOutOfTime();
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
        if (isRainedOff()) {
            return MatchResult.noResult(playerRuns, opposingRuns);
        }
        if (!isDecided()) {
            return new MatchResult(null, null, playerRuns, opposingRuns, "", true);
        }
        // How far the side batting last finished ahead of level: against its target if it had one, which rain may have
        // revised, and otherwise against the other side's total.
        Team lastBatting = getLatestInnings().getBattingTeam();
        Team other = lastBatting.equals(playerTeam) ? opposingTeam : playerTeam;
        Integer chaseTarget = inningses.size() == totalInningses() ? getLatestInnings().getRunsToWin() : null;
        int lead = chaseTarget == null ? runsFor(lastBatting) - runsFor(other)
                : getLatestInnings().getRuns() - (chaseTarget - 1);
        // Only rain gives a limited-overs chase a target other than one more than the first innings
        boolean revised = !type.isMultiDay() && chaseTarget != null && chaseTarget != runsFor(other) + 1;
        if (lead == 0) {
            return new MatchResult(null, null, playerRuns, opposingRuns, "");
        }
        Team winner = lead > 0 ? lastBatting : other;
        Team loser = winner.equals(playerTeam) ? opposingTeam : playerTeam;
        int winnerRuns = runsFor(winner);
        int loserRuns = runsFor(loser);
        int difference = Math.abs(lead);

        String margin;
        int ballsRemaining = 0;
        if (inningses.size() < totalInningses()) {
            margin = "by an innings and " + plural(difference, "run");
        } else if (getLatestInnings().getBattingTeam().equals(winner)) {
            // The side batting last won by passing the target, so count the wickets it had left
            int wicketsInHand = winner.players().size() - 1 - getLatestInnings().getWickets();
            margin = "by " + plural(wicketsInHand, "wicket");
            if (!type.isMultiDay()) {
                ballsRemaining = ballsLeftIn(getLatestInnings());
            }
        } else {
            margin = "by " + plural(difference, "run");
        }
        if (revised) {
            margin += " (DLS method)";
        }
        return new MatchResult(winner, loser, winnerRuns, loserRuns, margin, false, ballsRemaining);
    }

    /**
     * @return the legal balls an innings could still have had, of the overs it was allowed
     */
    private static int ballsLeftIn(Innings innings) {
        int bowled = innings.getOvers().stream().mapToInt(Over::legalBalls).sum()
                + (innings.getPartOver() == null ? 0 : innings.getPartOver().legalBalls());
        return Math.max(0, innings.getMaxOvers() * innings.getMatchType().ballsPerOver()
                - bowled);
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
        // A Test's innings limit is Integer.MAX_VALUE, so this difference is only safe to multiply by the balls in an over once the
        // multi-day match's time left caps it below. Don't drop that min
        int inningsOversLeft = latest.getMaxOvers() - latest.getOvers().size();
        int oversLeft = type.isMultiDay() ? Math.min(inningsOversLeft, oversLeftInMatch()) : inningsOversLeft;
        // The over being bowled is part of the overs left, so the balls already bowled in it come off the total
        int partOverBalls = latest.getPartOver() == null ? 0 : latest.getPartOver().legalBalls();
        int ballsLeft = oversLeft * type.ballsPerOver() - partOverBalls;
        if (needed <= 0 || ballsLeft <= 0) {
            return null;
        }
        return Scorecard.formatRunsPerOver(needed, ballsLeft, type.ballsPerOver());
    }

    /**
     * @return the runs the chasing side must score to pass the defending side's total, which may be zero or less once it has
     */
    private int runsNeeded(Team chasing, Team defending) {
        Innings latest = getLatestInnings();
        if (!type.isMultiDay() && latest.getStatus() == InningsStatus.COMPLETE && isFinalInningsNext()) {
            return target();
        }
        if (latest.getBattingTeam().equals(chasing) && latest.getStatus() != InningsStatus.COMPLETE
                && latest.getRunsToWin() != null) {
            return latest.getRunsToWin() - latest.getRuns();
        }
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
     * @return the runs a side is ahead in the match, counting the innings in progress; negative if it's behind
     */
    public int leadOf(Team team) {
        return runsFor(team) - runsFor(team.equals(playerTeam) ? opposingTeam : playerTeam);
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
     * each change of innings, plus the overs lost to rain and bad light. A change of innings that falls at a break
     * costs nothing, one that would run into a break brings the break forward instead, and one made while the weather
     * has the players off costs nothing for as long as that lasts.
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
            int overs = 0;
            for (int i = 0; i < inningsIndex; i++) {
                overs += inningses.get(i).getOvers().size();
            }
            return overs;
        }
        return clockBefore(inningsIndex).elapsed();
    }

    /**
     * Where a multi-day match's clock stands.
     *
     * @param due     the time the latest over, or change of innings, took the match to
     * @param elapsed the time once any stoppage then has passed, so the same as {@code due} unless the weather struck
     * @param lost    all the overs the weather has cost so far
     */
    private record Clock(int due, int elapsed, int lost) {
        /**
         * @return the clock after play, or a change of innings, has taken it to {@code time}
         */
        Clock to(int time, List<Stoppage> stoppages) {
            // A stoppage already under way carries on past anything that happens during it
            int resumes = Math.max(elapsed, Stoppage.playResumes(stoppages, time));
            return new Clock(time, resumes, lost + resumes - Math.max(elapsed, time));
        }
    }

    private Clock clockBefore(int inningsIndex) {
        int oversPerSession = oversPerSession();
        // The weather can delay the start
        Clock clock = new Clock(0, 0, 0).to(0, weather.stoppages());
        for (int i = 0; i < inningsIndex; i++) {
            Innings innings = inningses.get(i);
            int overs = innings.getOvers().size();
            // Only a stoppage that hasn't ended can hold the clock up, and the clock only goes forward, so a
            // match with none left can be moved on over by over without asking each time
            List<Stoppage> ahead = stoppagesAhead(clock.elapsed());
            if (overs == 0) {
                // Nothing bowled, so the clock stays as it was
            } else if (ahead.isEmpty()) {
                clock = new Clock(clock.elapsed() + overs, clock.elapsed() + overs, clock.lost());
            } else {
                int over = 0;
                while (over < overs) {
                    // Until the next stoppage starts, each over only moves the clock on by one, so they're taken in
                    // one step: this is asked several times before every over of a simulated match
                    int quiet = Math.min(overs - over, Stoppage.quietOvers(ahead, clock.elapsed()));
                    if (quiet > 0) {
                        clock = new Clock(clock.elapsed() + quiet, clock.elapsed() + quiet, clock.lost());
                        over += quiet;
                    } else {
                        clock = clock.to(clock.elapsed() + 1, ahead);
                        over++;
                    }
                }
            }
            // When the last ball was bowled, which is before any stoppage that followed it
            int played = overs == 0 ? clock.elapsed() : clock.due();
            boolean anotherInningsFollows = innings.getStatus() == InningsStatus.COMPLETE
                    && (i < inningses.size() - 1 || !isDecided());
            if (anotherInningsFollows && played % oversPerSession != 0) {
                int nextBreak = (played / oversPerSession + 1) * oversPerSession;
                clock = clock.to(Math.min(played + CHANGEOVER_OVERS, nextBreak), weather.stoppages());
            }
        }
        return clock;
    }

    /**
     * @return the stoppages that haven't ended once {@code elapsed} overs have gone, in their order
     */
    private List<Stoppage> stoppagesAhead(int elapsed) {
        List<Stoppage> all = weather.stoppages();
        List<Stoppage> ahead = null;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).end() > elapsed) {
                if (ahead == null) {
                    ahead = new ArrayList<>(all.size() - i);
                }
                ahead.add(all.get(i));
            }
        }
        // Most matches see no weather, and most of a match that does is played after it has cleared
        return ahead == null ? List.of() : ahead;
    }

    /**
     * @return the overs rain and bad light have cost so far: of the match's time if it's split into days, otherwise of
     * each side's innings
     */
    public int oversLostToWeather() {
        if (!type.isMultiDay()) {
            return type.getMaxOvers() - (inningses.size() > 1 ? allotment().second() : allotment().first());
        }
        return clockBefore(inningses.size()).lost();
    }

    /**
     * Both sides of a limited-overs match lose the same overs to a delayed start, so the target needs no revising.
     *
     * @return the most overs an innings can last in this match: the format's, less any the weather has taken from a
     * limited-overs match
     */
    public int oversPerInnings() {
        return type.isMultiDay() ? type.getMaxOvers() : allotment().first();
    }

    /**
     * @return the most overs the next innings can last: {@link #oversPerInnings()}, or less if a multi-day match will
     * run out of time before then. Weather still to come isn't allowed for, as nobody knows of it
     */
    public int maxOversForNextInnings() {
        if (!type.isMultiDay()) {
            return inningses.isEmpty() ? allotment().first() : allotment().second();
        }
        return Math.min(type.getMaxOvers(), oversLeftInMatch());
    }

    /**
     * @return the most overs the latest innings can now last, counting those it has bowled: in a multi-day match the
     * weather may have taken time from it since it started
     */
    public int oversAvailableToLatestInnings() {
        if (type.isMultiDay()) {
            return getLatestInnings().getOvers().size() + oversLeftInMatch();
        }
        return inningses.size() > 1 ? allotment().second() : allotment().first();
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
        return surface.type().at(progress(), pitchDays());
    }

    /**
     * @return how the pitch is playing now at a spot at this end, with any features there
     */
    public PitchAttributes pitchAt(End end, PitchSpot spot) {
        return surface.at(end, spot, progress(), pitchDays());
    }

    /**
     * @return how many days the pitch's wear is spread over, as {@link PitchSurface#at} wants it
     */
    public int pitchDays() {
        return type.pitchDays();
    }

    /**
     * The rough bowled into the pitch so far, rebuilt from every innings' balls (see {@link PitchWear#footmarks}). It
     * reads the latest innings, so call it while holding that innings' lock.
     */
    public Footmarks footmarks() {
        return PitchWear.footmarks(inningses);
    }

    /**
     * {@link #footmarks()} as they were before an over of the latest innings, for describing a ball by the rough there
     * was when it was bowled.
     *
     * @param over the over's place in the latest innings, counting from 0
     */
    public Footmarks footmarksBefore(int over) {
        return PitchWear.footmarksBefore(inningses, over);
    }

    /**
     * The low patches and high spots that bowlers have found out about (see {@link PitchWear#learntPatches}). Like
     * {@link #footmarks()} it reads the latest innings, so call it while holding that innings' lock.
     */
    public List<PitchFeature> learntPatches() {
        return PitchWear.learntPatches(surface, inningses);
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

    /**
     * The overs and resources (see {@link RainRule}) each side of a limited-overs match has, as the stoppages so far
     * leave them.
     */
    private record Allotment(int first, int second, double firstResources, double secondResources) {
    }

    /**
     * Works out what the weather has left each side, from the stoppages play has got to: one that hasn't come yet
     * changes nothing. A delayed start takes the same from both sides. Time lost during the first innings is shared
     * between them as evenly as the overs already bowled allow, and time lost after it comes off the second.
     */
    private Allotment allotment() {
        RainRule rule = RainRule.of(type);
        int first = type.getMaxOvers();
        int second = type.getMaxOvers();
        double firstResources = 1;
        double secondResources = 1;
        int bowled = oversBowled();
        Innings opening = inningses.isEmpty() ? null : inningses.getFirst();
        int openingOvers = opening == null ? 0 : opening.getOvers().size();
        for (Stoppage stoppage : weather.stoppages()) {
            int from = stoppage.from();
            int lost = stoppage.overs();
            // Stoppages come in order, so none after this one has been reached either
            if (from > 0 && from > bowled) {
                break;
            }
            int firstAfter = first;
            int secondAfter;
            int facedFirst = Math.min(from, openingOvers);
            int facedSecond = Math.max(0, from - openingOvers);
            if (from == 0) {
                firstAfter = Math.max(0, first - lost);
                secondAfter = Math.max(0, second - lost);
            } else if (from < openingOvers || from == openingOvers && from < first
                    && !opening.isAllOut() && !opening.isDeclared()) {
                // Only an innings that has been started gets here, as overs have been bowled
                int fromFirst = Math.min(Math.ceilDiv(lost, 2), first - from);
                firstAfter = first - fromFirst;
                secondAfter = Math.max(0, second - Math.max(fromFirst, lost - fromFirst));
                facedSecond = 0;
            } else {
                secondAfter = Math.max(facedSecond, second - lost);
            }
            if (firstAfter < first) {
                firstResources -= rule.resourcesLost(first - facedFirst, firstAfter - facedFirst,
                        wicketsAfter(0, facedFirst));
            }
            secondResources -= rule.resourcesLost(second - facedSecond, secondAfter - facedSecond,
                    wicketsAfter(1, facedSecond));
            first = firstAfter;
            second = secondAfter;
        }
        return new Allotment(first, second, firstResources, secondResources);
    }

    /**
     * @return the wickets the innings at that index had lost after that many overs, or 0 if it hasn't started
     */
    private int wicketsAfter(int inningsIndex, int overs) {
        if (inningsIndex >= inningses.size()) {
            return 0;
        }
        return (int) inningses.get(inningsIndex).getOvers().stream().limit(overs)
                .flatMap(over -> over.ballResults().stream())
                .filter(BallResult::wicket)
                .count();
    }

    /**
     * @return the runs the side batting second in a limited-overs match needs to win, as the rain so far leaves it:
     * one more than the first innings if each side has had as much taken away
     */
    public int target() {
        Allotment allotment = allotment();
        int firstRuns = inningses.getFirst().getRuns();
        return RainRule.of(type).target(firstRuns, allotment.firstResources(), allotment.secondResources());
    }

    /**
     * @return the score that would tie the chase if it were stopped now, or empty unless a limited-overs chase is in
     * progress
     */
    public OptionalInt parScore() {
        Innings latest = getLatestInnings();
        if (type.isMultiDay() || inningses.size() != totalInningses() || latest.getStatus() == InningsStatus.COMPLETE) {
            return OptionalInt.empty();
        }
        Allotment allotment = allotment();
        return OptionalInt.of(RainRule.of(type).parScore(inningses.getFirst().getRuns(), allotment.firstResources(),
                allotment.secondResources(), Math.max(0, allotment.second() - latest.getOvers().size()),
                latest.getWickets()));
    }

    /**
     * Has the latest innings of a limited-overs match take what rain has cost it, at the end of an over: fewer overs,
     * and a revised target if it's a chase, either of which may end it. It does nothing if no overs have been lost. A
     * multi-day match's lost time goes by {@link #oversAvailableToLatestInnings} alone.
     */
    public void applyRain() {
        if (type.isMultiDay() || inningses.isEmpty()) {
            return;
        }
        Innings latest = getLatestInnings();
        Allotment allotment = allotment();
        boolean chase = inningses.size() == totalInningses();
        if (latest.getStatus() == InningsStatus.COMPLETE
                || allotment.first() == type.getMaxOvers() && allotment.second() == type.getMaxOvers()) {
            return;
        }
        if (chase) {
            latest.setRunsToWin(target());
            // A revised target can be one the side has already passed
            boolean passed = latest.getRuns() >= latest.getRunsToWin();
            latest.cutShort(passed ? latest.getOvers().size() : allotment.second());
        } else {
            // With too little left for the chase to count, there's no more to play
            latest.cutShort(allotment.second() < type.fewestOvers() ? latest.getOvers().size() : allotment.first());
        }
    }

    /**
     * @return whether rain has ended a limited-overs match without a result: the second side can't have the fewest
     * overs that make one, and it wasn't bowled out or past its target first
     */
    private boolean isRainedOff() {
        if (type.isMultiDay() || allotment().second() >= type.fewestOvers()) {
            return false;
        }
        Innings latest = getLatestInnings();
        if (latest == null) {
            return true;
        }
        if (latest.getStatus() != InningsStatus.COMPLETE) {
            return false;
        }
        boolean chaseSettled = inningses.size() == totalInningses() && (latest.isAllOut()
                || latest.getRunsToWin() != null && latest.getRuns() >= latest.getRunsToWin());
        return !chaseSettled;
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
     * @return the break that the last over bowled, or the change of innings after it, has brought about, whether by
     * reaching it or because the weather then washed out the rest of the session, or {@code null} if there's none
     */
    public Interval currentInterval() {
        if (!type.isMultiDay() || isComplete()) {
            return null;
        }
        return intervalAt(clockBefore(inningses.size()));
    }

    private Interval intervalAt(Clock clock) {
        Interval reached = intervalAt(clock.due());
        return reached != null ? reached : intervalAt(clock.elapsed());
    }

    private Interval intervalAt(int overs) {
        int oversPerSession = oversPerSession();
        if (overs == 0 || overs % oversPerSession != 0) {
            return null;
        }
        Interval.Kind[] kinds = Interval.Kind.values();
        int session = overs / oversPerSession - 1;
        return new Interval(kinds[session % kinds.length], session / kinds.length + 1);
    }

    /**
     * @return the pause that the last over bowled, or the change of innings after it, has brought about: a scheduled
     * break, a stoppage for the weather, or both; {@code null} if play goes straight on, or the match is over or isn't
     * split into days
     */
    public BreakInPlay currentBreak() {
        if (isComplete()) {
            return null;
        }
        if (!type.isMultiDay()) {
            return rainBreak();
        }
        Clock clock = clockBefore(inningses.size());
        Interval interval = intervalAt(clock);
        int lost = clock.elapsed() - clock.due();
        if (interval == null && lost == 0) {
            return null;
        }
        // Time is only lost to a stoppage overlapping it, so whenever any was there's a cause to name
        String causes = weather.stoppages().stream()
                .filter(s -> s.from() < clock.elapsed() && s.end() > clock.due())
                .map(s -> s.cause().label())
                .distinct()
                .collect(Collectors.joining(" and "));
        String detail = lost == 0 ? null : plural(lost, "over") + " lost to " + causes + ".";
        String title = interval != null ? interval.title() : capitalised(causes) + " stopped play";
        String resume = interval == null ? "Resume play"
                // The weather may have washed out the rest of the day, or more
                : day() > interval.day() ? "Start day " + day() : interval.resumeLabel();
        return new BreakInPlay(title, detail, resume);
    }

    /**
     * The rain that stopped a limited-overs match after its latest over, if any did. A delayed start isn't a break.
     */
    private BreakInPlay rainBreak() {
        int bowled = oversBowled();
        Innings latest = getLatestInnings();
        boolean stopped = bowled > 0
                && weather.stoppages().stream().anyMatch(s -> s.from() == bowled);
        if (!stopped || latest.getStatus() == InningsStatus.COMPLETE) {
            return null;
        }
        String detail = "This innings is now " + plural(latest.getMaxOvers(), "over") + " long.";
        if (inningses.size() == totalInningses() && latest.getRunsToWin() != null) {
            detail += " The target is " + latest.getRunsToWin() + ".";
        }
        return new BreakInPlay("Rain stopped play", detail, "Resume play");
    }

    private static String capitalised(String text) {
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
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
