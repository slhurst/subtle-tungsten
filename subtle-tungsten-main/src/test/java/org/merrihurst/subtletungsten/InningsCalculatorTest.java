package org.merrihurst.subtletungsten;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toclient.InningsState;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;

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
    private BallCalculator ballCalculator = (bowler, batter, type) -> new BallResult(1, false, batter, null);
    private final List<Player> battersFaced = new ArrayList<>();

    private static Team team(String name, long id, boolean withKeeper) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(50), withKeeper && i == 1));
        }
        return new Team(players.build(), name, id);
    }

    private InningsCalculator calculator() {
        BallCalculator recording = (bowler, batter, type) -> {
            battersFaced.add(batter);
            return ballCalculator.calculateBall(bowler, batter, type);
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
        ballCalculator = (bowler, batter, type) -> new BallResult(0, false, batter, null);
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
        ballCalculator = (bowler, batter, type) -> new BallResult(0, true, batter, WicketType.BOWLED);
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
        ballCalculator = (bowler, batter, type) -> new BallResult(0, true, batter, WicketType.BOWLED);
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
}
