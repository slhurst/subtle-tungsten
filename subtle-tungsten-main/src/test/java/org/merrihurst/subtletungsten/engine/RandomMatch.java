package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.ball.Delivery;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.engine.mind.UserCaptain;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchFitness;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Reserves;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * A match played with balls, decisions and weather that are all random, but through the engine's own rules, as the app
 * plays one: {@link InningsCalculator} bowls it, a {@link UserCaptain} on each side stops for every decision, and each
 * is then made at random. The same seed always plays the same match.
 */
public final class RandomMatch {

    private static final int MOST_HURT = 3;

    private final SplittableRandom random;
    private final OverCalculator overs;
    private final InningsCalculator.Captains captains =
            InningsCalculator.Captains.both(new UserCaptain(new RulebookCaptain()));
    /** The chance in a thousand of each kind of thing, which vary from match to match so that some are extreme. */
    private final int wicketsPerThousand;
    private final int extrasPerThousand;
    private final double knockRisk;
    private final boolean landed;
    private Match match;

    public RandomMatch(long seed) {
        this.random = new SplittableRandom(seed);
        this.wicketsPerThousand = pick(5, 30, 60, 200, 500);
        this.extrasPerThousand = pick(0, 30, 100, 300);
        this.knockRisk = pick(0, 0, 5, 40) / 1000.0;
        this.landed = random.nextInt(4) == 0;
        this.overs = new OverCalculator(balls(), Fielding.seeded(random.split()), Umpiring.seeded(random.split()),
                Delivering.seeded(random.split()),
                Strokeplay.seeded(random.split()), Knocks.seeded(random.split()), Fumbling.seeded(random.split()),
                Variations.forMatch(seed), Improvising.forMatch(seed),
                // Often enough to see them all, as in life hardly any of these matches would have one
                RareLaws.seeded(random.split(), pick(0, 50, 500)));
        this.match = start(seed);
    }

    public Match match() {
        return match;
    }

    /**
     * Carries on with a copy of the match, e.g. one that has been saved and loaded.
     */
    public void continueWith(Match copy) {
        this.match = copy;
    }

    public SplittableRandom random() {
        return random;
    }

    /**
     * Does the next thing: starts an innings, makes the decision an over is waiting on, declares or bowls an over.
     *
     * @return whether there was anything left to do
     */
    public boolean step() {
        if (match.isComplete()) {
            return false;
        }
        Innings innings = match.getLatestInnings();
        if (innings == null || innings.getStatus() == InningsStatus.COMPLETE) {
            startInnings();
            return true;
        }
        // No more knocks once many are hurt: at these odds a side could be left with nobody fit to bowl, which a
        // career's, hundreds of times smaller, won't do
        InningsCalculator calculator = new InningsCalculator(overs)
                .knocking(match.injured().size() < MOST_HURT ? knockRisk : 0)
                .replacingFrom(match.reservesLeft());
        if (landed) {
            // As the app does, so that balls have trajectories and shots, and the captain sets fields
            calculator = calculator.on(PitchInPlay.of(match)).settingFields(MatchStage.of(match));
        }
        int before = innings.getOvers().size();
        OverOutcome outcome = innings.getPartOver() != null ? decide(calculator, innings) : bowl(calculator, innings);
        assertFalse(outcome instanceof OverOutcome.Rejected, outcome::toString);
        // What the app does after an over (see MatchService)
        if (innings.getOvers().size() > before) {
            if (random.nextInt(100) == 0 && match.injured().size() < MOST_HURT) {
                innings.injure(innings.getOvers().getLast().bowler());
            }
            if (outcome instanceof OverOutcome.Bowled) {
                if (match.type().isMultiDay()) {
                    innings.cutShort(match.oversAvailableToLatestInnings());
                } else {
                    match.applyRain();
                }
            }
        }
        return true;
    }

    private OverOutcome decide(InningsCalculator calculator, Innings innings) {
        PartOver partOver = innings.getPartOver();
        if (partOver.awaitingReview()) {
            return calculator.decideReview(innings, random.nextBoolean(), captains, match.pitch(), workload(),
                    match.weatherNow());
        }
        if (partOver.awaitingReplacement() != null) {
            List<Player> bench = innings.bench(match.reservesLeft().of(innings.battingSide(partOver)), partOver);
            if (!bench.isEmpty()) {
                return calculator.replaceConcussed(innings, any(bench), captains, match.pitch(), workload(),
                        match.weatherNow());
            }
        }
        return calculator.sendInBatter(innings, any(innings.yetToBat()), any(List.of(BattingAggression.values())),
                captains, match.pitch(), workload(), match.weatherNow());
    }

    private OverOutcome bowl(InningsCalculator calculator, Innings innings) {
        if (innings.canDeclare() && random.nextInt(150) == 0) {
            return calculator.declare(innings);
        }
        Player previous = innings.getOvers().isEmpty() ? null : innings.getOvers().getLast().bowler();
        Team side = innings.getBowlingTeam();
        List<Player> eligible = side.players().stream()
                .filter(p -> !p.equals(previous) && !p.equals(side.wicketkeeper())
                        && !innings.hasBowledOutAllowance(p) && !innings.isTooHurtToBowl(p))
                .toList();
        Player bowler = any(eligible);
        if (random.nextInt(20) == 0) {
            innings.setField(new FieldSetting(FieldPreset.STANDARD.field(innings.phase(),
                    bowler.bowlingAttributes().style()).thinnedTo(side.fielders()), FieldPreset.STANDARD, false));
        }
        if (random.nextInt(50) == 0 && innings.getField().isPresent()) {
            innings.keepField(bowler, innings.getField().get());
        }
        return calculator.calculateNextOver(innings, bowler, captains, match.pitch(), workload(), match.weatherNow());
    }

