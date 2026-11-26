package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

class InningsTest {

    private final Team batting = team("Bat", 1);
    private final Team bowling = team("Bowl", 2);
    private final Player striker = batting.players().get(0);
    private final Player nonStriker = batting.players().get(1);
    private final Player bowler = bowling.players().get(10);

    private static Team team(String name, long id) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(50)));
        }
        return new Team(players.build(), name, id);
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
    }

    @Test
    void rejectsOversOnceComplete() {
        Innings innings = innings(MatchType.TEST);
        innings.setStatus(InningsStatus.COMPLETE);
        assertThrows(UnsupportedOperationException.class, () -> innings.addOver(over(0)));
    }

    @Test
    void setOversKeepsItsOwnCopy() {
        Innings innings = innings(MatchType.TEST);
        java.util.List<Over> overs = new java.util.ArrayList<>(java.util.List.of(over(0)));
        innings.setOvers(overs);
        overs.add(over(0));
        assertEquals(1, innings.getOvers().size());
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

    /**
     * Innings itself doesn't refuse overs while paused; InningsCalculator does. Pinned so that changing either is deliberate.
     */
    @Test
    void addingAnOverResumesAPausedInnings() {
        Innings innings = innings(MatchType.TEST);
        innings.addOver(over(0));
        innings.setStatus(InningsStatus.PAUSED);
        innings.addOver(over(0));
        assertEquals(InningsStatus.IN_PROGRESS, innings.getStatus());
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
}
