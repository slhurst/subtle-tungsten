package org.merrihurst.subtletungsten.engine.chance;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.engine.DeclarationRule;
import org.merrihurst.subtletungsten.engine.Delivering;
import org.merrihurst.subtletungsten.engine.Fielding;
import org.merrihurst.subtletungsten.engine.FollowOnRule;
import org.merrihurst.subtletungsten.engine.ForfeitureRule;
import org.merrihurst.subtletungsten.engine.Fumbling;
import org.merrihurst.subtletungsten.engine.Improvising;
import org.merrihurst.subtletungsten.engine.InningsCalculator;
import org.merrihurst.subtletungsten.engine.Knocks;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.OverCalculator;
import org.merrihurst.subtletungsten.engine.PitchInPlay;
import org.merrihurst.subtletungsten.engine.RareLaws;
import org.merrihurst.subtletungsten.engine.Strokeplay;
import org.merrihurst.subtletungsten.engine.Umpiring;
import org.merrihurst.subtletungsten.engine.Variations;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.mind.MatchMinds;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchResult;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.pitch.PitchWear;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.SplittableRandom;
import java.util.concurrent.ForkJoinPool;
import java.util.stream.IntStream;

/**
 * Finds the chances of a match's results from any ball of it, by playing the rest of it out many times between two
 * computer captains. It draws only from generators of its own, seeded from the match's id and the number of the run, so
 * it never touches the match's streams, the same position always has the same chances, and neighbouring positions are
 * played with the same luck, which keeps the chances from jumping about. It plays on copies, so the match is left as it
 * was, though the caller must keep it from changing while it's read.
 * <p>
 * It knows no more than anyone watching: weather still to come is left out, and nobody gets hurt.
 */
public final class WinSimulator {

    /**
     * A pool of its own, so that a chart being worked out doesn't hold up the common pool's work, such as a career's
     * fixtures. It leaves a processor for the play itself.
     */
    private static final ForkJoinPool POOL = new ForkJoinPool(
            Math.max(1, Runtime.getRuntime().availableProcessors() - 1));

    private WinSimulator() {
    }

    /**
     * @param innings which innings of the match, counting from 0
     * @param balls   how many of its deliveries have been bowled, wides and no-balls included
     * @param runs    how many times to play it out
     */
    public static Chance chance(Match match, int innings, int balls, int runs) {
        Match from = at(match, innings, balls);
        List<MatchResult> results = POOL.submit(() -> IntStream.range(0, runs).parallel()
                .mapToObj(run -> playOut(from, run).result())
                .toList()).join();
        double won = results.stream().filter(r -> match.playerTeam().equals(r.winner())).count();
        double lost = results.stream().filter(r -> match.opposingTeam().equals(r.winner())).count();
        return new Chance(won / runs, (runs - won - lost) / runs, lost / runs);
    }

    /**
     * @return a copy of the match as it stood then, knowing nothing of the weather to come
     */
    static Match at(Match match, int index, int balls) {
        Innings innings = match.inningses().get(index);
        List<Over> overs = innings.getOvers();
        int overCount = 0;
        int left = balls;
        while (overCount < overs.size() && left >= overs.get(overCount).ballResults().size()) {
            left -= overs.get(overCount++).ballResults().size();
        }
        PartOver part = null;
        PartOver current = innings.getPartOver();
        if (balls < 0 || overCount == overs.size() && left > (current == null ? 0 : current.balls().size())) {
            throw new IllegalArgumentException("Innings " + index + " hasn't had " + balls + " balls");
        }
        if (overCount == overs.size()) {
            if (current != null && left == current.balls().size()) {
                part = current;
            } else if (left > 0) {
                part = partOf(current.bowler(), current.balls(), left);
            }
        } else if (left > 0) {
            Over over = overs.get(overCount);
            part = partOf(over.bowler(), over.ballResults(), left);
        }

        Match before = copy(match, match.inningses().subList(0, index), match.weather());
        Innings copy = innings.copyAt(overCount, part, DeclarationRule.forNextInnings(before, innings.getBattingTeam()));
        Match then = before.withInnings(copy);
        then = copy(match, then.inningses(), known(match.weather(), then));
        // What the weather has done to the innings since has to be undone
        if (copy.getStatus() != InningsStatus.COMPLETE && (overCount < overs.size() || part != innings.getPartOver())) {
            copy.setMaxOvers(copy.getMatchType().getMaxOvers());
            if (copy.getRunsToWin() != null && !match.type().isMultiDay()) {
                copy.setRunsToWin(then.target());
            }
            copy.cutShort(then.oversAvailableToLatestInnings());
        }
        return then;
    }

    private static PartOver partOf(Player bowler, List<BallResult> balls, int count) {
        BallResult next = balls.get(count);
        return new PartOver(bowler, ImmutableList.copyOf(balls.subList(0, count)), next.batter(), next.nonStriker());
    }

    private static MatchWeather known(MatchWeather weather, Match then) {
        int elapsed = then.oversElapsed();
        List<Stoppage> struck = weather.stoppages().stream().filter(s -> s.from() <= elapsed).toList();
        Weather.Sky today = weather.skyOn(Math.max(1, then.day()));
        List<Weather.Sky> skies = new ArrayList<>(weather.skies());
        for (int i = Math.max(1, then.day()); i < skies.size(); i++) {
            skies.set(i, today);
        }
        // Today's wind is taken to blow on, as today's sky is taken to stay
        Wind blowing = weather.windOn(Math.max(1, then.day()));
        List<Wind> winds = new ArrayList<>(weather.winds());
        for (int i = Math.max(1, then.day()); i < winds.size(); i++) {
            winds.set(i, blowing);
        }
        return new MatchWeather(Collections.unmodifiableList(skies), weather.dew(), struck, weather.badLight(),
                winds);
    }