    private Workload workload() {
        return Workload.of(match);
    }

    /**
     * Starts the next innings as {@code MatchSetup} does.
     */
    private void startInnings() {
        Team due = match.nextBattingTeam();
        Team batting = match.asItStands(due != null ? due
                : random.nextBoolean() ? match.playerTeam() : match.opposingTeam());
        Team bowling = match.asItStands(
                batting.equals(match.playerTeam()) ? match.opposingTeam() : match.playerTeam());
        Innings innings = new Innings(bowling, batting, _ -> false, match.type()).comingAfter(match);
        if (match.isFinalInningsNext()) {
            innings.setRunsToWin(match.type().isMultiDay()
                    ? match.runsFor(bowling) - match.runsFor(batting) + 1 : match.target());
        }
        innings.setMaxOvers(match.maxOversForNextInnings());
        match.injured().stream().filter(bowling.players()::contains).forEach(innings::injure);
        if (match.canForfeit(batting) && random.nextInt(4) == 0) {
            innings.forfeit();
        }
        match = match.withInnings(innings);
    }

    private Match start(long seed) {
        MatchType type = any(List.of(MatchType.TEST, MatchType.FOUR_DAY, MatchType.FIFTY_OVER,
                MatchType.TWENTY_OVER, MatchType.T10, MatchType.HUNDRED,
                MatchType.limitedOvers(random.nextInt(MatchType.FEWEST_SET_OVERS, MatchType.MOST_SET_OVERS + 1))));
        // Some sides are short of players, drawn apart so that every seed's match is otherwise as it was
        SplittableRandom sizes = new SplittableRandom(seed ^ 0x5110127L);
        Team home = team("H", 1, size(sizes));
        Team away = team("A", 2, size(sizes));
        Reserves reserves = new Reserves(Map.of(home.id(), reserves("HR"), away.id(), reserves("AR")));
        List<Stoppage> stoppages = new ArrayList<>();
        if (random.nextInt(3) == 0) {
            int from = random.nextInt(2) == 0 ? 0 : random.nextInt(1, 30);
            for (int i = random.nextInt(1, 4); i > 0; i--) {
                Stoppage stoppage = new Stoppage(any(List.of(Stoppage.Cause.values())), from,
                        random.nextInt(1, type.isMultiDay() ? 120 : 12));
                stoppages.add(stoppage);
                from = stoppage.end() + random.nextInt(1, 40);
            }
        }
        MatchWeather weather = new MatchWeather(
                IntStream.range(0, type.pitchDays()).mapToObj(_ -> any(List.of(Weather.Sky.values()))).toList(),
                random.nextBoolean(), stoppages);
        Team winner = random.nextBoolean() ? home : away;
        return new Match(seed, ImmutableList.of(), home, away, type,
                new Toss(any(List.of(Toss.Coin.values())), winner, random.nextBoolean() ? home : away), weather,
                PitchSurface.NEUTRAL, MatchFitness.NONE, MatchGround.NEUTRAL, Category.MEN, reserves);
    }

    private static int size(SplittableRandom sizes) {
        return sizes.nextInt(4) == 0 ? sizes.nextInt(Team.FEWEST, Team.FULL) : Team.FULL;
    }

    private static Team team(String name, long id, int size) {
        List<Player> players = IntStream.rangeClosed(1, size)
                .mapToObj(i -> Players.named(name + i).keeper(i == 7).build())
                .toList();
        return new Team(players, name, id, players.get(6));
    }

    private List<Player> reserves(String name) {
        return IntStream.rangeClosed(1, random.nextInt(3))
                .mapToObj(i -> Players.named(name + i).build())
                .toList();
    }

    /**
     * Balls that take no notice of who bowls or bats, but can be anything a calculator may give.
     */
    private BallCalculator balls() {
        return delivery -> {
            if (random.nextInt(1000) < wicketsPerThousand) {
                return wicket(delivery);
            }
            if (random.nextInt(1000) < extrasPerThousand) {
                Extra extra = any(List.of(Extra.values()));
                int runs = extra == Extra.NO_BALL ? 1 + any(List.of(0, 0, 1, 2, 4, 6))
                        : 1 + any(List.of(0, 0, 0, 1, 2, 3, 4));
                return BallResult.extra(extra, runs, delivery.batter());
            }
            return new BallResult(any(List.of(0, 0, 0, 1, 1, 2, 3, 4, 6)), false, delivery.batter(), null);
        };
    }

    private BallResult wicket(Delivery delivery) {
        WicketType type = any(List.of(WicketType.values()));
        return type == WicketType.RUN_OUT
                ? BallResult.runOut(random.nextInt(3), delivery.batter(), random.nextBoolean())
                : new BallResult(0, true, delivery.batter(), type);
    }

    private int pick(int... choices) {
        return choices[random.nextInt(choices.length)];
    }

    private <T> T any(List<T> choices) {
        return choices.get(random.nextInt(choices.size()));
    }
}
