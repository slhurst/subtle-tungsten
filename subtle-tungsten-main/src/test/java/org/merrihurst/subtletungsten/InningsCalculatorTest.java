package org.merrihurst.subtletungsten;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toclient.InningsState;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class InningsCalculatorTest {

    private final Team batting = team("Bat", 1, false);
    private final Team bowling = team("Bowl", 2, true);
    private final Player bowler1 = bowling.players().get(9);
    private final Player bowler2 = bowling.players().get(10);
    private final Player keeper = bowling.wicketkeeper();

    /** Every ball is a single unless the test says otherwise. */
    private BallCalculator ballCalculator = (bowler, batter, type, aggression) -> new BallResult(1, false, batter, null);
    private final List<Player> battersFaced = new ArrayList<>();

    private static Team team(String name, long id, boolean withKeeper) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(50), withKeeper && i == 1));
        }
        return new Team(players.build(), name, id);
    }

    private InningsCalculator calculator() {
        BallCalculator recording = (bowler, batter, type, aggression) -> {
            battersFaced.add(batter);
            return ballCalculator.calculateBall(bowler, batter, type, aggression);
        };
        return new InningsCalculator(new OverCalculator(recording));
    }

    private Innings innings(MatchType type) {
        return new Innings(bowling, batting, overs -> false, type);
    }

    @Test
    void openersBatFirst() {
        InningsState state = calculator().calculateNextOver(innings(MatchType.TEST), bowler1);
        assertNull(state.getError());
        assertEquals(batting.players().get(0), battersFaced.getFirst());
        assertEquals(batting.players().get(1), battersFaced.get(1));
        assertEquals(1, state.getInnings().getOvers().size());
        assertEquals(6, state.getInnings().getRuns());
        assertEquals(bowler1, state.getBowler());
    }

    @Test
    void batterOnStrikeAtTheEndOfAnOverFacesTheNext() {
        ballCalculator = (bowler, batter, type, aggression) -> new BallResult(0, false, batter, null);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        calculator.calculateNextOver(innings, bowler1);
        battersFaced.clear();
        InningsState state = calculator.calculateNextOver(innings, bowler2);
        // Six dots, so the ends swap and the other opener is on strike
        assertEquals(batting.players().get(1), battersFaced.getFirst());
        // ...and after another six dots they swap back
        assertEquals(batting.players().get(0), state.getStriker());
        assertEquals(batting.players().get(1), state.getNonStriker());
    }

    @Test
    void sameBowlerCannotBowlConsecutiveOvers() {
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        calculator.calculateNextOver(innings, bowler1);
        InningsState state = calculator.calculateNextOver(innings, bowler1);
        assertNotNull(state.getError());
        assertEquals(1, innings.getOvers().size(), "the rejected over shouldn't be bowled");
    }

    @Test
    void wicketkeeperCannotBowl() {
        Innings innings = innings(MatchType.TEST);
        InningsState state = calculator().calculateNextOver(innings, keeper);
        assertTrue(state.getError().contains("wicketkeeper"));
        assertTrue(innings.getOvers().isEmpty());
    }

    @Test
    void onlyTheFieldingXiCanBowl() {
        Innings innings = innings(MatchType.TEST);
        Player outsider = new Player("Outsider", new BattingAttributes(50), new BowlingAttributes(50));
        assertEquals("Outsider isn't in the Bowl XI! Please choose someone else",
                calculator().calculateNextOver(innings, outsider).getError());
        assertNotNull(calculator().calculateNextOver(innings, batting.players().get(5)).getError(), "batters can't bowl at themselves");
        assertTrue(innings.getOvers().isEmpty());
    }

    @Test
    void pausedInningsRejectsOvers() {
        Innings innings = innings(MatchType.TEST);
        innings.setStatus(InningsStatus.PAUSED);
        InningsState state = calculator().calculateNextOver(innings, bowler1);
        assertNotNull(state.getError());
        assertFalse(state.isInningsComplete());
        assertTrue(innings.getOvers().isEmpty());
    }

    /** The client moves on to the end of the innings when told it's complete, so say so rather than send an error. */
    @Test
    void completeInningsReportsCompletionWithoutBowling() {
        Innings innings = innings(MatchType.TEST);
        innings.setStatus(InningsStatus.COMPLETE);
        InningsState state = calculator().calculateNextOver(innings, bowler1);
        assertNull(state.getError());
        assertTrue(state.isInningsComplete());
        assertTrue(innings.getOvers().isEmpty());
        assertTrue(battersFaced.isEmpty());
    }

    @Test
    void bowlerCanComeBackAfterAnotherBowlersOver() {
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        calculator.calculateNextOver(innings, bowler1);
        calculator.calculateNextOver(innings, bowler2);
        InningsState state = calculator.calculateNextOver(innings, bowler1);
        assertNull(state.getError());
        assertEquals(3, innings.getOvers().size());
        assertEquals(bowler1, innings.getOvers().getLast().bowler());
    }

    @Test
    void reportsEachBattersScore() {
        // Singles, so the openers share the strike: Bat1 faces balls 1, 3 and 5
        InningsState state = calculator().calculateNextOver(innings(MatchType.TEST), bowler1);
        assertEquals(3, state.getPlayerToScore().get("Bat1"));
        assertEquals(3, state.getPlayerToScore().get("Bat2"));
        assertEquals(0, state.getPlayerToScore().get("Bat11"), "batters yet to bat are listed on 0");
        assertEquals(11, state.getPlayerToScore().size());
    }

    @Test
    void chaseEndsWhenTheLastWicketFallsShortOfTheTarget() {
        ballCalculator = (bowler, batter, type, aggression) -> new BallResult(0, true, batter, WicketType.BOWLED);
        Innings innings = innings(MatchType.TWENTY_OVER);
        innings.setRunsToWin(50);
        InningsCalculator calculator = calculator();
        calculator.calculateNextOver(innings, bowler1);
        InningsState state = calculator.calculateNextOver(innings, bowler2);
        assertTrue(state.isInningsComplete());
        assertEquals(0, innings.getRuns());
    }

    @Test
    void reportsCompletionWhenTheSideIsAllOut() {
        ballCalculator = (bowler, batter, type, aggression) -> new BallResult(0, true, batter, WicketType.BOWLED);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        InningsState state = calculator.calculateNextOver(innings, bowler1);
        assertFalse(state.isInningsComplete(), "six wickets in the first over");
        state = calculator.calculateNextOver(innings, bowler2);
        assertTrue(state.isInningsComplete());
        assertEquals(4, innings.getOvers().getLast().ballResults().size(), "the over stops at the last wicket");
        assertEquals(10, innings.getWickets());
        assertEquals(InningsStatus.COMPLETE, innings.getStatus());
    }

    @Test
    void chaseStopsOnTheBallThatPassesTheTarget() {
        Innings innings = innings(MatchType.TWENTY_OVER);
        innings.setRunsToWin(8);
        InningsCalculator calculator = calculator();
        calculator.calculateNextOver(innings, bowler1);
        InningsState state = calculator.calculateNextOver(innings, bowler2);
        assertTrue(state.isInningsComplete());
        assertEquals(8, innings.getRuns(), "6 then 2 more singles, not a full second over");
        assertEquals(2, innings.getOvers().getLast().ballResults().size());
    }

    /** Wickets on the given balls of the innings (counting from 1), singles otherwise. */
    private void wicketsOnBalls(Integer... balls) {
        List<Integer> wicketBalls = List.of(balls);
        int[] bowled = {0};
        ballCalculator = (bowler, batter, type, aggression) -> wicketBalls.contains(++bowled[0])
                ? new BallResult(0, true, batter, WicketType.BOWLED) : new BallResult(1, false, batter, null);
    }

    @Test
    void choosingBattersStopsTheOverAtAWicket() {
        wicketsOnBalls(3);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        InningsState state = calculator.calculateNextOver(innings, bowler1, true);
        assertNull(state.getError());
        assertFalse(state.isInningsComplete());
        assertNull(state.getStriker(), "a batter is needed");
        assertEquals(bowler1, state.getBowler());
        assertEquals(3, innings.getPartOver().balls().size());
        assertTrue(innings.getOvers().isEmpty());
        assertEquals(1, innings.getWickets());
        // Bat1, Bat2, then Bat1 again is out
        assertEquals(batting.players().get(1), innings.getPartOver().nonStriker());
        assertEquals(1, state.getPlayerToScore().get("Bat1"), "runs earlier in the over count while it's stopped");
        assertEquals(1, state.getPlayerToScore().get("Bat2"));

        assertNotNull(calculator.calculateNextOver(innings, bowler2, true).getError(), "the next batter must come in first");
        assertNotNull(calculator.declare(innings).getError(), "a side can't declare mid-over");

        Player chosen = batting.players().get(6);
        battersFaced.clear();
        state = calculator.sendInBatter(innings, chosen);
        assertNull(state.getError());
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
        calculator.calculateNextOver(innings, bowler1, true);
        Player chosen = batting.players().get(6);
        innings.setAggression(chosen, BattingAggression.ATTACK);
        assertNull(calculator.sendInBatter(innings, chosen, null).getError());
        assertEquals(BattingAggression.ATTACK, innings.getAggression(chosen), "no choice leaves it as it was");

        wicketsOnBalls(1);
        calculator.calculateNextOver(innings, bowler2, true);
        Player next = innings.yetToBat().getFirst();
        assertNull(calculator.sendInBatter(innings, next, BattingAggression.DEFEND).getError());
        assertEquals(BattingAggression.DEFEND, innings.getAggression(next));
    }

    @Test
    void theNextBatterMustBeYetToBat() {
        wicketsOnBalls(1);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        assertNotNull(calculator.sendInBatter(innings, batting.players().get(2)).getError(), "nobody is out");
        calculator.calculateNextOver(innings, bowler1, true);
        assertNotNull(calculator.sendInBatter(innings, batting.players().get(0)).getError(), "Bat1 is out");
        assertNotNull(calculator.sendInBatter(innings, batting.players().get(1)).getError(), "Bat2 is in");
        assertNotNull(calculator.sendInBatter(innings, bowler1).getError(), "only the batting side can bat");
        assertTrue(innings.getPartOver().needsBatter(), "still waiting");
    }

    @Test
    void aWicketOnTheLastBallStillLetsTheNextBatterBeChosen() {
        wicketsOnBalls(6);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        calculator.calculateNextOver(innings, bowler1, true);
        assertEquals(6, innings.getPartOver().balls().size());
        Player chosen = batting.players().get(10);
        InningsState state = calculator.sendInBatter(innings, chosen);
        // The ends change at the end of the over, so the new batter starts at the non-striker's end
        assertEquals(chosen, state.getNonStriker());
        assertEquals(batting.players().get(0), state.getStriker());
        assertEquals(6, innings.getOvers().getFirst().ballResults().size());
    }

    @Test
    void theLastBatterLeftComesInWithoutBeingChosen() {
        ballCalculator = (bowler, batter, type, aggression) -> new BallResult(0, true, batter, WicketType.BOWLED);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        int choices = 0;
        InningsState state = calculator.calculateNextOver(innings, bowler1, true);
        while (!state.isInningsComplete()) {
            if (innings.getPartOver() != null) {
                choices++;
                state = calculator.sendInBatter(innings, innings.yetToBat().getFirst());
            } else {
                state = calculator.calculateNextOver(innings, innings.getOvers().size() % 2 == 0 ? bowler1 : bowler2, true);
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
        InningsState state = calculator().calculateNextOver(innings, bowler1, true);
        assertTrue(state.isInningsComplete());
        assertNull(innings.getPartOver());
    }

    @Test
    void aChaseCountsTheRunsScoredBeforeAWicketInTheSameOver() {
        wicketsOnBalls(2);
        Innings innings = innings(MatchType.TWENTY_OVER);
        innings.setRunsToWin(4);
        InningsCalculator calculator = calculator();
        calculator.calculateNextOver(innings, bowler1, true);
        InningsState state = calculator.sendInBatter(innings, batting.players().get(3));
        assertTrue(state.isInningsComplete());
        assertEquals(4, innings.getRuns());
        assertEquals(5, innings.getOvers().getFirst().ballResults().size(), "1, W, then three singles");
    }

    @Test
    void declaringEndsATestInnings() {
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        calculator.calculateNextOver(innings, bowler1, true);
        InningsState state = calculator.declare(innings);
        assertTrue(state.isInningsComplete());
        assertTrue(innings.isDeclared());
        assertTrue(calculator.declare(innings).isInningsComplete(), "a repeat just reports the innings is over");
        assertTrue(calculator.sendInBatter(innings, batting.players().get(2)).isInningsComplete());
    }

    @Test
    void aLimitedOversInningsCantBeDeclared() {
        Innings innings = innings(MatchType.FIFTY_OVER);
        assertNotNull(calculator().declare(innings).getError());
        assertFalse(innings.isDeclared());
        innings.setStatus(InningsStatus.PAUSED);
        assertNotNull(calculator().sendInBatter(innings, batting.players().get(2)).getError());
    }

    @Test
    void aFailureFinishingTheOverKeepsTheBallsBowledSoFar() {
        wicketsOnBalls(2);
        Innings innings = innings(MatchType.TEST);
        InningsCalculator calculator = calculator();
        calculator.calculateNextOver(innings, bowler1, true);
        PartOver stopped = innings.getPartOver();
        ballCalculator = (bowler, batter, type, aggression) -> {
            throw new IllegalStateException("broken");
        };
        assertThrows(IllegalStateException.class, () -> calculator.sendInBatter(innings, batting.players().get(4)));
        assertEquals(stopped, innings.getPartOver(), "the wicket and the ball before it are still there");
        assertEquals(1, innings.getRuns());
        assertEquals(1, innings.getWickets());
    }
}