    private static Match copy(Match match, List<Innings> inningses, MatchWeather weather) {
        return new Match(match.id(), ImmutableList.copyOf(inningses), match.playerTeam(), match.opposingTeam(),
                match.type(), match.toss(), weather, match.surface(), match.fitness(), match.ground(),
                match.category(), match.reserves()).withTieBreak(match.tieBreak())
                .withDayNight(match.dayNight());
    }

    /**
     * @param run which playing out of it this is, as each is seeded with its number
     * @return the match played out
     */
    static Match playOut(Match from, int run) {
        SplittableRandom random = new SplittableRandom(from.id() * 0x9E3779B97F4A7C15L + run);
        Match match = from;
        // Each run plays on its own copy of the latest innings, so that the runs don't disturb each other. The earlier
        // inningses can be shared, as they are over and so never change.
        Innings latest = from.getLatestInnings();
        if (latest.getStatus() != InningsStatus.COMPLETE) {
            Innings own = latest.copyAt(latest.getOvers().size(), latest.getPartOver(),
                    DeclarationRule.forNextInnings(from.beforeLatestInnings(), latest.getBattingTeam()));
            match = from.beforeLatestInnings().withInnings(own);
        }
        AttributeBasedBallCalculator balls = new AttributeBasedBallCalculator(random.nextInt());
        Fielding fielding = Fielding.seeded(random.split());
        Umpiring umpiring = Umpiring.seeded(random.split());
        Delivering delivering = Delivering.seeded(random.split());
        Strokeplay strokeplay = Strokeplay.seeded(random.split());
        Knocks knocks = Knocks.seeded(random.split());
        // Each salts it, so they share one draw and still draw apart
        int calls = random.nextInt();
        InningsCalculator calculator = new InningsCalculator(new OverCalculator(balls, fielding, umpiring, delivering,
                strokeplay, knocks, Fumbling.forMatch(calls), Variations.seeded(random.split()),
                Improvising.seeded(random.split()), RareLaws.forMatch(calls)));
        RulebookCaptain captain = RulebookCaptain.followingTheInnings();
        MatchMinds.Following minds = new MatchMinds.Following();
        PitchWear.Tracker wear = new PitchWear.Tracker(match.surface());
        Workload workload = null;
        Match workloadOf = null;
        while (!match.isComplete()) {
            Innings innings = match.getLatestInnings();
            if (innings.getStatus() == InningsStatus.COMPLETE) {
                innings = nextInnings(match);
                match = match.withInnings(innings);
                continue;
            }
            if (match != workloadOf) {
                workload = Workload.of(match);
                workloadOf = match;
            }
            captain.rollIfDue(match);
            MatchStage stage = MatchStage.of(match, workload, wear);
            InningsCalculator bowling = calculator.on(PitchInPlay.of(match, stage))
                    .settingFields(stage)
                    .at(match.ground())
                    .feeling(match.fitness().nerves())
                    .confident(match.fitness().confidence())
                    .remembering(match.fitness().history())
                    .following(minds)
                    .playing(match.category())
                    .replacingFrom(match.reservesLeft());
            int overs = innings.getOvers().size();
            if (innings.getPartOver() != null) {
                bowling.playOn(innings, captain, match.pitch(), workload, match.weatherNow());
            } else {
                Player bowler = captain.chooseBowler(innings, stage);
                captain.instructBatters(innings, match.leadOf(innings.getBattingTeam()));
                bowling.calculateNextOver(innings, bowler, InningsCalculator.Captains.both(captain), match.pitch(),
                        workload, match.weatherNow());
            }
            // The loop would never end if a call bowled nothing and left nothing to decide, so that is a failure.
            if (innings.getStatus() != InningsStatus.COMPLETE && innings.getOvers().size() == overs
                    && innings.getPartOver() != null && !innings.getPartOver().needsBatter()
                    && !innings.getPartOver().awaitingReview()) {
                throw new IllegalStateException("Match " + match.id() + " has stopped going on");
            }
            if (match.type().isMultiDay()) {
                innings.cutShort(match.oversAvailableToLatestInnings());
            }
            match.applyRain();
        }
        return match;
    }

    private static Innings nextInnings(Match match) {
        Innings latest = match.getLatestInnings();
        // By the rule itself, as declarations are: both sides are taken to be captained as the rules would
        Team batting = match.isFollowOnAvailable() && FollowOnRule.judge(match).enforce() ? latest.getBattingTeam()
                : latest.getBowlingTeam();
        batting = match.battingSide(batting);
        Team bowling = match.asItStands(batting.equals(match.playerTeam()) ? match.opposingTeam()
                : match.playerTeam());
        Innings innings = match.keepingToItsRules(new Innings(bowling, batting,
                DeclarationRule.forNextInnings(match, batting), match.type())
                .withSubstitutes(match.reservesLeft(bowling)).offerRollers()).comingAfter(match);
        // As the match's own next innings would be: anyone hurt earlier bowls no more, and is fielded for
        match.injured().stream().filter(bowling.players()::contains).forEach(innings::injure);
        if (match.isFinalInningsNext()) {
            innings.setRunsToWin(match.type().isMultiDay() ? match.runsFor(bowling) - match.runsFor(batting) + 1
                    : match.target());
        }
        innings.setMaxOvers(match.maxOversForNextInnings());
        if (ForfeitureRule.shouldForfeit(match, batting)) {
            innings.forfeit();
        }
        return innings;
    }
}
