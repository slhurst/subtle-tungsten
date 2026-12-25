package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.engine.FieldPlacement;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.engine.moment.Stakes;
import org.merrihurst.subtletungsten.engine.moment.RecordReach;
import org.merrihurst.subtletungsten.engine.moment.RecordBars;
import org.merrihurst.subtletungsten.engine.moment.Occasion;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.api.dto.toclient.PlayControls;
import org.merrihurst.subtletungsten.engine.InningsCalculator;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.OverCalculator;
import org.merrihurst.subtletungsten.engine.TestCaptains;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.engine.mind.Captain;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.model.field.FieldReading;
import org.merrihurst.subtletungsten.engine.mind.MatchMinds;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

class InningsViewTest {

    private final Team you = team("You", 1);
    private final Team them = team("Them", 2);

    private static Team team(String name, long id) {
        return Teams.numbered(name, id, name, (i, b) -> b.keeper(i == 1));
    }

    private static Innings innings(Team batting, Team bowling) {
        return new Innings(bowling, batting, overs -> false, MatchType.TEST);
    }

    /**
     * @param complete whether the side declares on that score, or is still batting
     */
    private static Innings innings(Team batting, Team bowling, int runs, boolean complete) {
        InningsFixtures.Builder innings = InningsFixtures.innings(batting, bowling, MatchType.TEST).runs(runs);
        return complete ? innings.declared().build() : innings.inProgress().build();
    }

    private Match match(Innings... inningses) {
        return new Match(1, ImmutableList.copyOf(inningses), you, them, MatchType.TEST);
    }

    private static BallResult ball(int runs, Player batter) {
        return new BallResult(runs, false, batter, null);
    }

    private static Captain captainChoosing(Player bowler) {
        // Goes by the rules for everything else, such as which ball is in use
        return new RulebookCaptain() {
            @Override
            public Player chooseBowler(Innings innings, MatchStage stage) {
                return bowler;
            }

            @Override
            public void instructBatters(Innings innings, int lead) {
            }
        };
    }

    @Test
    void noWarningWhenLevelOrAhead() {
        assertNull(InningsView.declareWarning(match(innings(you, them, 120, false))),
                "nobody has a lead in the first innings of the match");
        assertNull(InningsView.declareWarning(match(innings(them, you, 300, true), innings(you, them, 300, false))));
        assertNull(InningsView.declareWarning(match(innings(them, you, 300, true), innings(you, them, 301, false))));
    }

    @Test
    void behindOnFirstInningsHandsTheOtherSideALead() {
        String warning = InningsView.declareWarning(match(innings(them, you, 300, true), innings(you, them, 299, false)));
        assertEquals("You're 1 run behind on first innings. If you declare now, Them will start their second innings 1 run ahead.",
                warning);
    }

    @Test
    void farEnoughBehindOnFirstInningsRisksTheFollowOn() {
        assertEquals("You're 200 runs behind on first innings. If you declare now, Them can make you follow on.",
                InningsView.declareWarning(match(innings(them, you, 400, true), innings(you, them, 200, false))));
        assertEquals("You're 199 runs behind on first innings. If you declare now, Them will start their second innings 199 runs ahead.",
                InningsView.declareWarning(match(innings(them, you, 400, true), innings(you, them, 201, false))));
    }

    @Test
    void declaringBehindWhileFollowingOnLosesByAnInnings() {
        String warning = InningsView.declareWarning(match(
                innings(them, you, 400, true), innings(you, them, 150, true), innings(you, them, 100, false)));
        assertEquals("You're 150 runs behind. Declaring now loses the match: Them win by an innings and 150 runs.", warning);
    }

    @Test
    void behindInTheSecondInningsLosesByAnInnings() {
        String warning = InningsView.declareWarning(match(
                innings(you, them, 200, true), innings(them, you, 400, true), innings(you, them, 150, false)));
        assertEquals("You're 50 runs behind. Declaring now loses the match: Them win by an innings and 50 runs.", warning);
    }

