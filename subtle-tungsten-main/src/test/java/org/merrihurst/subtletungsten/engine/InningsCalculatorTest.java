package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.ball.Pressure;
import org.merrihurst.subtletungsten.engine.ball.BatterState;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.engine.mind.Captain;
import org.merrihurst.subtletungsten.engine.mind.Decision;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.engine.mind.UserCaptain;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class InningsCalculatorTest {

    private final Team batting = team("Bat", 1, false);
    private final Team bowling = team("Bowl", 2, true);
    private final Player bowler1 = bowling.players().get(9);
    private final Player bowler2 = bowling.players().get(10);
    private final Player keeper = bowling.wicketkeeper();

    /** Every ball is a single unless the test says otherwise. */
    private BallCalculator ballCalculator = d -> new BallResult(1, false, d.batter(), null);
    private final List<Player> battersFaced = new ArrayList<>();

    private static Team team(String name, long id, boolean withKeeper) {
        return Teams.numbered(name, id, name, (i, b) -> b.keeper(withKeeper && i == 1));
    }

    private InningsCalculator calculator() {
        BallCalculator recording = d -> {
            battersFaced.add(d.batter());
            return ballCalculator.calculateBall(d);
        };
        return new InningsCalculator(new OverCalculator(recording));
    }

    private Innings innings(MatchType type) {
        return new Innings(bowling, batting, overs -> false, type);
    }

    /**
     * Bowls the next over with the computer captaining both sides, so it never stops for a batter to be chosen.
     */
    private static OverOutcome over(InningsCalculator calculator, Innings innings, Player bowler) {
        return calculator.calculateNextOver(innings, bowler, TestCaptains.COMPUTER, PitchAttributes.MIDWAY,
                Workload.NONE, Weather.NEUTRAL);
    }

    /**
     * Bowls the next over at the user's side, so it stops for them to choose who goes in next.
     */
    private static OverOutcome overAtUser(InningsCalculator calculator, Innings innings, Player bowler) {
        return calculator.calculateNextOver(innings, bowler, TestCaptains.USER_BATTING, PitchAttributes.MIDWAY,
                Workload.NONE, Weather.NEUTRAL);
    }

    /**
     * Sends in the user's choice of batter, then bowls on, stopping again for the user's next choice.
     */
    private static OverOutcome sendIn(InningsCalculator calculator, Innings innings, Player batter) {
        return calculator.sendInBatter(innings, batter, null, TestCaptains.USER_BATTING, PitchAttributes.MIDWAY,
                Workload.NONE, Weather.NEUTRAL);
    }

    @Test
    void openersBatFirst() {
        Innings innings = innings(MatchType.TEST);
        OverOutcome.Bowled bowled = assertInstanceOf(OverOutcome.Bowled.class, over(calculator(), innings, bowler1));
        assertEquals(batting.players().get(0), battersFaced.getFirst());
        assertEquals(batting.players().get(1), battersFaced.get(1));
        assertEquals(1, innings.getOvers().size());
        assertEquals(6, innings.getRuns());
        assertEquals(bowler1, bowled.over().bowler());
    }

    @Test
    void everyBallIsOfTheMatchsCategory() {
        List<Category> categories = new ArrayList<>();
        ballCalculator = d -> {
            categories.add(d.category());
            return new BallResult(1, false, d.batter(), null);
        };
        over(calculator(), innings(MatchType.TWENTY_OVER), bowler1);
        over(calculator().playing(Category.WOMEN), innings(MatchType.TWENTY_OVER), bowler1);

        assertEquals(Collections.nCopies(6, Category.MEN), categories.subList(0, 6));
        assertEquals(Collections.nCopies(6, Category.WOMEN), categories.subList(6, 12));
    }

    @Test
    void batterOnStrikeAtTheEndOfAnOverFacesTheNext() {
        ballCalculator = d -> new BallResult(0, false, d.batter(), null);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        over(calculator, innings, bowler1);
        battersFaced.clear();
        Over over = ((OverOutcome.Bowled) over(calculator, innings, bowler2)).over();
        // Six dots, so the ends swap and the other opener is on strike
        assertEquals(batting.players().get(1), battersFaced.getFirst());
        // ...and after another six dots they swap back
        assertEquals(batting.players().get(0), over.nextOverStriker());
        assertEquals(batting.players().get(1), over.nextOverNonStriker());
    }

    @Test
    void eachBatterCountsTheBallsTheyHaveFacedAcrossOversAndStoppages() {
        Player opener = batting.players().get(0);
        Player newBatter = batting.players().get(5);
        List<Integer> openerFaced = new ArrayList<>();
        List<Integer> newBatterFaced = new ArrayList<>();
        // Dots throughout, so the openers take an over each, until the first opener is out to the eighth ball they face
        ballCalculator = d -> {
            if (d.batter().equals(opener)) openerFaced.add(d.batterState().ballsFaced());
            if (d.batter().equals(newBatter)) newBatterFaced.add(d.batterState().ballsFaced());
            boolean out = d.batter().equals(opener) && d.batterState().ballsFaced() == 7;
            return new BallResult(0, out, d.batter(), out ? WicketType.BOWLED : null);
        };
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        over(calculator, innings, bowler1);
        over(calculator, innings, bowler2);
        assertInstanceOf(OverOutcome.NeedsBatter.class, overAtUser(calculator, innings, bowler1));
        sendIn(calculator, innings, newBatter);
        assertEquals(List.of(0, 1, 2, 3, 4, 5, 6, 7), openerFaced);
        assertEquals(List.of(0, 1, 2, 3), newBatterFaced);
    }

    @Test
    void theBowlerTiresThroughASpellAndStaysAsTiredForTheRestOfAStoppedOver() {
        List<Double> fatigue = new ArrayList<>();
        BallCalculator recordingFatigue = d -> {
            if (d.bowler().equals(bowler1)) fatigue.add(d.fatigue());
            // The first ball of bowler 1's seventh over is a wicket
            boolean out = d.bowler().equals(bowler1) && fatigue.size() == 37;
            return new BallResult(0, out, d.batter(), out ? WicketType.BOWLED : null);
        };
        InningsCalculator calculator = new InningsCalculator(new OverCalculator(recordingFatigue));
        Innings innings = innings(MatchType.TEST);
        for (int i = 0; i < 6; i++) {
            overAtUser(calculator, innings, bowler1);
            overAtUser(calculator, innings, bowler2);
        }
        assertInstanceOf(OverOutcome.NeedsBatter.class,
                overAtUser(calculator, innings, bowler1));
        sendIn(calculator, innings, batting.players().get(5));

        assertEquals(0, fatigue.getFirst(), "fresh for the first over");
        double seventhOver = Workload.NONE.ratingCost(bowler1, innings.getOvers().subList(0, 12));
        assertTrue(seventhOver > 0);
        assertEquals(List.of(seventhOver, seventhOver, seventhOver, seventhOver, seventhOver, seventhOver),
                fatigue.subList(36, 42), "the same for the whole over, before and after the wicket");
    }

    @Test
    void eachBatterKnowsTheirRunsAndTheBallsTheyHaveFacedSinceTheLatestBreak() {
        Player opener = batting.players().get(0);
        List<BatterState> openerStates = new ArrayList<>();
        // The opener hits the first ball of each over they face for four and blocks the rest, so keeps the strike for
        // the whole over; the other opener blocks every ball of theirs
        BallCalculator recordingStates = d -> {
            if (!d.batter().equals(opener)) {
                return new BallResult(0, false, d.batter(), null);
            }
            openerStates.add(d.batterState());
            return new BallResult(d.batterState().ballsFaced() % 6 == 0 ? 4 : 0, false, d.batter(), null);
        };
        InningsCalculator calculator = new InningsCalculator(new OverCalculator(recordingStates));
        Innings innings = innings(MatchType.TEST);
        Workload workload = Workload.freshAtStartOf(MatchType.TEST);
        // A Test breaks for lunch after 30 overs, of which the opener faced 15
        for (int i = 0; i < 16; i++) {
            calculator.calculateNextOver(innings, bowler1, TestCaptains.COMPUTER, PitchAttributes.MIDWAY, workload,
                    Weather.NEUTRAL);
            calculator.calculateNextOver(innings, bowler2, TestCaptains.COMPUTER, PitchAttributes.MIDWAY, workload,
                    Weather.NEUTRAL);
        }

        assertEquals(new BatterState(89, 89, 60), openerStates.get(89), "the last ball before lunch");
        assertEquals(new BatterState(90, 0, 60), openerStates.get(90), "the first ball after lunch");
        assertEquals(new BatterState(91, 1, 64), openerStates.get(91));
    }

    @Test
    void theWeatherIsPassedOnForTheWholeOverAndAfterAWicket() {
        List<Weather> seen = new ArrayList<>();
        BallCalculator recordingWeather = d -> {
            seen.add(d.weather());
            // The third ball of the first over is a wicket
            boolean out = seen.size() == 3;
            return new BallResult(0, out, d.batter(), out ? WicketType.BOWLED : null);
        };
        InningsCalculator calculator = new InningsCalculator(new OverCalculator(recordingWeather));
        Innings innings = innings(MatchType.TWENTY_OVER);
        Weather dew = new Weather(Weather.Sky.OVERCAST, true);
        assertInstanceOf(OverOutcome.NeedsBatter.class,
                calculator.calculateNextOver(innings, bowler1, TestCaptains.USER_BATTING, PitchAttributes.MIDWAY,
                        Workload.NONE, dew));
        calculator.sendInBatter(innings, batting.players().get(5), null, TestCaptains.USER_BATTING,
                PitchAttributes.MIDWAY, Workload.NONE, dew);
        assertEquals(List.of(dew, dew, dew, dew, dew, dew), seen);

        overAtUser(calculator, innings, bowler2);
        assertEquals(Weather.NEUTRAL, seen.getLast(), "with no weather given, it's neutral");
    }

    @Test
    void sameBowlerCannotBowlConsecutiveOvers() {
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        over(calculator, innings, bowler1);
        assertInstanceOf(OverOutcome.Rejected.class, over(calculator, innings, bowler1));
        assertEquals(1, innings.getOvers().size(), "the rejected over shouldn't be bowled");
    }

    @Test
    void wicketkeeperCannotBowl() {
        Innings innings = innings(MatchType.TEST);
        OverOutcome.Rejected rejected = assertInstanceOf(OverOutcome.Rejected.class, over(calculator(), innings,
                keeper));
        assertTrue(rejected.reason().contains("wicketkeeper"));
        assertTrue(innings.getOvers().isEmpty());
    }

    @Test
    void onlyTheFieldingXiCanBowl() {
        Innings innings = innings(MatchType.TEST);
        Player outsider = Players.player("Outsider");
        assertEquals(new OverOutcome.Rejected("Outsider isn't in the Bowl XI! Please choose someone else"),
                over(calculator(), innings, outsider));
        assertInstanceOf(OverOutcome.Rejected.class, over(calculator(), innings, batting.players().get(5)),
                "batters can't bowl at themselves");
        assertTrue(innings.getOvers().isEmpty());
    }

    /** Bowls {@code overs} overs, alternating between the two bowlers, starting with {@code bowler1}. */
    private void alternate(InningsCalculator calculator, Innings innings, int overs) {
        for (int i = 0; i < overs; i++) {
            assertInstanceOf(OverOutcome.Bowled.class, over(calculator, innings, i % 2 == 0 ? bowler1 : bowler2));
        }
    }

    @Test
    void pressureCarriesOnAcrossOversAndStoppages() {
        List<Pressure> pressures = new ArrayList<>();
        BallCalculator recordingPressure = d -> {
            pressures.add(d.pressure());
            // A single off the first ball, then dots, with a wicket off the tenth ball
            int ball = pressures.size();
            boolean out = ball == 10;
            return new BallResult(ball == 1 ? 1 : 0, out, d.batter(), out ? WicketType.BOWLED : null);
        };
        InningsCalculator calculator = new InningsCalculator(new OverCalculator(recordingPressure));
        Innings innings = innings(MatchType.TEST);
        over(calculator, innings, bowler1);
        assertInstanceOf(OverOutcome.NeedsBatter.class, overAtUser(calculator, innings, bowler2));
        sendIn(calculator, innings, batting.players().get(5));
        assertEquals(List.of(new Pressure(0, 0), new Pressure(0, 1), new Pressure(1, 2), new Pressure(2, 3),
                new Pressure(3, 4), new Pressure(4, 5), new Pressure(5, 6), new Pressure(6, 7), new Pressure(7, 8),
                new Pressure(8, 9), new Pressure(9, 0, 0, 1), new Pressure(10, 1, 0, 1)), pressures);
    }

    @Test
    void aT20HasAPowerplayThenTheMiddleOversThenTheDeath() {
        List<InningsPhase> phases = new ArrayList<>();
        BallCalculator recordingPhase = d -> {
            phases.add(d.phase());
            return new BallResult(1, false, d.batter(), null);
        };
        InningsCalculator calculator = new InningsCalculator(new OverCalculator(recordingPhase));
        Innings innings = innings(MatchType.TWENTY_OVER);
        // Five bowlers share the 20 overs, four each
        for (int i = 0; i < 20; i++) {
            over(calculator, innings, bowling.players().get(1 + i % 5));
        }
        List<InningsPhase> byOver = new ArrayList<>();
        for (int over = 0; over < 20; over++) {
            byOver.add(phases.get(over * 6));
        }
        assertEquals(Collections.nCopies(6, InningsPhase.POWERPLAY), byOver.subList(0, 6));
        assertEquals(Collections.nCopies(10, InningsPhase.MIDDLE_OVERS), byOver.subList(6, 16));
        assertEquals(Collections.nCopies(4, InningsPhase.DEATH_OVERS), byOver.subList(16, 20));
    }

    @Test
    void aTestTakesTheSecondNewBallAfterEightyOvers() {
        List<Integer> ballAges = new ArrayList<>();
        BallCalculator recordingBallAge = d -> {
            ballAges.add(d.ballAge());
            return new BallResult(1, false, d.batter(), null);
        };
        alternate(new InningsCalculator(new OverCalculator(recordingBallAge)), innings(MatchType.TEST), 82);
        assertEquals(List.of(0, 0, 0, 0, 0, 0, 1), ballAges.subList(0, 7));
        assertEquals(List.of(79, 0, 1), List.of(ballAges.get(79 * 6), ballAges.get(80 * 6), ballAges.get(81 * 6)));
    }

    @Test
    void aNoBallGivesAFreeHitUnlessPlayedAsCalibrated() {
        for (boolean calibrated : List.of(false, true)) {
            List<Boolean> freeHits = new ArrayList<>();
            BallCalculator noBallFirst = d -> {
                freeHits.add(d.freeHit());
                return freeHits.size() == 1 ? BallResult.extra(Extra.NO_BALL, 1, d.batter())
                        : new BallResult(0, false, d.batter(), null);
            };
            InningsCalculator calculator = new InningsCalculator(new OverCalculator(noBallFirst));
            over(calibrated ? calculator.asCalibrated() : calculator, innings(MatchType.TWENTY_OVER), bowler1);
            assertEquals(List.of(false, !calibrated, false), freeHits.subList(0, 3), "calibrated " + calibrated);
        }
    }

    @Test
    void bowlsWithTheBallAsItsChangesLeaveItUnlessPlayedAsCalibrated() {
        for (boolean calibrated : List.of(false, true)) {
            List<Integer> ballAges = new ArrayList<>();
            // Sixes, some of which are lost, so that the ball is soon changed
            BallCalculator sixes = d -> {
                ballAges.add(d.ballAge());
                return new BallResult(6, false, d.batter(), null);
            };
            InningsCalculator calculator = new InningsCalculator(new OverCalculator(sixes));
            Innings innings = innings(MatchType.TEST);
            alternate(calibrated ? calculator.asCalibrated() : calculator, innings, 40);
            boolean changed = false;
            for (int over = 0; over < 40; over++) {
                int inPlay = BallChanges.ageInPlay(MatchType.TEST, innings.getOvers().subList(0, over), over);
                assertEquals(calibrated ? over : inPlay, ballAges.get(over * 6), "over " + over);
                changed |= inPlay != over;
            }
            assertTrue(changed, "the ball was never changed");
        }
    }

    @Test
    void aT20SideBehindTheOverRateHasAFielderBroughtInUnlessPlayedAsCalibrated() {
        for (boolean calibrated : List.of(false, true)) {
            // Every ball fetched back from over the rope, so the overs take far longer than they should
            BallCalculator sixes = d -> new BallResult(6, false, d.batter(), null);
            InningsCalculator calculator = new InningsCalculator(new OverCalculator(sixes));
            Innings innings = innings(MatchType.TWENTY_OVER);
            // Five out all innings long, which nobody checks here until the side falls behind
            Field fiveOut = FieldPreset.DEATH.field(InningsPhase.DEATH_OVERS, BowlingStyle.MEDIUM);
            innings.setField(new FieldSetting(fiveOut, FieldPreset.DEATH, true));
            for (int over = 0; over < 20; over++) {
                over(calibrated ? calculator.asCalibrated() : calculator, innings, bowling.players().get(2 + over % 5));
            }
            int penalised = 0;
            for (int over = 0; over < 20; over++) {
                int outside = innings.fieldAt(over * 6).orElseThrow().field().count(Position::isOutsideCircle);
                if (OverRate.behind(MatchType.TWENTY_OVER, 20, innings.getOvers().subList(0, over)) && !calibrated) {
                    penalised++;
                    assertEquals(4, outside, "over " + over);
                } else {
                    assertEquals(5, outside, "over " + over);
                }
            }
            assertEquals(calibrated, penalised == 0);
        }
    }

    @Test
    void bowlsWithTheBallTheCaptainHasTaken() {
        List<Integer> ballAges = new ArrayList<>();
        BallCalculator recordingBallAge = d -> {
            ballAges.add(d.ballAge());
            return new BallResult(1, false, d.batter(), null);
        };
        Captain keepsAnOldBall = new RulebookCaptain() {
            @Override
            public NewBallRule.BallInUse takeNewBall(Innings innings) {
                return new NewBallRule.BallInUse(90, 1);
            }
        };
        new InningsCalculator(new OverCalculator(recordingBallAge)).calculateNextOver(innings(MatchType.TEST), bowler1,
                new InningsCalculator.Captains(new RulebookCaptain(), keepsAnOldBall), PitchAttributes.MIDWAY,
                Workload.NONE, Weather.NEUTRAL);
        assertEquals(List.of(90), ballAges.stream().distinct().toList());
    }

    @Test
    void bowlerCannotExceedTenOversInFiftyOverMatch() {
        Innings innings = innings(MatchType.FIFTY_OVER);
        InningsCalculator calculator = calculator();
        alternate(calculator, innings, 20);
        over(calculator, innings, bowling.players().get(5));
        assertEquals(new OverOutcome.Rejected("Bowl10 has bowled their 10 overs! Please choose someone else"),
                over(calculator, innings, bowler1));
        assertEquals(21, innings.getOvers().size(), "the rejected over shouldn't be bowled");
    }

    @Test
    void bowlerCannotExceedFourOversInT20() {
        Innings innings = innings(MatchType.TWENTY_OVER);
        InningsCalculator calculator = calculator();
        alternate(calculator, innings, 8);
        over(calculator, innings, bowling.players().get(5));
        assertInstanceOf(OverOutcome.Rejected.class, over(calculator, innings, bowler1));
    }

    @Test
    void aShortenedInningsHasAFifthOfItsOversPerBowlerRoundedUp() {
        Innings innings = innings(MatchType.FIFTY_OVER);
        innings.setMaxOvers(6);
        InningsCalculator calculator = calculator();
        alternate(calculator, innings, 4);
        assertEquals(new OverOutcome.Rejected("Bowl10 has bowled their 2 overs! Please choose someone else"),
                over(calculator, innings, bowler1));
    }

    @Test
    void aFiveOverInningsAllowsEachBowlerOneOver() {
        Innings innings = innings(MatchType.TWENTY_OVER);
        innings.setMaxOvers(5);
        InningsCalculator calculator = calculator();
        alternate(calculator, innings, 2);
        assertEquals(new OverOutcome.Rejected("Bowl10 has bowled their 1 over! Please choose someone else"),
                over(calculator, innings, bowler1));
    }

    @Test
    void testBowlersHaveNoLimit() {
        Innings innings = innings(MatchType.TEST);
        alternate(calculator(), innings, 60);
        assertEquals(60, innings.getOvers().size(), "each bowled thirty overs");
    }

    /** The client moves on to the end of the innings when told it's complete, so say so rather than send an error. */
    @Test
    void completeInningsReportsCompletionWithoutBowling() {
        Innings innings = innings(MatchType.TEST);
        innings.declare();
        assertEquals(OverOutcome.COMPLETE, over(calculator(), innings, bowler1));
        assertTrue(innings.getOvers().isEmpty());
        assertTrue(battersFaced.isEmpty());
    }

    @Test
    void bowlerCanComeBackAfterAnotherBowlersOver() {
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        over(calculator, innings, bowler1);
        over(calculator, innings, bowler2);
        assertInstanceOf(OverOutcome.Bowled.class, over(calculator, innings, bowler1));
        assertEquals(3, innings.getOvers().size());
        assertEquals(bowler1, innings.getOvers().getLast().bowler());
    }

    @Test
    void chaseEndsWhenTheLastWicketFallsShortOfTheTarget() {
        ballCalculator = d -> new BallResult(0, true, d.batter(), WicketType.BOWLED);
        Innings innings = innings(MatchType.TWENTY_OVER);
        innings.setRunsToWin(50);
        InningsCalculator calculator = calculator();
        over(calculator, innings, bowler1);
        assertEquals(OverOutcome.COMPLETE, over(calculator, innings, bowler2));
        assertEquals(0, innings.getRuns());
    }

    @Test
    void reportsCompletionWhenTheSideIsAllOut() {
        ballCalculator = d -> new BallResult(0, true, d.batter(), WicketType.BOWLED);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        assertInstanceOf(OverOutcome.Bowled.class, over(calculator, innings, bowler1), "six wickets in the first over");
        assertEquals(OverOutcome.COMPLETE, over(calculator, innings, bowler2));
        assertEquals(4, innings.getOvers().getLast().ballResults().size(), "the over stops at the last wicket");
        assertEquals(10, innings.getWickets());
        assertEquals(InningsStatus.COMPLETE, innings.getStatus());
    }

    @Test
    void chaseStopsOnTheBallThatPassesTheTarget() {
        Innings innings = innings(MatchType.TWENTY_OVER);
        innings.setRunsToWin(8);
        InningsCalculator calculator = calculator();
        over(calculator, innings, bowler1);
        assertEquals(OverOutcome.COMPLETE, over(calculator, innings, bowler2));
        assertEquals(8, innings.getRuns(), "6 then 2 more singles, not a full second over");
        assertEquals(2, innings.getOvers().getLast().ballResults().size());
    }

    /** Wickets on the given balls of the innings (counting from 1), singles otherwise. */
    private void wicketsOnBalls(Integer... balls) {
        List<Integer> wicketBalls = List.of(balls);
        int[] bowled = {0};
        ballCalculator = d -> wicketBalls.contains(++bowled[0])
                ? new BallResult(0, true, d.batter(), WicketType.BOWLED) : new BallResult(1, false, d.batter(), null);
    }

    @Test
    void choosingBattersStopsTheOverAtAWicket() {
        wicketsOnBalls(3);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        OverOutcome.NeedsBatter stopped = assertInstanceOf(OverOutcome.NeedsBatter.class, overAtUser(calculator,
                innings, bowler1));
        assertTrue(stopped.partOver().needsBatter());
        assertEquals(bowler1, stopped.partOver().bowler());
        assertEquals(stopped.partOver(), innings.getPartOver());
        assertEquals(3, innings.getPartOver().balls().size());
        assertTrue(innings.getOvers().isEmpty());
        assertEquals(1, innings.getWickets());
        // Bat1, Bat2, then Bat1 again is out
        assertEquals(batting.players().get(1), innings.getPartOver().nonStriker());
        assertEquals(2, innings.getRuns(), "runs earlier in the over count while it's stopped");

        assertInstanceOf(OverOutcome.Rejected.class, overAtUser(calculator, innings, bowler2),
                "the next batter must come in first");
        assertInstanceOf(OverOutcome.Rejected.class, calculator.declare(innings), "a side can't declare mid-over");

        Player chosen = batting.players().get(6);
        battersFaced.clear();
        assertInstanceOf(OverOutcome.Bowled.class, sendIn(calculator, innings, chosen));
        assertNull(innings.getPartOver());
        assertEquals(1, innings.getOvers().size());
        assertEquals(6, innings.getOvers().getFirst().ballResults().size(), "the over is finished, not restarted");
        assertEquals(List.of(chosen, batting.players().get(1), chosen), battersFaced);
        assertEquals(5, innings.getRuns(), "five singles around the wicket");
        assertEquals(batting.players().get(2), innings.yetToBat().getFirst(), "Bat3 is still to come");
        assertFalse(innings.yetToBat().contains(chosen));
    }

    @Test
    void aNewBatterKeepsHowTheyWereToldToPlayUnlessToldAgain() {
        wicketsOnBalls(3);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        overAtUser(calculator, innings, bowler1);
        Player chosen = batting.players().get(6);
        innings.setAggression(chosen, BattingAggression.ATTACK);
        assertFalse(sendIn(calculator, innings, chosen) instanceof OverOutcome.Rejected);
        assertEquals(BattingAggression.ATTACK, innings.getAggression(chosen), "no choice leaves it as it was");

        wicketsOnBalls(1);
        overAtUser(calculator, innings, bowler2);
        Player next = innings.yetToBat().getFirst();
        assertFalse(calculator.sendInBatter(innings, next, BattingAggression.DEFEND, TestCaptains.USER_BATTING,
                PitchAttributes.MIDWAY, Workload.NONE, Weather.NEUTRAL) instanceof OverOutcome.Rejected);
        assertEquals(BattingAggression.DEFEND, innings.getAggression(next));
    }

    @Test
    void theNextBatterMustBeYetToBat() {
        wicketsOnBalls(1);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        assertInstanceOf(OverOutcome.Rejected.class, sendIn(calculator, innings, batting.players().get(2)),
                "nobody is out");
        overAtUser(calculator, innings, bowler1);
        assertInstanceOf(OverOutcome.Rejected.class, sendIn(calculator, innings, batting.players().get(0)),
                "Bat1 is out");
        assertInstanceOf(OverOutcome.Rejected.class, sendIn(calculator, innings, batting.players().get(1)),
                "Bat2 is in");
        assertInstanceOf(OverOutcome.Rejected.class, sendIn(calculator, innings, bowler1),
                "only the batting side can bat");
        assertTrue(innings.getPartOver().needsBatter(), "still waiting");
    }

    @Test
    void aWicketOnTheLastBallStillLetsTheNextBatterBeChosen() {
        wicketsOnBalls(6);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        overAtUser(calculator, innings, bowler1);
        assertEquals(6, innings.getPartOver().balls().size());
        Player chosen = batting.players().get(10);
        Over over = ((OverOutcome.Bowled) sendIn(calculator, innings, chosen)).over();
        // The ends change at the end of the over, so the new batter starts at the non-striker's end
        assertEquals(chosen, over.nextOverNonStriker());
        assertEquals(batting.players().get(0), over.nextOverStriker());
        assertEquals(6, innings.getOvers().getFirst().ballResults().size());
    }

    @Test
    void theLastBatterLeftComesInWithoutBeingChosen() {
        ballCalculator = d -> new BallResult(0, true, d.batter(), WicketType.BOWLED);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        int choices = 0;
        OverOutcome state = overAtUser(calculator, innings, bowler1);
        while (state != OverOutcome.COMPLETE) {
            if (innings.getPartOver() != null) {
                choices++;
                state = sendIn(calculator, innings, innings.yetToBat().getFirst());
            } else {
                state = overAtUser(calculator, innings, innings.getOvers().size() % 2 == 0 ? bowler1 : bowler2);
            }
        }
        assertEquals(10, innings.getWickets());
        assertEquals(8, choices, "the 9th wicket leaves only one batter to come in, and the 10th ends the innings");
    }

    @Test
    void nobodyIsChosenAfterAWicketOnTheLastBallOfTheInnings() {
        wicketsOnBalls(6);
        Innings innings = innings(MatchType.TWENTY_OVER);
        innings.setMaxOvers(1);
        assertEquals(OverOutcome.COMPLETE, overAtUser(calculator(), innings, bowler1));
        assertNull(innings.getPartOver());
    }

    /**
     * A batting captain who asks the user, as {@link UserCaptain} does, and counts how often they're asked.
     */
    private static final class CountingAsks extends RulebookCaptain {
        private int asked;

        @Override
        public Decision<Player> nextBatter(Innings innings, PartOver stopped, Workload workload) {
            asked++;
            return Decision.askUser();
        }
    }

    @Test
    void theBattingCaptainIsOnlyAskedWhenThereIsAChoice() {
        ballCalculator = d -> new BallResult(0, true, d.batter(), WicketType.BOWLED);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        CountingAsks captain = new CountingAsks();
        InningsCalculator.Captains captains = new InningsCalculator.Captains(captain, new RulebookCaptain());
        OverOutcome state = calculator.calculateNextOver(innings, bowler1, captains, PitchAttributes.MIDWAY,
                Workload.NONE, Weather.NEUTRAL);
        while (state != OverOutcome.COMPLETE) {
            state = innings.getPartOver() != null
                    ? calculator.sendInBatter(innings, innings.yetToBat().getFirst(), null, captains,
                    PitchAttributes.MIDWAY, Workload.NONE, Weather.NEUTRAL)
                    : calculator.calculateNextOver(innings, innings.getOvers().size() % 2 == 0 ? bowler1 : bowler2,
                    captains, PitchAttributes.MIDWAY, Workload.NONE, Weather.NEUTRAL);
        }
        assertEquals(10, innings.getWickets());
        assertEquals(8, captain.asked, "not once only one batter is left to come in, nor when nobody is");
    }

    @Test
    void theBattingCaptainIsntAskedWithNoBallLeftInTheInnings() {
        wicketsOnBalls(6);
        Innings innings = innings(MatchType.TWENTY_OVER);
        innings.setMaxOvers(1);
        CountingAsks captain = new CountingAsks();
        assertEquals(OverOutcome.COMPLETE, calculator().calculateNextOver(innings, bowler1,
                new InningsCalculator.Captains(captain, new RulebookCaptain()), PitchAttributes.MIDWAY,
                Workload.NONE, Weather.NEUTRAL));
        assertEquals(0, captain.asked);
    }

    @Test
    void theComputersCaptainSendsInTheirChoiceWithoutStopping() {
        wicketsOnBalls(3);
        Player chosen = batting.players().get(8);
        Captain picksBat9 = new RulebookCaptain() {
            @Override
            public Decision<Player> nextBatter(Innings innings, PartOver stopped, Workload workload) {
                return Decision.made(chosen);
            }
        };
        Innings innings = innings(MatchType.TEST);
        assertInstanceOf(OverOutcome.Bowled.class, calculator().calculateNextOver(innings, bowler1,
                InningsCalculator.Captains.both(picksBat9), PitchAttributes.MIDWAY, Workload.NONE, Weather.NEUTRAL));
        assertEquals(chosen, battersFaced.get(3));
        assertEquals(batting.players().get(2), innings.yetToBat().getFirst());
    }

    @Test
    void aStandInChoosesTheNextBatterForTheUser() {
        wicketsOnBalls(3);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        overAtUser(calculator, innings, bowler1);
        PartOver stopped = innings.getPartOver();
        Player computersChoice = BattingOrderCaptain.nextBatter(innings, stopped, Workload.NONE);

        assertEquals(new OverOutcome.NeedsBatter(stopped), calculator.captainDecides(innings,
                TestCaptains.USER_BATTING, new UserCaptain(), PitchAttributes.MIDWAY, Workload.NONE,
                Weather.NEUTRAL), "a stand-in who asks the user leaves play waiting");
        assertEquals(stopped, innings.getPartOver());

        battersFaced.clear();
        assertInstanceOf(OverOutcome.Bowled.class, calculator.captainDecides(innings, TestCaptains.USER_BATTING,
                new RulebookCaptain(), PitchAttributes.MIDWAY, Workload.NONE, Weather.NEUTRAL));
        assertEquals(computersChoice, battersFaced.getFirst());
        assertEquals(new OverOutcome.Rejected("There's no decision waiting"), calculator.captainDecides(innings,
                TestCaptains.USER_BATTING, new RulebookCaptain(), PitchAttributes.MIDWAY, Workload.NONE,
                Weather.NEUTRAL));
    }

    @Test
    void aChaseCountsTheRunsScoredBeforeAWicketInTheSameOver() {
        wicketsOnBalls(2);
        Innings innings = innings(MatchType.TWENTY_OVER);
        innings.setRunsToWin(4);
        InningsCalculator calculator = calculator();
        overAtUser(calculator, innings, bowler1);
        assertEquals(OverOutcome.COMPLETE, sendIn(calculator, innings, batting.players().get(3)));
        assertEquals(4, innings.getRuns());
        assertEquals(5, innings.getOvers().getFirst().ballResults().size(), "1, W, then three singles");
    }

    @Test
    void declaringEndsATestInnings() {
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        overAtUser(calculator, innings, bowler1);
        assertEquals(OverOutcome.COMPLETE, calculator.declare(innings));
        assertTrue(innings.isDeclared());
        assertEquals(OverOutcome.COMPLETE, calculator.declare(innings), "a repeat just reports the innings is over");
        assertEquals(OverOutcome.COMPLETE, sendIn(calculator, innings, batting.players().get(2)));
    }

    @Test
    void aLimitedOversInningsCantBeDeclared() {
        Innings innings = innings(MatchType.FIFTY_OVER);
        assertInstanceOf(OverOutcome.Rejected.class, calculator().declare(innings));
        assertFalse(innings.isDeclared());
    }

    @Test
    void aFailureFinishingTheOverKeepsTheBallsBowledSoFar() {
        wicketsOnBalls(2);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        overAtUser(calculator, innings, bowler1);
        PartOver stopped = innings.getPartOver();
        ballCalculator = d -> {
            throw new IllegalStateException("broken");
        };
        assertThrows(IllegalStateException.class, () -> sendIn(calculator, innings, batting.players().get(4)));
        assertEquals(stopped, innings.getPartOver(), "the wicket and the ball before it are still there");
        assertEquals(1, innings.getRuns());
        assertEquals(1, innings.getWickets());
    }
}
