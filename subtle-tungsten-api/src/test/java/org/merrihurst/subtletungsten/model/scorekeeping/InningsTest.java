package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class InningsTest {

    private final Team batting = team("Bat", 1);
    private final Team bowling = team("Bowl", 2);
    private final Player striker = batting.players().get(0);
    private final Player nonStriker = batting.players().get(1);
    private final Player bowler = bowling.players().get(10);

    private static Team team(String name, long id) {
        return Teams.numbered(name, id, name);
    }

    private Innings innings(MatchType type) {
        return new Innings(bowling, batting, overs -> false, type);
    }

    /** Six balls of {@code runs} each, with the openers still in. */
    private Over over(int runs) {
        return new Over(bowler, ImmutableList.copyOf(Collections.nCopies(6, new BallResult(runs, false, striker, null))), nonStriker, striker);
    }

    @Test
    void startsNewAndGoesInProgressAfterTheFirstOver() {
        Innings innings = innings(MatchType.TEST);
        assertEquals(InningsStatus.NEW, innings.getStatus());
        innings.addOver(over(0));
        assertEquals(InningsStatus.IN_PROGRESS, innings.getStatus());
    }

    @Test
    void totalsRunsAndWicketsAcrossOvers() {
        Innings innings = innings(MatchType.TEST);
        innings.addOver(over(1));
        innings.addOver(new Over(bowler, ImmutableList.of(
                new BallResult(4, false, striker, null),
                new BallResult(0, true, striker, WicketType.BOWLED),
                new BallResult(0, true, batting.players().get(2), WicketType.LBW)), nonStriker, batting.players().get(3)));
        assertEquals(10, innings.getRuns());
        assertEquals(2, innings.getWickets());
        assertEquals(2, innings.getOvers().size());
    }

    @Test
    void completesWhenAllOut() {
        Innings innings = innings(MatchType.TEST);
        innings.addOver(new Over(bowler, ImmutableList.of(new BallResult(0, true, striker, WicketType.BOWLED)), null, nonStriker));
        assertEquals(InningsStatus.COMPLETE, innings.getStatus());
    }

    @Test
    void completesAfterTheLastOverOfALimitedOversInnings() {
        Innings innings = innings(MatchType.TWENTY_OVER);
        for (int i = 0; i < 19; i++) {
            innings.addOver(over(0));
        }
        assertEquals(InningsStatus.IN_PROGRESS, innings.getStatus());
        innings.addOver(over(0));
        assertEquals(InningsStatus.COMPLETE, innings.getStatus());
    }

    @Test
    void completesOnceTheTargetIsReached() {
        Innings innings = innings(MatchType.TWENTY_OVER);
        innings.setRunsToWin(13);
        innings.addOver(over(2));
        assertEquals(InningsStatus.IN_PROGRESS, innings.getStatus(), "12 isn't enough");
        innings.addOver(new Over(bowler, ImmutableList.of(new BallResult(1, false, striker, null)), striker, nonStriker));
        assertEquals(InningsStatus.COMPLETE, innings.getStatus());
    }

    @Test
    void completesWhenTheBattingSideDeclares() {
        Innings innings = new Innings(bowling, batting, overs -> overs.size() == 2, MatchType.TEST);
        innings.addOver(over(0));
        assertEquals(InningsStatus.IN_PROGRESS, innings.getStatus());
        innings.addOver(over(0));
        assertEquals(InningsStatus.COMPLETE, innings.getStatus());
        assertTrue(innings.isDeclared());
    }

    @Test
    void onlyAsksWhetherToDeclareWhenTheSideCan() {
        Innings oneDay = new Innings(bowling, batting, _ -> fail("a one-day innings can't be declared"), MatchType.FIFTY_OVER);
        oneDay.addOver(over(0));
        Innings chase = new Innings(bowling, batting, _ -> fail("a chase can't be declared"), MatchType.TEST);
        chase.setRunsToWin(100);
        chase.addOver(over(0));
        assertEquals(InningsStatus.IN_PROGRESS, chase.getStatus());
    }

    @Test
    void theOversHandedOutAreThoseBowledSoFarAndStayAsTheyWere() {
        Innings innings = innings(MatchType.TEST);
        innings.addOver(over(1));
        List<Over> afterOne = innings.getOvers();
        // Asked again before another over, it's the same overs, which needn't be copied a second time
        assertSame(afterOne, innings.getOvers());

        innings.addOver(over(2));

        assertEquals(List.of(over(1), over(2)), innings.getOvers());
        assertEquals(List.of(over(1)), afterOne);
    }

    @Test
    void rejectsOversOnceComplete() {
        Innings innings = innings(MatchType.TEST);
        innings.declare();
        assertThrows(UnsupportedOperationException.class, () -> innings.addOver(over(0)));
    }

    @Test
    void completesWhenAllOutInTheLastOver() {
        Innings innings = innings(MatchType.TWENTY_OVER);
        for (int i = 0; i < 19; i++) {
            innings.addOver(over(0));
        }
        innings.addOver(new Over(bowler, ImmutableList.of(new BallResult(0, true, striker, WicketType.BOWLED)), null, nonStriker));
        assertEquals(InningsStatus.COMPLETE, innings.getStatus());
        assertEquals(20, innings.getOvers().size());
    }

    @Test
    void chaseEndsWhenAllOutShortOfTheTarget() {
        Innings innings = innings(MatchType.TWENTY_OVER);
        innings.setRunsToWin(100);
        innings.addOver(new Over(bowler, ImmutableList.of(
                new BallResult(4, false, striker, null),
                new BallResult(0, true, striker, WicketType.CAUGHT)), null, nonStriker));
        assertEquals(InningsStatus.COMPLETE, innings.getStatus());
        assertEquals(4, innings.getRuns());
    }

    @Test
    void knowsItsTeamsAndMatchType() {
        Innings innings = innings(MatchType.FIFTY_OVER);
        assertSame(batting, innings.getBattingTeam());
        assertSame(bowling, innings.getBowlingTeam());
        assertEquals(MatchType.FIFTY_OVER, innings.getMatchType());
        assertNull(innings.getRunsToWin());
        assertTrue(innings.toString().contains("battingTeam"));
    }

    @Test
    void endsAfterItsMaxOvers() {
        Innings innings = innings(MatchType.TEST);
        innings.setMaxOvers(2);
        assertEquals(2, innings.getMaxOvers());
        innings.addOver(over(1));
        assertEquals(InningsStatus.IN_PROGRESS, innings.getStatus());
        innings.addOver(over(1));
        assertEquals(InningsStatus.COMPLETE, innings.getStatus());
    }

    @Test
    void maxOversCantExceedTheMatchTypeLimit() {
        Innings innings = innings(MatchType.TWENTY_OVER);
        assertEquals(20, innings.getMaxOvers());
        innings.setMaxOvers(90);
        assertEquals(20, innings.getMaxOvers());
    }

    @Test
    void eachBowlerMayBowlAFifthOfTheOvers() {
        assertEquals(10, innings(MatchType.FIFTY_OVER).getMaxOversPerBowler());
        assertEquals(4, innings(MatchType.TWENTY_OVER).getMaxOversPerBowler());
        Innings shortened = innings(MatchType.FIFTY_OVER);
        shortened.setMaxOvers(23);
        assertEquals(5, shortened.getMaxOversPerBowler(), "rounded up when the overs don't divide by five");
    }

    @Test
    void testBowlersHaveNoLimit() {
        Innings innings = innings(MatchType.TEST);
        assertEquals(Integer.MAX_VALUE, innings.getMaxOversPerBowler());
        innings.setMaxOvers(20);
        assertEquals(Integer.MAX_VALUE, innings.getMaxOversPerBowler(), "even when time is running out");
    }

    /** The first ball bowls the striker, and the over waits for the next batter. */
    private PartOver wicketFirstBall() {
        return new PartOver(bowler, ImmutableList.of(new BallResult(0, true, striker, WicketType.BOWLED)), null, nonStriker);
    }

    @Test
    void theOpenersAreInBeforeAnyOverIsBowled() {
        Innings innings = innings(MatchType.TEST);
        assertEquals(striker, innings.nextStriker());
        assertEquals(nonStriker, innings.nextNonStriker());
        assertEquals(List.of(striker, nonStriker), innings.battersAtTheCrease());
        assertEquals(batting.players().subList(2, 11), innings.yetToBat());
    }

    @Test
    void aBatterStillToComeInIsNotAtTheCrease() {
        Innings innings = innings(MatchType.TEST);
        innings.setPartOver(wicketFirstBall());
        assertEquals(List.of(nonStriker), innings.battersAtTheCrease());
    }

    @Test
    void aPartOverCountsTowardsTheScoreButNotTheOvers() {
        Innings innings = innings(MatchType.TEST);
        innings.addOver(over(1));
        innings.setPartOver(wicketFirstBall());
        assertEquals(InningsStatus.IN_PROGRESS, innings.getStatus());
        assertEquals(6, innings.getRuns());
        assertEquals(1, innings.getWickets());
        assertEquals(1, innings.getOvers().size());
        assertNull(innings.nextStriker(), "a new batter is needed");
        assertEquals(nonStriker, innings.nextNonStriker());
        assertFalse(innings.yetToBat().contains(striker), "the batter out can't come back");
        assertEquals(batting.players().get(2), innings.yetToBat().getFirst());

        innings.setPartOver(null);
        assertEquals(6, innings.getRuns());
        assertEquals(0, innings.getWickets());
    }

    @Test
    void countsTheBallsEachBatterHasFacedIncludingTheOverBeingBowled() {
        Innings innings = innings(MatchType.TEST);
        innings.addOver(over(0));
        innings.addOver(over(1));
        PartOver current = new PartOver(bowler, ImmutableList.of(
                new BallResult(1, false, striker, null),
                new BallResult(0, false, nonStriker, null)), nonStriker, striker);
        assertEquals(13, innings.ballsFaced(striker, current));
        assertEquals(1, innings.ballsFaced(nonStriker, current));
        assertEquals(0, innings.ballsFaced(batting.players().get(2), current));
        assertEquals(12, innings.ballsFaced(striker, null), "between overs only the finished ones count");
    }

    @Test
    void aWideIsntABallFaced() {
        Innings innings = innings(MatchType.TEST);
        PartOver current = new PartOver(bowler, ImmutableList.of(BallResult.extra(Extra.WIDE, 1, striker),
                BallResult.extra(Extra.NO_BALL, 1, striker)), striker, nonStriker);
        assertEquals(1, innings.ballsFaced(striker, current));
    }

    @Test
    void finishingTheOverClearsThePartOver() {
        Innings innings = innings(MatchType.TEST);
        innings.setPartOver(wicketFirstBall());
        assertFalse(innings.canDeclare(), "not in the middle of an over");
        innings.addOver(new Over(bowler, wicketFirstBall().balls(), nonStriker, batting.players().get(5)));
        assertNull(innings.getPartOver());
        assertEquals(1, innings.getWickets());
        assertEquals(batting.players().get(5), innings.nextNonStriker());
        List<Player> yetToBat = innings.yetToBat();
        assertEquals(8, yetToBat.size());
        assertFalse(yetToBat.contains(batting.players().get(5)), "batters can come in out of order");
        assertEquals(batting.players().get(2), yetToBat.getFirst());
    }

    @Test
    void cantBowlInACompleteInnings() {
        Innings innings = innings(MatchType.TEST);
        innings.declare();
        assertThrows(UnsupportedOperationException.class, () -> innings.setPartOver(wicketFirstBall()));
    }

    @Test
    void aTestInningsCanBeDeclaredBetweenOvers() {
        Innings innings = innings(MatchType.TEST);
        assertTrue(innings.canDeclare(), "even before a ball is bowled");
        innings.addOver(over(4));
        assertTrue(innings.canDeclare());
        innings.declare();
        assertTrue(innings.isDeclared());
        assertEquals(InningsStatus.COMPLETE, innings.getStatus());
        assertFalse(innings.canDeclare());
        assertThrows(IllegalStateException.class, innings::declare);
    }

    @Test
    void limitedOversAndFinalInningsCantBeDeclared() {
        assertFalse(innings(MatchType.TWENTY_OVER).canDeclare());
        Innings chase = innings(MatchType.TEST);
        chase.setRunsToWin(100);
        assertFalse(chase.canDeclare());
        assertThrows(IllegalStateException.class, chase::declare);
        assertFalse(chase.isDeclared());
    }

    @Test
    void remembersWhoBowledFromTheOtherEnd() {
        Innings innings = innings(MatchType.TEST);
        Player other = bowling.players().get(9);
        assertNull(innings.bowlerTwoOversAgo());
        innings.addOver(over(0));
        assertNull(innings.bowlerTwoOversAgo(), "only one over bowled");
        innings.addOver(new Over(other, over(0).ballResults(), striker, nonStriker));
        assertEquals(bowler, innings.bowlerTwoOversAgo());
    }
}
