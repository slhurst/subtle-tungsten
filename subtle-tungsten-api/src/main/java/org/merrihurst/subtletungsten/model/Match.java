package org.merrihurst.subtletungsten.model;

import org.merrihurst.career.model.Category;
import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.career.model.Difficulty;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchWear;
import org.merrihurst.subtletungsten.model.pitch.Rolled;
import org.merrihurst.subtletungsten.model.pitch.RollerEffect;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;

/**
 * @param toss    the toss, or {@code null} until the coin has been tossed
 * @param weather the weather for the whole match, drawn when it was made
 * @param surface the pitch's type and features, chosen when the match was made. {@link #pitch()} is how it plays now
 * @param fitness what the players bring into the match from earlier ones, as a league's do
 * @param ground   where it's played, chosen when it was made. Its home side, if it has one, is one of the two playing
 * @param category whose game it is. Both sides are of it, as no team is mixed
 * @param reserves who each side can bring on to replace a concussed batter
 * @param difficulty how well the computer's captain plays against the user
 * @param tieBreak what happens if it's tied, and whether it's a super over itself
 * @param dayNight whether it's a multi-day match played into the evening under floodlights with a pink ball (see
 *                 {@link DayNight}), in which bad light never stops play, so its weather never holds any
 */
public record Match(long id, ImmutableList<Innings> inningses, Team playerTeam, Team opposingTeam, MatchType type,
                    Toss toss, MatchWeather weather, PitchSurface surface, MatchFitness fitness, MatchGround ground,
                    Category category, Reserves reserves, Difficulty difficulty, TieBreak tieBreak, boolean dayNight) {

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

    /**
     * A match whose tie stands, as every match's did before super overs could be played, played by day.
     */
    public Match(long id, ImmutableList<Innings> inningses, Team playerTeam, Team opposingTeam, MatchType type,
                 Toss toss, MatchWeather weather, PitchSurface surface, MatchFitness fitness, MatchGround ground,
                 Category category, Reserves reserves, Difficulty difficulty) {
        this(id, inningses, playerTeam, opposingTeam, type, toss, weather, surface, fitness, ground, category,
                reserves, difficulty, TieBreak.NONE, false);
    }

    public Match {
        Objects.requireNonNull(tieBreak, "tieBreak");
        Objects.requireNonNull(difficulty, "difficulty");
        Objects.requireNonNull(reserves, "reserves");
        Objects.requireNonNull(weather, "weather");
        Objects.requireNonNull(surface, "surface");
        Objects.requireNonNull(fitness, "fitness");
        Objects.requireNonNull(ground, "ground");
        Objects.requireNonNull(category, "category");
        if (dayNight) {
            if (!type.isMultiDay()) {
                throw new IllegalArgumentException("Only a multi-day match is a day-night one, not " + type);
            }
            weather = DayNight.underLights(weather);
        }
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
                category, reserves, difficulty, tieBreak, dayNight);
    }

    public Innings getLatestInnings() {
        return inningses.isEmpty() ? null : inningses.getLast();
    }

    /**
     * Adds the next innings. In a day-night match the innings is told when its evenings are, which only the match knows.
     */
    public Match withInnings(Innings innings) {
        if (dayNight) {
            innings.withDayNight(DayNight.ofNextInnings(this));
        }
        ImmutableList<Innings> newInningses = ImmutableList.<Innings>builder()
                .addAll(inningses)
                .add(innings)
                .build();
        return new Match(id, newInningses, playerTeam, opposingTeam, type, toss, weather, surface, fitness, ground,
                category, reserves, difficulty, tieBreak, dayNight);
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
                surface, fitness, ground, category, reserves, difficulty, tieBreak, dayNight);
    }

    public Match withToss(Toss toss) {
        return new Match(id, inningses, playerTeam, opposingTeam, type, toss, weather, surface, fitness, ground,
                category, reserves, difficulty, tieBreak, dayNight);
    }

    public Match withFitness(MatchFitness fitness) {
        return new Match(id, inningses, playerTeam, opposingTeam, type, toss, weather, surface, fitness, ground,
                category, reserves, difficulty, tieBreak, dayNight);
    }

    public Match withGround(MatchGround ground) {
        return new Match(id, inningses, playerTeam, opposingTeam, type, toss, weather, surface, fitness, ground,
                category, reserves, difficulty, tieBreak, dayNight);
    }

    public Match withReserves(Reserves reserves) {
        return new Match(id, inningses, playerTeam, opposingTeam, type, toss, weather, surface, fitness, ground,
                category, reserves, difficulty, tieBreak, dayNight);
    }

    public Match withCategory(Category category) {
        return new Match(id, inningses, playerTeam, opposingTeam, type, toss, weather, surface, fitness, ground,
                category, reserves, difficulty, tieBreak, dayNight);
    }

    public Match withDifficulty(Difficulty difficulty) {
        return new Match(id, inningses, playerTeam, opposingTeam, type, toss, weather, surface, fitness, ground,
                category, reserves, difficulty, tieBreak, dayNight);
    }

    public Match withTieBreak(TieBreak tieBreak) {
        return new Match(id, inningses, playerTeam, opposingTeam, type, toss, weather, surface, fitness, ground,
                category, reserves, difficulty, tieBreak, dayNight);
    }

    /**
     * @return what the match is called, e.g. {@code "Test"} or {@code "Test, day-night"}
     */
    public String formatLabel() {
        return type.getLabel() + (dayNight ? ", day-night" : "");
    }

    /**
     * @param dayNight whether it's played into the evening with a pink ball, which has to be settled before it starts.
     *                 One that is loses the bad light in its weather, so saying it isn't afterwards doesn't bring that back
     * @throws IllegalArgumentException if it is, and it isn't a multi-day match
     */
    public Match withDayNight(boolean dayNight) {
        return new Match(id, inningses, playerTeam, opposingTeam, type, toss, weather, surface, fitness, ground,
                category, reserves, difficulty, tieBreak, dayNight);
    }

    /**
     * @return whether this is a super over, played to settle another match
     */
    public boolean isSuperOver() {
        return tieBreak.superOver() != null;
    }

    /**
     * @return what makes this a super over, or {@code null} if it isn't one
     */
    public SuperOver superOver() {
        return tieBreak.superOver();
    }

    /**
     * @param team one of the two sides
     * @return the side as it goes in to bat: {@linkplain #asItStands as it stands}, and in a super over with its
     * batters for it at the top of the order
     */
    public Team battingSide(Team team) {
        return isSuperOver() ? superOver().lineUp(asItStands(team)) : asItStands(team);
    }

    /**
     * Has an innings of this match keep to a super over's rules, if the match is one. Whatever starts or restores an
     * innings calls it, as they aren't saved with the innings.
     *
     * @return the innings
     */
    public Innings keepingToItsRules(Innings innings) {
        if (!isSuperOver()) {
            return innings;
        }
        Team bowling = innings.getBowlingTeam();
        Set<String> haveBowled = superOver().side(bowling).haveBowled();
        return innings.limitedTo(SuperOver.BATTERS,
                bowling.players().stream().filter(p -> haveBowled.contains(p.name())).toList());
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
        if (isSuperOver()) {
            for (Team team : List.of(playerTeam, opposingTeam)) {
                Set<String> hurt = superOver().side(team).hurt();
                team.players().stream().filter(p -> hurt.contains(p.name())).forEach(injured::add);
            }
        }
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
     * of a limited-overs match (see {@link #isDewTime()}). In a day-night match the light is that of the time of day.
     */
    public Weather weatherNow() {
        Weather now = weather.at(day(), isDewTime());
        return dayNight ? now.in(DayNight.lightAt(oversElapsed(), type.getOversPerDay())) : now;
    }

    /**
     * The wind an over of the match was bowled in, or will be: the one on the day it came. For the next over it's
     * {@link #weatherNow()}'s.
     *
     * @param inningsIndex which innings, counting from 0
     * @param over         the over's place in it, counting from 0
     */
    public Wind windFor(int inningsIndex, int over) {
        if (weather.winds().size() < 2 || !type.isMultiDay()) {
            return weather.windOn(1);
        }
        return weather.windAfter(Stoppage.elapsedAfter(weather.stoppages(), oversElapsedBefore(inningsIndex), over),
                type.getOversPerDay());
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
     * the first counts, and both of a super over the user plays, as it follows the match. One that's simulated isn't a
     * match, and asks {@link #weatherAfterPlay()} instead.
     */
    private boolean isDewTime() {
        return !type.isMultiDay() && (isSuperOver() || inningses.size() > 1);
    }

    /**
     * A match is over once every innings has been played, or when the side that has batted fewer times is still
     * ahead after the other side has finished batting (an innings victory), so it need not bat again. A multi-day
     * match is also over once its last day's overs have been bowled.
     */
    public boolean isComplete() {
        return MatchOutcome.isComplete(this);
    }

    /**
     * @return the result, or {@code null} while the match is still in progress
     */
    public MatchResult result() {
        return MatchOutcome.result(this);
    }

    /**
     * Describes where the match stands, whether an innings is in progress or has just finished: what the side
     * chasing needs to win, or who leads by how much.
     *
     * @return the summary, or an empty string if there's nothing meaningful to say yet
     */
    public String situation() {
        return MatchSituation.situation(this);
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
        return MatchSituation.requiredRunRate(this);
    }

    /**
     * The first innings is up to whoever won the toss. After that the sides take turns to bat, except that a side made
     * to follow on bats twice running. Whether to enforce the follow-on is for the captain of the side ahead, which the
     * match itself doesn't know.
     *
     * @return the side due to bat next, or {@code null} when either may: before the toss, once the user has won it
     * and has yet to choose, or when a side can enforce the follow-on. A super over has no toss
     */
    public Team nextBattingTeam() {
        if (inningses.isEmpty() && isSuperOver()) {
            return superOver().battingFirstId() == playerTeam.id() ? playerTeam : opposingTeam;
        }
        if (inningses.isEmpty()) {
            return toss == null ? null : toss.battingFirst();
        }
        if (isFollowOnAvailable()) {
            return null;
        }
        return opponentOf(getLatestInnings().getBattingTeam());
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
        // Not a stream, as a simulated match asks who leads before every over
        int runs = 0;
        for (int i = 0; i < inningses.size(); i++) {
            Innings innings = inningses.get(i);
            if (innings.getBattingTeam().equals(team)) {
                runs += innings.getRuns();
            }
        }
        return runs;
    }

    /**
     * @param team one of the two sides, about to bat
     * @return the penalty runs it was given while the other side batted, which its innings opens with. Only a side yet
     * to bat is ever given any (see {@link RareCall}), so only the match's second innings can have some
     */
    public int penaltiesOwedTo(Team team) {
        if (inningses.size() != 1 || !inningses.getFirst().getBowlingTeam().equals(team)) {
            return 0;
        }
        return inningses.getFirst().getOvers().stream()
                .flatMap(over -> over.ballResults().stream())
                .filter(ball -> ball.rareCall() != null)
                .mapToInt(ball -> ball.rareCall().toFieldingSide())
                .sum();
    }

    /**
     * Whether a side may give up its next innings without batting (Law 15.2). The Laws let it forfeit either of its
     * innings, but only the two in the middle of the match are offered: forfeiting the first sets nothing up, and
     * forfeiting the last concedes the match, as forfeiting the third does without a lead for the other side to chase.
     * Nor is it offered to a side that can enforce the follow-on, which puts the other in next on better terms.
     *
     * @param team one of the two sides
     */
    public boolean canForfeit(Team team) {
        if (!type.isMultiDay() || inningses.isEmpty() || inningses.size() >= totalInningses() - 1 || isComplete()
                || getLatestInnings().getStatus() != InningsStatus.COMPLETE || isFollowOnAvailable()) {
            return false;
        }
        return team.equals(nextBattingTeam()) && (inningses.size() == 1 || leadOf(team) > 0);
    }

    /**
     * @return the runs a side is ahead in the match, counting the innings in progress; negative if it's behind
     */
    public int leadOf(Team team) {
        return runsFor(team) - runsFor(opponentOf(team));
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
        return MatchClock.oversElapsed(this);
    }

    /**
     * How much of the match's time had gone when an innings started, counted as {@link #oversElapsed()} counts it.
     *
     * @param inningsIndex the innings, counting from 0. The number of inningses so far gives the time gone now
     * @return the overs elapsed before that innings
     */
    public int oversElapsedBefore(int inningsIndex) {
        return MatchClock.oversElapsedBefore(this, inningsIndex);
    }

    /**
     * @return the overs rain and bad light have cost so far: of the match's time if it's split into days, otherwise of
     * each side's innings
     */
    public int oversLostToWeather() {
        if (!type.isMultiDay()) {
            RainAllotment allotment = RainAllotment.of(this);
            return type.getMaxOvers() - (inningses.size() > 1 ? allotment.second() : allotment.first());
        }
        return MatchClock.oversLost(this);
    }

    /**
     * Both sides of a limited-overs match lose the same overs to a delayed start, so the target needs no revising.
     *
     * @return the most overs an innings can last in this match: the format's, less any the weather has taken from a
     * limited-overs match
     */
    public int oversPerInnings() {
        return type.isMultiDay() ? type.getMaxOvers() : RainAllotment.of(this).first();
    }

    /**
     * @return the most overs the next innings can last: {@link #oversPerInnings()}, or less if a multi-day match will
     * run out of time before then. Weather still to come isn't allowed for, as nobody knows of it
     */
    public int maxOversForNextInnings() {
        if (!type.isMultiDay()) {
            RainAllotment allotment = RainAllotment.of(this);
            return inningses.isEmpty() ? allotment.first() : allotment.second();
        }
        return Math.min(type.getMaxOvers(), MatchClock.oversLeft(this));
    }

    /**
     * @return the most overs the latest innings can now last, counting those it has bowled: in a multi-day match the
     * weather may have taken time from it since it started
     */
    public int oversAvailableToLatestInnings() {
        if (type.isMultiDay()) {
            return getLatestInnings().getOvers().size() + MatchClock.oversLeft(this);
        }
        RainAllotment allotment = RainAllotment.of(this);
        return inningses.size() > 1 ? allotment.second() : allotment.first();
    }

    /**
     * The pitch wears as the match goes on, in proportion to how much of the match's scheduled overs have elapsed.
     * A limited-overs match is scheduled for every innings to run its full length, so one that finishes early ends
     * before the pitch is fully worn. In a multi-day match the seam movement also follows the days (see
     * {@link PitchAttributes#at(double, int)}). Any roller used on it changes that for a while, or for good.
     *
     * @return how the pitch is playing now
     */
    public PitchAttributes pitch() {
        return rolled().apply(unrolledPitch());
    }

    /**
     * @return how the pitch would be playing now had no roller been used on it, which says how worn it is
     */
    public PitchAttributes unrolledPitch() {
        return surface.type().at(progress(), pitchDays());
    }

    /**
     * @return what the rollers used so far are doing to the pitch now. It reads only the captains' choices, not the
     * balls, but the latest innings' choices may change, so call it while holding that innings' lock
     */
    public RollerEffect rolled() {
        List<Rolled> rollings = null;
        for (int i = 0; i < inningses.size(); i++) {
            List<Rolled> innings = inningses.get(i).getRollings();
            if (!innings.isEmpty()) {
                if (rollings == null) {
                    rollings = new ArrayList<>();
                }
                rollings.addAll(innings);
            }
        }
        return rollings == null ? RollerEffect.NONE
                : RollerEffect.of(rollings, surface, oversElapsed(), MatchClock.scheduledOvers(this));
    }

    /**
     * Whether the captain of the side batting may have the pitch rolled before the next over: in a multi-day match,
     * before each innings but the match's first, and before each day's play after the first. A choice already made for
     * the next over may still be changed, so it's true then too. An innings from before there were rollers has none.
     * Call it while holding the latest innings' lock.
     */
    public boolean isRollerOnOffer() {
        Innings latest = getLatestInnings();
        if (latest == null || !type.isMultiDay() || !latest.isRollable()
                || latest.getStatus() == InningsStatus.COMPLETE || latest.getPartOver() != null) {
            return false;
        }
        return latest.getOvers().isEmpty() ? inningses.size() > 1 : MatchClock.isDayStarting(this);
    }

    /**
     * @return how the pitch is playing now at a spot at this end, with any features there
     */
    public PitchAttributes pitchAt(End end, PitchSpot spot) {
        return rolled().apply(surface.at(end, spot, progress(), pitchDays()));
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
     * @return from 0 at the start to 1 at the end, which is where a super over is all through, as it follows a match
     */
    public double progress() {
        return isSuperOver() ? 1 : progressAfter(oversElapsed());
    }

    /**
     * @param elapsed overs of the match's time, as {@link #oversElapsed()} counts them
     * @return how far through its scheduled time the match was, or will be, once that much has gone
     */
    public double progressAfter(int elapsed) {
        return (double) elapsed / MatchClock.scheduledOvers(this);
    }

    /**
     * @return the runs the side batting second in a limited-overs match needs to win, as the rain so far leaves it:
     * one more than the first innings if each side has had as much taken away
     */
    public int target() {
        return RainAllotment.target(this);
    }

    /**
     * @return the score that would tie the chase if it were stopped now, or empty unless a limited-overs chase is in
     * progress
     */
    public OptionalInt parScore() {
        return RainAllotment.parScore(this);
    }

    /**
     * Has the latest innings of a limited-overs match take what rain has cost it, at the end of an over: fewer overs,
     * and a revised target if it's a chase, either of which may end it. It does nothing if no overs have been lost. A
     * multi-day match's lost time goes by {@link #oversAvailableToLatestInnings} alone.
     */
    public void applyRain() {
        RainAllotment.apply(this);
    }

    /**
     * @return the day on which the next over will be bowled, counting from 1, or 0 if the match isn't split into days
     */
    public int day() {
        return MatchClock.day(this);
    }

    /**
     * Each day's overs are split evenly into sessions, one for each kind of {@link Interval}: lunch (dinner in a
     * day-night match) and tea, then stumps at the close of play.
     *
     * @return the break that the last over bowled, or the change of innings after it, has brought about, whether by
     * reaching it or because the weather then washed out the rest of the session, or {@code null} if there's none
     */
    public Interval currentInterval() {
        return MatchClock.currentInterval(this);
    }

    /**
     * @return the pause that the last over bowled, or the change of innings after it, has brought about: a scheduled
     * break, a stoppage for the weather, or both; {@code null} if play goes straight on, or the match is over or isn't
     * split into days
     */
    public BreakInPlay currentBreak() {
        return MatchClock.currentBreak(this);
    }

    /**
     * @return whether the next over will be bowled in the morning, before lunch, when there's still moisture in the
     * pitch; always {@code false} if the match isn't split into days, or starts each of them in the afternoon, as a
     * day-night match does
     */
    public boolean isFirstSessionOfDay() {
        return !dayNight && MatchClock.isFirstSessionOfDay(this);
    }

    /**
     * @return how many overs of play are left before the next break, or 0 if the match isn't split into days or is over
     */
    public int oversUntilBreak() {
        return MatchClock.oversUntilBreak(this);
    }

    /**
     * @return the next break and how far off it is, e.g. {@code "Lunch in 12 overs"}, or an empty string if the match
     * isn't split into days or is over
     */
    public String nextBreakSummary() {
        return MatchClock.nextBreakSummary(this);
    }

    /**
     * @return how many overs each session of a day lasts, or 0 if the match isn't split into days
     */
    public int oversPerSession() {
        return MatchClock.oversPerSession(type);
    }

    int totalInningses() {
        return type.getMaxInningsesPerTeam() * 2;
    }

    /**
     * @return the other of the two sides
     */
    public Team opponentOf(Team team) {
        return team.equals(playerTeam) ? opposingTeam : playerTeam;
    }

    static String plural(int count, String noun) {
        return count + " " + noun + (count == 1 ? "" : "s");
    }
}