    @Test
    void countsEachBattersRunsIncludingAnOverStoppedPartWay() {
        Innings innings = innings(you, them);
        Player first = you.players().get(0);
        Player second = you.players().get(1);
        Player bowler = them.players().get(10);
        innings.addOver(new Over(bowler, ImmutableList.of(ball(1, first), ball(4, second), ball(2, second), ball(1, second),
                ball(0, first), ball(1, first)), first, second));
        innings.setPartOver(new PartOver(them.players().get(9), ImmutableList.of(ball(3, first),
                new BallResult(0, true, second, WicketType.BOWLED)), null, first));
        assertEquals(5, InningsView.runsScored(innings, first), "1, 0 and 1, then 3 in the over stopped for a batter");
        assertEquals(7, InningsView.runsScored(innings, second));
        assertEquals(0, InningsView.runsScored(innings, you.players().get(10)), "batters yet to bat are on 0");
    }

    @Test
    void extrasAreShownInTheOverButArentTheBattersRuns() {
        Innings innings = innings(you, them);
        Player first = you.players().get(0);
        Player second = you.players().get(1);
        innings.addOver(new Over(them.players().get(10), ImmutableList.of(BallResult.extra(Extra.WIDE, 1, first),
                BallResult.extra(Extra.NO_BALL, 5, first), BallResult.extra(Extra.LEG_BYE, 1, first), ball(0, second),
                ball(0, second), ball(0, second), ball(0, second), ball(4, second)), second, first));
        InningsView view = InningsView.of(match(innings), new RulebookCaptain());
        assertEquals(List.of("1wd", "5nb", "1lb", ".", ".", ".", ".", "4"), view.thisOver());
        assertEquals(4, InningsView.runsScored(innings, first), "only the four off the no-ball");
        assertEquals(11, view.runs());
        assertEquals(new Scorecard.Extras(3, "lb 1, w 1, nb 1"), view.toMatchState().scorecard().extras());
    }

    @Test
    void aWicketThatStopsTheOverOffersTheBattersStillToCome() {
        Innings innings = innings(you, them);
        Player out = you.players().get(0);
        Player bowler = them.players().get(10);
        innings.setPartOver(new PartOver(bowler, ImmutableList.of(ball(4, out), new BallResult(0, true, out, WicketType.BOWLED)),
                null, you.players().get(1)));
        InningsView view = InningsView.of(match(innings), new RulebookCaptain());
        assertNull(view.striker());
        assertEquals(bowler, view.nextBowler(), "the bowler finishes the over");
        assertEquals(List.of("4", "W"), view.thisOver());

        MatchState state = view.toMatchState();
        assertTrue(state.needsBatter());
        assertEquals(bowler.bowlingAttributes().overallRating(), state.nextBowlerAbility());
        assertNull(state.striker());
        assertEquals("You1 b Them11 4", state.wicket());
        assertEquals(9, state.batterChoices().size());
        assertEquals(new MatchState.Candidate("You3", "Right-handed"), state.batterChoices().getFirst());
        assertFalse(state.canDeclare(), "not mid-over");
        assertNull(state.declareWarning());
    }

    @Test
    void aRunOutCanLeaveTheNonStrikersEndEmpty() {
        Innings innings = innings(you, them);
        Player striker = you.players().get(0);
        Player nonStriker = you.players().get(1);
        Player bowler = them.players().get(10);
        // The non-striker is run out going for a second run, after the batters had crossed for the first
        innings.setPartOver(new PartOver(bowler, ImmutableList.of(BallResult.runOut(1, striker, true)
                .withNonStriker(nonStriker).withFielder(bowler)), striker, null));
        InningsView view = InningsView.of(match(innings), new RulebookCaptain());
        assertEquals(List.of("1W"), view.thisOver(), "the completed run is shown with the wicket");

        MatchState state = view.toMatchState();
        assertTrue(state.needsBatter());
        assertEquals(striker.name(), state.striker());
        assertNull(state.nonStriker());
        assertEquals("You2 run out (Them11) 0", state.wicket());
        assertEquals(9, state.batterChoices().size(), "the non-striker out has batted");
    }

