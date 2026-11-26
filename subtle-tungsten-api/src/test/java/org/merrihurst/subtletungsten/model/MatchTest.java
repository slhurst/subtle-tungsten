package org.merrihurst.subtletungsten.model;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;

import static org.junit.jupiter.api.Assertions.*;

class MatchTest {

    private final Team a = team("A", 1);
    private final Team b = team("B", 2);

    private static Team team(String name, long id) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(50)));
        }
        return new Team(players.build(), name, id);
    }

    private Innings innings(Team batting, Team bowling, MatchType type, int runs, int wickets) {
        Innings innings = new Innings(bowling, batting, overs -> false, type);
        innings.setRuns(runs);
        innings.setWickets(wickets);
        innings.setStatus(InningsStatus.COMPLETE);
        return innings;
    }

    private Match match(MatchType type, Innings... inningses) {
        return new Match(1, ImmutableList.copyOf(inningses), a, b, type);
    }

    @Test
    void inProgressMatchHasNoResult() {
        Match match = match(MatchType.TWENTY_OVER, innings(a, b, MatchType.TWENTY_OVER, 150, 6));
        assertFalse(match.isComplete());
        assertNull(match.result());
        assertTrue(match.isFinalInningsNext());
    }

    private Innings inProgress(Innings innings) {
        innings.setStatus(InningsStatus.IN_PROGRESS);
        return innings;
    }

    @Test
    void nothingToSayDuringTheFirstInnings() {
        MatchType t = MatchType.TWENTY_OVER;
        assertEquals("", match(t, inProgress(innings(a, b, t, 80, 2))).situation());
    }

    @Test
    void chasingSideSeesWhatItNeedsMidInnings() {
        MatchType t = MatchType.TWENTY_OVER;
        assertEquals("B need 71 runs to win", match(t, innings(a, b, t, 150, 6), inProgress(innings(b, a, t, 80, 2))).situation());
        assertEquals("B need 1 run to win", match(t, innings(a, b, t, 150, 6), inProgress(innings(b, a, t, 150, 2))).situation());
    }

    @Test
    void chasingSideSeesWhatItNeedsBetweenInnings() {
        MatchType t = MatchType.TWENTY_OVER;
        assertEquals("B need 151 runs to win", match(t, innings(a, b, t, 150, 6)).situation());
    }

    @Test
    void testMatchShowsLeadOrTrailMidInnings() {
        MatchType t = MatchType.TEST;
        assertEquals("A lead B by 180", match(t, innings(a, b, t, 300, 10), inProgress(innings(b, a, t, 120, 3))).situation());
        assertEquals("B lead A by 20", match(t, innings(a, b, t, 300, 10), inProgress(innings(b, a, t, 320, 3))).situation());
        assertEquals("Scores are level", match(t, innings(a, b, t, 300, 10), inProgress(innings(b, a, t, 300, 3))).situation());
    }

    @Test
    void sideBattingFirstWinsByRuns() {
        MatchType t = MatchType.TWENTY_OVER;
        MatchResult result = match(t, innings(a, b, t, 150, 6), innings(b, a, t, 120, 10)).result();
        assertEquals(a, result.winner());
        assertEquals("by 30 runs", result.margin());
        assertEquals(150, result.winnerRuns());
        assertEquals(120, result.loserRuns());
    }

    @Test
    void chasingSideWinsByWicketsInHand() {
        MatchType t = MatchType.TWENTY_OVER;
        MatchResult result = match(t, innings(a, b, t, 150, 6), innings(b, a, t, 151, 7)).result();
        assertEquals(b, result.winner());
        assertEquals("by 3 wickets", result.margin());
    }

    @Test
    void oneWicketAndOneRunAreSingular() {
        MatchType t = MatchType.TWENTY_OVER;
        assertEquals("by 1 wicket", match(t, innings(a, b, t, 150, 6), innings(b, a, t, 151, 9)).result().margin());
        assertEquals("by 1 run", match(t, innings(a, b, t, 150, 6), innings(b, a, t, 149, 10)).result().margin());
    }

    @Test
    void levelScoresAreATie() {
        MatchType t = MatchType.TWENTY_OVER;
        MatchResult result = match(t, innings(a, b, t, 150, 6), innings(b, a, t, 150, 10)).result();
        assertTrue(result.isTie());
        assertEquals(150, result.winnerRuns());
    }

    @Test
    void testMatchRunsAreCumulativeAcrossInnings() {
        MatchType t = MatchType.TEST;
        Match match = match(t, innings(a, b, t, 300, 10), innings(b, a, t, 200, 10), innings(a, b, t, 150, 10),
                innings(b, a, t, 251, 4));
        assertEquals(450, match.runsFor(a));
        assertEquals(451, match.runsFor(b));
        MatchResult result = match.result();
        assertEquals(b, result.winner());
        assertEquals("by 6 wickets", result.margin());
    }

    @Test
    void testMatchCanBeWonByAnInnings() {
        MatchType t = MatchType.TEST;
        Match match = match(t, innings(a, b, t, 200, 10), innings(b, a, t, 500, 10), innings(a, b, t, 120, 10));
        assertTrue(match.isComplete());
        MatchResult result = match.result();
        assertEquals(b, result.winner());
        assertEquals("by an innings and 180 runs", result.margin());
    }

    @Test
    void testMatchCanBeWonByAnInningsByTheSideBattingSecond() {
        MatchType t = MatchType.TEST;
        Match match = match(t, innings(b, a, t, 200, 10), innings(a, b, t, 500, 10), innings(b, a, t, 120, 10));
        assertTrue(match.isComplete());
        assertEquals(a, match.result().winner());
        assertEquals("by an innings and 180 runs", match.result().margin());
    }

    @Test
    void newMatchHasNothingToReport() {
        Match match = match(MatchType.TEST);
        assertNull(match.getLatestInnings());
        assertEquals("", match.situation());
        assertFalse(match.isComplete());
        assertFalse(match.isFinalInningsNext());
        assertNull(match.result());
    }

    @Test
    void withInningsAddsToACopy() {
        MatchType t = MatchType.TWENTY_OVER;
        Match before = match(t, innings(a, b, t, 150, 6));
        Innings second = innings(b, a, t, 10, 0);
        Match after = before.withInnings(second);
        assertEquals(1, before.inningses().size());
        assertEquals(2, after.inningses().size());
        assertSame(second, after.getLatestInnings());
        assertEquals(before.id(), after.id());
        assertEquals(before.type(), after.type());
    }

    @Test
    void decidedResultIsNotATie() {
        MatchType t = MatchType.TWENTY_OVER;
        assertFalse(match(t, innings(a, b, t, 150, 6), innings(b, a, t, 120, 10)).result().isTie());
    }

    @Test
    void testMatchContinuesIfTheFirstInningsLeadIsNotEnough() {
        MatchType t = MatchType.TEST;
        Match match = match(t, innings(a, b, t, 300, 10), innings(b, a, t, 200, 10), innings(a, b, t, 100, 10));
        assertFalse(match.isComplete());
        assertTrue(match.isFinalInningsNext());
    }
}