    private static String name(MatchState.AtCrease batter) {
        return batter == null ? null : batter.name();
    }

    @Test
    void nothingBowledLeavesNothingToReplay() {
        assertEquals(List.of(), InningsView.replayBalls(match(innings(you, them))));
    }

    @Test
    void eachBallCarriesTheScoreAndTheBattersAfterIt() {
        Innings innings = innings(you, them);
        Player first = you.players().get(0);
        Player second = you.players().get(1);
        Player bowler = them.players().get(10);
        BallResult dot = ball(0, first).withNonStriker(second);
        innings.addOver(new Over(them.players().get(9), ImmutableList.of(ball(4, first).withNonStriker(second),
                dot, dot, dot, dot, dot), second, first));
        innings.addOver(new Over(bowler, ImmutableList.of(
                BallResult.extra(Extra.WIDE, 1, second).withNonStriker(first),
                ball(1, second).withNonStriker(first),
                BallResult.extra(Extra.NO_BALL, 3, first).withNonStriker(second),
                dot, dot, dot, dot,
                ball(1, first).withNonStriker(second)), first, second));

        List<MatchState.Ball> balls = InningsView.replayBalls(match(innings));
        assertEquals(List.of(1, 1, 2, 2, 3, 4, 5, 6), balls.stream().map(MatchState.Ball::ball).toList(),
                "wides and no-balls are bowled again under the same number");
        assertEquals(List.of("1", "1.1", "1.1", "1.2", "1.3", "1.4", "1.5", "2"),
                balls.stream().map(MatchState.Ball::overs).toList());
        assertEquals(List.of(5, 6, 9, 9, 9, 9, 9, 10), balls.stream().map(MatchState.Ball::runs).toList());
        assertTrue(balls.stream().allMatch(b -> b.over() == 2 && b.bowler().equals(bowler.name())));
        assertEquals(new MatchState.AtCrease(second.name(), "Right-handed", 0, 0, BattingAggression.NEUTRAL),
                balls.get(0).striker(), "a wide isn't faced");
        assertEquals(new MatchState.AtCrease(first.name(), "Right-handed", 4, 6, BattingAggression.NEUTRAL),
                balls.get(1).striker(), "a single changes the strike");
        assertEquals(second.name(), name(balls.get(1).nonStriker()));
        assertEquals(first.name(), name(balls.get(2).striker()), "two run off a no-ball keep the strike");
        assertEquals(6, balls.get(2).striker().score(), "the runs beyond the penalty are the batter's");
        assertEquals(second.name(), name(balls.getLast().striker()),
                "straight after the last ball, before the ends change for the next over");
        assertEquals(first.name(), name(balls.getLast().nonStriker()));
        assertEquals(Commentator.annotate(balls, Commentator.commentary(match(innings))),
                InningsView.of(match(innings), new RulebookCaptain()).toMatchState().balls());
    }

    @Test
    void aRunOutOfTheNonStrikerLeavesTheirEndEmptyUntilTheNewBatterComes() {
        Innings innings = innings(you, them);
        Player striker = you.players().get(0);
        Player nonStriker = you.players().get(1);
        Player incoming = you.players().get(2);
        Player bowler = them.players().get(10);
        // Run out going for a second, after the batters had crossed for the first
        BallResult runOut = BallResult.runOut(1, striker, true).withNonStriker(nonStriker).withFielder(them.players().get(3));
        innings.setPartOver(new PartOver(bowler, ImmutableList.of(runOut), striker, null));

        MatchState.Ball stopped = InningsView.replayBalls(match(innings)).getFirst();
        assertEquals("1W", stopped.symbol());
        assertTrue(stopped.wicket());
        assertEquals(nonStriker.name(), stopped.dismissed());
        assertEquals("run out (Them4)", stopped.dismissal());
        assertEquals("Them4", stopped.fielder());
        assertEquals(1, stopped.wickets());
        assertEquals(striker.name(), name(stopped.striker()));
        assertNull(stopped.nonStriker());

        // The new batter comes in at the empty end and the over resumes
        innings.setPartOver(new PartOver(bowler, ImmutableList.of(runOut, ball(0, striker).withNonStriker(incoming)),
                striker, incoming));
        List<MatchState.Ball> resumed = InningsView.replayBalls(match(innings));
        assertEquals(incoming.name(), name(resumed.get(0).nonStriker()), "who was in for the next ball");
        assertEquals(2, resumed.get(1).ball());
        assertNull(resumed.get(1).dismissed());
        assertNull(resumed.get(1).fielder());
    }

    @Test
    void aWicketOffTheLastBallBringsTheNewBatterToTheEndLeftEmpty() {
        Player first = you.players().get(0);
        Player second = you.players().get(1);
        Player incoming = you.players().get(2);
        Player bowler = them.players().get(10);
        BallResult dot = ball(0, first).withNonStriker(second);

        Innings bowled = innings(you, them);
        bowled.addOver(new Over(bowler, ImmutableList.of(dot, dot, dot, dot, dot,
                new BallResult(0, true, first, WicketType.BOWLED).withNonStriker(second)), second, incoming));
        MatchState.Ball last = InningsView.replayBalls(match(bowled)).getLast();
        assertEquals(incoming.name(), name(last.striker()));
        assertEquals(second.name(), name(last.nonStriker()));
        assertNull(last.fielder());

        Innings runOut = innings(you, them);
        runOut.addOver(new Over(bowler, ImmutableList.of(dot, dot, dot, dot, dot,
                BallResult.runOut(0, first, true).withNonStriker(second)), incoming, first));
        last = InningsView.replayBalls(match(runOut)).getLast();
        assertEquals(first.name(), name(last.striker()));
        assertEquals(incoming.name(), name(last.nonStriker()));
    }

    /**
     * @return the last ball replayed after the engine bowls an over of dots ending in {@code last}, or just
     * {@code last} if it wins the match
     */
    private MatchState.Ball lastBallBowled(Integer runsToWin, Function<Player, BallResult> last) {
        Innings innings = innings(you, them);
        innings.setRunsToWin(runsToWin);
        AtomicInteger bowled = new AtomicInteger(runsToWin == null ? 0 : 5);
        new InningsCalculator(new OverCalculator(d ->
                bowled.incrementAndGet() < 6 ? ball(0, d.batter()) : last.apply(d.batter())))
                .calculateNextOver(innings, them.players().get(10), TestCaptains.COMPUTER, PitchAttributes.MIDWAY,
                        Workload.NONE, Weather.NEUTRAL);
        return InningsView.replayBalls(match(innings)).getLast();
    }

    @Test
    void theBattersAfterAnOversLastBallMatchHowTheEngineRanIt() {
        Player first = you.players().get(0);
        Player second = you.players().get(1);

        MatchState.Ball runOut = lastBallBowled(null, batter -> BallResult.runOut(1, batter, false));
        assertEquals(second.name(), name(runOut.striker()), "the batters crossed for the completed run");
        assertEquals(you.players().get(2).name(), name(runOut.nonStriker()), "the new batter takes the end of the one out");

        // The non-striker, who had crossed to the striker's end for the first run, is run out going for a second
        MatchState.Ball nonStrikerRunOut = lastBallBowled(null, batter -> BallResult.runOut(1, batter, true));
        assertEquals(you.players().get(2).name(), name(nonStrikerRunOut.striker()));
        assertEquals(first.name(), name(nonStrikerRunOut.nonStriker()));

        MatchState.Ball legBye =lastBallBowled(null, batter -> BallResult.extra(Extra.LEG_BYE, 1, batter));
        assertEquals(second.name(), name(legBye.striker()));
        assertEquals(first.name(), name(legBye.nonStriker()));

        MatchState.Ball winningNoBall = lastBallBowled(1, batter -> BallResult.extra(Extra.NO_BALL, 2, batter));
        assertEquals(second.name(), name(winningNoBall.striker()), "one run was run besides the penalty");
        assertEquals(first.name(), name(winningNoBall.nonStriker()));
    }

    @Test
    void aWicketOffTheSixthBallReplaysTheSameBeforeAndAfterTheNewBatterComesIn() {
        Innings innings = innings(you, them);
        AtomicInteger bowled = new AtomicInteger();
        InningsCalculator calculator = new InningsCalculator(new OverCalculator(d -> bowled.incrementAndGet() < 6
                ? ball(0, d.batter()) : BallResult.runOut(1, d.batter(), false)));

        calculator.calculateNextOver(innings, them.players().get(10), TestCaptains.USER_BATTING, PitchAttributes.MIDWAY,
                Workload.NONE, Weather.NEUTRAL);
        MatchState.Ball stopped = InningsView.replayBalls(match(innings)).getLast();
        calculator.sendInBatter(innings, you.players().get(2), null, TestCaptains.USER_BATTING, PitchAttributes.MIDWAY,
                Workload.NONE, Weather.NEUTRAL);
        MatchState.Ball finished = InningsView.replayBalls(match(innings)).getLast();

        assertEquals(1, innings.getOvers().size(), "there was nothing left to bowl");
        assertEquals(you.players().get(1).name(), name(stopped.striker()));
        assertEquals(name(stopped.striker()), name(finished.striker()), "before the ends change for the next over");
        assertNull(stopped.nonStriker());
        assertEquals(you.players().get(2).name(), name(finished.nonStriker()));
    }

    @Test
    void whenTheUserIsBowlingTheyChooseFromEveryoneButTheKeeper() {
        Innings innings = innings(them, you);
        InningsView view = InningsView.of(match(innings), new RulebookCaptain());
        assertFalse(view.playerBatting());
        assertNull(view.nextBowler());
        assertNull(view.defaultBowler(), "nobody has bowled from this end yet");
        assertEquals(10, view.controls().bowlers().size());
        assertTrue(view.controls().bowlers().stream().noneMatch(b -> b.name().equals(you.wicketkeeper().name())));
        assertNull(view.toMatchState().nextBowler());
    }

    @Test
    void theNextBowlerForEitherSideCanBeABowlingChange() {
        Player batter = them.players().get(0);
        List<BallResult> expensive = List.of(ball(6, batter), ball(6, batter), ball(4, batter), ball(0, batter),
                ball(0, batter), ball(0, batter));
        Innings bowling = innings(them, you);
        bowling.addOver(new Over(you.players().get(10), ImmutableList.copyOf(expensive), batter, batter));
        bowling.addOver(new Over(you.players().get(9), ImmutableList.copyOf(expensive), batter, batter));
        PlayControls controls = InningsView.of(match(bowling), captainChoosing(you.players().get(8))).controls();
        assertEquals("You9", controls.suggestedBowler());
        assertEquals("Bowling change: You9 replaces You11", controls.bowlingChange());
        assertEquals("16 off the over", controls.expensiveOver());

        Innings batting = innings(you, them);
        batting.addOver(new Over(them.players().get(10), ImmutableList.copyOf(expensive), you.players().get(0),
                you.players().get(1)));
        batting.addOver(new Over(them.players().get(9), ImmutableList.copyOf(Collections.nCopies(6, ball(0, you.players().get(0)))),
                you.players().get(0), you.players().get(1)));
        controls = InningsView.of(match(batting), captainChoosing(them.players().get(8))).controls();
        assertEquals("Bowling change: Them9 replaces Them11", controls.bowlingChange());
        assertNull(controls.expensiveOver());
    }

    @Test
    void aBowlerWhoHasBowledOutIsNotOfferedFirst() {
        Innings innings = new Innings(you, them, overs -> false, MatchType.TWENTY_OVER);
        Player first = them.players().get(0);
        Player second = them.players().get(1);
        for (int i = 0; i < 8; i++) {
            Player bowler = you.players().get(i % 2 == 0 ? 10 : 9);
            innings.addOver(new Over(bowler, ImmutableList.of(ball(0, first), ball(0, first), ball(0, first),
                    ball(0, first), ball(0, first), ball(0, first)), second, first));
            Player twoOversAgo = innings.bowlerTwoOversAgo();
            InningsView view = InningsView.of(new Match(1, ImmutableList.of(innings), you, them, MatchType.TWENTY_OVER),
                    new RulebookCaptain());
            // The eighth over is the first bowler's fourth, which is all they get in a T20
            assertEquals(i < 7 ? twoOversAgo : null, view.defaultBowler(), "after " + (i + 1) + " overs");
        }
    }

    @Test
    void eachReplayedBallSaysWhatMomentItIs() {
        Innings innings = innings(you, them);
        Player first = you.players().get(0);
        Player second = you.players().get(1);
        innings.setPartOver(new PartOver(them.players().get(10), ImmutableList.of(
                ball(0, first).withNonStriker(second), ball(4, first).withNonStriker(second),
                new BallResult(0, true, first, WicketType.BOWLED).withNonStriker(second)), null, second));

        List<MatchState.Ball> balls = InningsView.replayBalls(match(innings));
        assertNull(balls.get(0).moment(), "a dot ball is no moment");
        assertEquals("FOUR", balls.get(1).moment().kind());
        assertEquals("WICKET", balls.get(2).moment().kind());
        assertTrue(balls.get(1).moment().weight() < balls.get(2).moment().weight());
        assertEquals(balls, InningsView.of(match(innings), new RulebookCaptain()).toMatchState().balls().stream()
                .map(b -> b.withCommentary(null)).toList(), "the page is sent them");
    }

    @Test
    void eachReplayedBallSaysWhatRecordsItBroke() {
        Innings innings = innings(you, them);
        Player first = you.players().get(0);
        Player second = you.players().get(1);
        innings.setPartOver(new PartOver(them.players().get(10), ImmutableList.of(
                ball(4, first).withNonStriker(second), ball(4, first).withNonStriker(second)), null, second));
        RecordBars low = new RecordBars(5, 0, 0, List.of(), 0);
        Occasion occasion = new Occasion(Occasion.PLAIN.ground(), null, null, false, Stakes.NONE, low,
                List.of(new RecordReach("Kent's", "four-day", RecordReach.Side.PLAYER, false, low)));

        List<MatchState.Ball> balls = InningsView.replayBalls(match(innings), occasion);

        assertNull(balls.get(0).records());
        assertEquals(List.of(first.name() + " goes past Kent's highest four-day score"), balls.get(1).records());
        assertNull(InningsView.replayBalls(match(innings)).get(1).records(), "only a career has records to break");
    }

    @Test
    void aBallWaitingOnAReviewTellsOfNoRecord() {
        Innings innings = innings(you, them);
        Player first = you.players().get(0);
        Player second = you.players().get(1);
        innings.setPartOver(new PartOver(them.players().get(10), ImmutableList.of(ball(6, first).withNonStriker(second)
                .withAppeal(Appeal.pending(WicketType.CAUGHT, them.players().get(1), false, false, 10))), null, second));
        RecordBars low = new RecordBars(5, 0, 0, List.of(), 0);
        Occasion occasion = new Occasion(Occasion.PLAIN.ground(), null, null, false, Stakes.NONE, low,
                List.of(new RecordReach("Kent's", "four-day", RecordReach.Side.PLAYER, false, low)));

        assertNull(InningsView.replayBalls(match(innings), occasion).getFirst().records());
    }

    @Test
    void eachReplayedBallHasEveryKeyThePageReads() {
        JsonNode ball = JsonMapper.builder().build()
                .valueToTree(InningsView.replayBalls(match(innings(you, them, 6, false))).getFirst());
        assertTrue(ball.propertyNames().containsAll(List.of("over", "ball", "bowler", "batter", "symbol", "wicket",
                "dismissed", "dismissal", "fielder", "runs", "wickets", "overs", "striker", "nonStriker", "shot",
                "moment")), ball::toString);
        JsonNode six = JsonMapper.builder().build()
                .valueToTree(InningsView.replayBalls(match(innings(you, them, 6, false))).getLast());
        assertTrue(six.get("moment").propertyNames().containsAll(List.of("kind", "weight")), six::toString);
        assertTrue(ball.get("striker").propertyNames().containsAll(List.of("name", "hand", "score", "ballsFaced",
                "aggression")), ball::toString);
        assertTrue(ball.get("shot").propertyNames().containsAll(List.of("bearing", "reach", "aerial", "region")),
                ball::toString);
    }

    @Test
    void theReplyCarriesTheRequiredRateWhileChasing() {
        Match match = new Match(1, ImmutableList.of(
                InningsFixtures.innings(you, them, MatchType.TWENTY_OVER).runs(150).wickets(6).build(),
                InningsFixtures.innings(them, you, MatchType.TWENTY_OVER).runs(50).wickets(1).overs(10).inProgress().build()),
                you, them, MatchType.TWENTY_OVER);
        // 101 needed from the 10 overs left: 10.10 an over
        MatchState state = InningsView.of(match, new RulebookCaptain()).toMatchState();
        assertEquals("10.10", state.requiredRunRate());

        JsonNode json = JsonMapper.builder().build().valueToTree(state);
        assertEquals("10.10", json.get("requiredRunRate").asString());
    }

    /** The keys app.js and replay.js read from each reply. Their order doesn't matter, but they must all be there */
    @Test
    void theReplyHasEveryKeyThePageReads() {
        Innings innings = innings(you, them);
        JsonNode json = JsonMapper.builder().build()
                .valueToTree(InningsView.of(match(innings), new RulebookCaptain()).toMatchState());
        Set<String> keys = new HashSet<>(json.propertyNames());
        assertTrue(keys.containsAll(Set.of("balls", "batterChoices", "canDeclare", "day", "declareWarning", "defaultBowler", "error",
                "inningsComplete", "intervalTitle", "matchId", "needsBatter", "nextBowler", "nextBowlerType", "nextBowlerAbility", "nextBreak",
                "nonStriker", "nonStrikerAggression", "nonStrikerHand", "nonStrikerScore", "overs", "resumeLabel", "runs",
                "saveWarning", "scorecard", "striker", "strikerAggression", "strikerHand", "strikerScore", "summary", "thisOver", "wicket",
                "wickets")), keys::toString);
    }

    @Test
    void aFieldIsPlacedAsTheBatterSeesItAndSaysIfItWasAdjusted() {
        Field field = FieldPreset.ATTACKING.field(InningsPhase.NONE, BowlingStyle.FAST);
        FieldPlacement nobody = new FieldPlacement(field, java.util.Map.of());
        MatchState.FieldView left = FieldViews.view(new FieldSetting(field, FieldPreset.ATTACKING), nobody,
                BattingHand.LEFT);
        assertEquals("Attacking", left.label());
        assertEquals(360 - 163, left.fielders().getFirst().bearing());
        Field moved = field.move(Position.GULLY, Position.DEEP_POINT);
        assertEquals("Custom (from Attacking)", FieldViews.view(new FieldSetting(moved, FieldPreset.ATTACKING),
                nobody, BattingHand.RIGHT).label());
        assertEquals("Custom", FieldViews.view(new FieldSetting(moved, null), nobody,
                BattingHand.RIGHT).label());
    }

    @Test
    void theNextFieldSaysWhatTheStrikerMakesOfIt() {
        Innings innings = InningsFixtures.innings(you, them, MatchType.TEST).overs(10).inProgress().build();
        Player bowler = innings.getBowlingTeam().players().getLast();
        Player striker = innings.nextStriker();
        FieldSetting defensive = new FieldSetting(FieldPreset.DEFENSIVE.field(InningsPhase.NONE,
                bowler.bowlingAttributes().style()), FieldPreset.DEFENSIVE);
        assertEquals(striker.name() + " is working the singles against the spread field",
                InningsView.view(innings, defensive, bowler).reading());
        FieldSetting standard = new FieldSetting(FieldPreset.STANDARD.field(InningsPhase.NONE,
                bowler.bowlingAttributes().style()), FieldPreset.STANDARD);
        assertNull(InningsView.view(innings, standard, bowler).reading());
        assertNull(FieldViews.reading(innings, defensive, bowler, null), "nobody is in to read it");
    }

    @Test
    void aBallsFieldSaysNothingOfWhatWasMadeOfIt() {
        Field field = FieldPreset.DEFENSIVE.field(InningsPhase.NONE, BowlingStyle.FAST);
        assertNull(FieldViews.view(new FieldSetting(field, FieldPreset.DEFENSIVE),
                new FieldPlacement(field, java.util.Map.of()), BattingHand.RIGHT).reading());
    }

    @Test
    void thePageReadsTheFieldAsTheStrikersMindDoes() {
        Innings innings = InningsFixtures.innings(you, them, MatchType.TEST).overs(30).inProgress().build();
        Player bowler = innings.getBowlingTeam().players().getLast();
        Player striker = innings.nextStriker();
        Field standard = FieldPreset.STANDARD.field(InningsPhase.NONE, bowler.bowlingAttributes().style());
        for (FieldPreset preset : FieldPreset.values()) {
            Field field = preset.field(InningsPhase.NONE, bowler.bowlingAttributes().style());
            for (BattingAggression instruction : BattingAggression.values()) {
                innings.setAggression(striker, instruction);
                FieldReading engine = MatchMinds.of(innings, innings.getPartOver(), Workload.NONE,
                        new RulebookCaptain(), new RulebookCaptain()).mind(striker).read(field, standard,
                        MatchType.TEST, bowler.bowlingAttributes().speedInMph());
                String page = FieldViews.reading(innings, new FieldSetting(field, preset), bowler, striker);
                assertEquals(engine == FieldReading.NONE ? null : striker.name() + " is " + engine.description(),
                        page, preset + " " + instruction);
            }
        }
    }

    @Test
    void theNextFieldSaysWhenTheStrikerHasBeenRamping() {
        Innings innings = InningsFixtures.innings(you, them, MatchType.TWENTY_OVER).overs(10).inProgress().build();
        Player bowler = innings.getBowlingTeam().players().getLast();
        Player striker = innings.nextStriker();
        BallResult ramped = new BallResult(4, false, striker, null)
                .withShot(new Shot(-140, 100, true, null, ShotKind.RAMP));
        innings.setPartOver(new PartOver(bowler, com.google.common.collect.ImmutableList.of(ramped), striker,
                innings.nextNonStriker()));
        FieldSetting standard = new FieldSetting(FieldPreset.STANDARD.field(innings.phase(),
                bowler.bowlingAttributes().style()), FieldPreset.STANDARD);
        assertEquals(striker.name() + " is looking for the scoop again, having found the rope with it",
                FieldViews.reading(innings, standard, bowler, striker));
    }

    @Test
    void theWindIsDrawnForTheEndEachOverIsBowledFrom() {
        MatchState.WindArrow behind = FieldViews.wind(new Wind(14.4, 0), End.A);
        assertEquals(new MatchState.WindArrow(180, 14), behind);
        assertEquals(new MatchState.WindArrow(0, 14), FieldViews.wind(new Wind(14.4, 0), End.B));
        assertNull(FieldViews.wind(Wind.CALM, End.A));
    }
}
