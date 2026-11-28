package org.merrihurst.subtletungsten.model;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.Collections;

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

    /** Gives the innings this many (empty) overs, without changing its score or status. */
    private Innings bowled(Innings innings, int overs) {
        Player bowler = innings.getBowlingTeam().players().getLast();
        Player batter = innings.getBattingTeam().players().getFirst();
        innings.setOvers(Collections.nCopies(overs, new Over(bowler, ImmutableList.of(), batter, batter)));
        return innings;
    }

    @Test
    void onlyTestMatchesHaveDays() {
        assertTrue(MatchType.TEST.isMultiDay());
        assertEquals(5, MatchType.TEST.getDays());
        assertEquals(90, MatchType.TEST.getOversPerDay());
        assertFalse(MatchType.TWENTY_OVER.isMultiDay());
        assertEquals(0, match(MatchType.TWENTY_OVER).day());
        assertEquals(20, match(MatchType.TWENTY_OVER).maxOversForNextInnings());
        MatchType t20 = MatchType.TWENTY_OVER;
        assertEquals(20, match(t20, bowled(innings(a, b, t20, 90, 10), 12)).maxOversForNextInnings(),
                "overs one side didn't use don't pass to the other");
    }

    @Test
    void dayCountsOversAcrossInnings() {
        MatchType t = MatchType.TEST;
        assertEquals(1, match(t).day());
        assertEquals(450, match(t).maxOversForNextInnings());
        Match match = match(t, bowled(innings(a, b, t, 300, 10), 80), inProgress(bowled(innings(b, a, t, 50, 1), 15)));
        assertEquals(95, match.oversBowled());
        assertEquals(97, match.oversElapsed(), "the change of innings takes two overs");
        assertEquals(353, match.maxOversForNextInnings());
        assertEquals(2, match.day());
        assertNull(match.currentInterval());
    }

    private Match testMatchAfter(int overs) {
        MatchType t = MatchType.TEST;
        return match(t, inProgress(bowled(innings(a, b, t, 100, 1), overs)));
    }

    @Test
    void lunchTeaAndStumpsSplitEachDayIntoThreeSessions() {
        assertEquals(new Interval(Interval.Kind.LUNCH, 1), testMatchAfter(30).currentInterval());
        assertEquals(new Interval(Interval.Kind.TEA, 1), testMatchAfter(60).currentInterval());
        assertEquals(new Interval(Interval.Kind.STUMPS, 1), testMatchAfter(90).currentInterval());
        assertEquals(new Interval(Interval.Kind.LUNCH, 2), testMatchAfter(120).currentInterval());
        assertEquals(new Interval(Interval.Kind.TEA, 5), testMatchAfter(420).currentInterval());
        assertNull(testMatchAfter(31).currentInterval());
        assertNull(testMatchAfter(89).currentInterval());
    }

    @Test
    void oversUntilTheNextBreak() {
        assertEquals(30, testMatchAfter(0).oversUntilBreak());
        assertEquals(29, testMatchAfter(1).oversUntilBreak());
        assertEquals(1, testMatchAfter(29).oversUntilBreak());
        assertEquals(30, testMatchAfter(30).oversUntilBreak(), "a break that's just been reached is followed by a full session");
        assertEquals(1, testMatchAfter(89).oversUntilBreak());
        assertEquals(30, testMatchAfter(90).oversUntilBreak(), "stumps on day 1, so the next break is lunch on day 2");
        assertEquals(0, match(MatchType.TWENTY_OVER, bowled(innings(a, b, MatchType.TWENTY_OVER, 150, 6), 20)).oversUntilBreak());
    }

    @Test
    void nextBreakNamesTheSessionAfterThePlayedOne() {
        assertEquals("Lunch in 30 overs", testMatchAfter(0).nextBreakSummary());
        assertEquals("Lunch in 1 over", testMatchAfter(29).nextBreakSummary());
        assertEquals("Tea in 30 overs", testMatchAfter(30).nextBreakSummary());
        assertEquals("Stumps in 1 over", testMatchAfter(89).nextBreakSummary());
        assertEquals("Lunch in 30 overs", testMatchAfter(90).nextBreakSummary(), "stumps on day 1, so lunch on day 2");
        assertEquals("", match(MatchType.TWENTY_OVER, bowled(innings(a, b, MatchType.TWENTY_OVER, 150, 6), 20)).nextBreakSummary());
    }

    @Test
    void breaksCountOversAcrossInnings() {
        MatchType t = MatchType.TEST;
        Match endOfDay1 = match(t, bowled(innings(a, b, t, 300, 10), 78), inProgress(bowled(innings(b, a, t, 50, 1), 10)));
        assertEquals(Interval.Kind.STUMPS, endOfDay1.currentInterval().kind());
        assertEquals(2, endOfDay1.day(), "play resumes on day 2");
    }

    @Test
    void noBreaksBeforePlayOrInOneDayMatches() {
        assertNull(match(MatchType.TEST).currentInterval());
        assertNull(match(MatchType.TWENTY_OVER, bowled(innings(a, b, MatchType.TWENTY_OVER, 150, 6), 20)).currentInterval());
    }

    @Test
    void pitchWearsAsTheMatchGoesOn() {
        assertEquals(PitchAttributes.FRESH, match(MatchType.TEST).pitch());
        assertEquals(new PitchAttributes(45, 35, 40), testMatchAfter(225).pitch());
        assertEquals(PitchAttributes.WORN, testMatchAfter(450).pitch());

        MatchType t20 = MatchType.TWENTY_OVER;
        PitchAttributes halfway = match(t20, bowled(innings(a, b, t20, 150, 6), 20)).pitch();
        assertEquals(new PitchAttributes(45, 35, 40), halfway);

        MatchType fifty = MatchType.FIFTY_OVER;
        Match fiftyHalfway = match(fifty, bowled(innings(a, b, fifty, 120, 10), 30),
                inProgress(bowled(innings(b, a, fifty, 80, 2), 20)));
        assertEquals(new PitchAttributes(45, 35, 40), fiftyHalfway.pitch());
    }

    @Test
    void changesOfInningsWearThePitch() {
        MatchType t = MatchType.TEST;
        Match match = match(t, bowled(innings(a, b, t, 10, 10), 1), inProgress(bowled(innings(b, a, t, 5, 0), 1)));
        assertEquals(4, match.oversElapsed());
        assertEquals(new PitchAttributes(70, 10, 11), match.pitch(), "spin is 10.53 after 4 overs, but 10.27 after 2");
    }

    @Test
    void limitedOversMatchThatFinishesEarlyLeavesThePitchShortOfWorn() {
        MatchType t20 = MatchType.TWENTY_OVER;
        Match match = match(t20, bowled(innings(a, b, t20, 90, 10), 12), bowled(innings(b, a, t20, 91, 2), 15));
        assertTrue(match.isComplete());
        assertEquals(new PitchAttributes(36, 44, 51), match.pitch());
    }

    @Test
    void intervalsDescribeThemselves() {
        assertEquals("Lunch on day 1", new Interval(Interval.Kind.LUNCH, 1).title());
        assertEquals("Resume play", new Interval(Interval.Kind.TEA, 3).resumeLabel());
        assertEquals("Stumps on day 2", new Interval(Interval.Kind.STUMPS, 2).title());
        assertEquals("Start day 3", new Interval(Interval.Kind.STUMPS, 2).resumeLabel());
    }

    @Test
    void testMatchIsDrawnWhenTimeRunsOut() {
        MatchType t = MatchType.TEST;
        Match match = match(t, bowled(innings(a, b, t, 400, 10), 150), bowled(innings(b, a, t, 350, 10), 140),
                inProgress(bowled(innings(a, b, t, 200, 3), 158)));
        assertEquals(450, match.oversElapsed());
        assertTrue(match.isComplete());
        assertNull(match.currentInterval(), "there's no next day");
        assertEquals(5, match.day());
        MatchResult result = match.result();
        assertTrue(result.drawn());
        assertFalse(result.isTie());
        assertNull(result.winner());
        assertEquals(600, result.winnerRuns(), "the player's side's runs come first");
        assertEquals(350, result.loserRuns());
    }

    @Test
    void finalInningsCutShortByTimeIsADraw() {
        MatchType t = MatchType.TEST;
        Match match = match(t, bowled(innings(a, b, t, 300, 10), 120), bowled(innings(b, a, t, 300, 10), 120),
                bowled(innings(a, b, t, 200, 10), 100), bowled(innings(b, a, t, 150, 6), 108));
        assertTrue(match.result().drawn());
    }

    @Test
    void finalInningsFinishedOnTheLastOverIsStillDecided() {
        MatchType t = MatchType.TEST;
        Match allOut = match(t, bowled(innings(a, b, t, 300, 10), 120), bowled(innings(b, a, t, 300, 10), 120),
                bowled(innings(a, b, t, 200, 10), 100), bowled(innings(b, a, t, 150, 10), 110));
        assertEquals(a, allOut.result().winner());
        Match chased = match(t, bowled(innings(a, b, t, 300, 10), 120), bowled(innings(b, a, t, 300, 10), 120),
                bowled(innings(a, b, t, 200, 10), 100), bowled(innings(b, a, t, 201, 4), 110));
        assertEquals(b, chased.result().winner());
        Match tied = match(t, bowled(innings(a, b, t, 300, 10), 120), bowled(innings(b, a, t, 300, 10), 120),
                bowled(innings(a, b, t, 200, 10), 100), bowled(innings(b, a, t, 200, 10), 110));
        assertTrue(tied.result().isTie());
    }

    @Test
    void inningsVictoryOnTheLastOverIsStillDecided() {
        MatchType t = MatchType.TEST;
        Match match = match(t, bowled(innings(a, b, t, 200, 10), 150), bowled(innings(b, a, t, 500, 10), 150),
                bowled(innings(a, b, t, 120, 10), 150));
        assertEquals("by an innings and 180 runs", match.result().margin());
    }

    @Test
    void oneDayFinalInningsInProgressIsNotComplete() {
        MatchType t = MatchType.TWENTY_OVER;
        assertFalse(match(t, innings(a, b, t, 150, 6), inProgress(innings(b, a, t, 80, 2))).isComplete());
    }

    @Test
    void trailingSideStillBattingHasNotLostByAnInnings() {
        MatchType t = MatchType.TEST;
        Match match = match(t, innings(a, b, t, 200, 10), innings(b, a, t, 500, 10), inProgress(innings(a, b, t, 100, 2)));
        assertFalse(match.isComplete());
        assertNull(match.result());
    }

    @Test
    void changeOfInningsTakesTwoOvers() {
        MatchType t = MatchType.TEST;
        Match match = match(t, bowled(innings(a, b, t, 300, 10), 45));
        assertEquals(47, match.oversElapsed());
        assertEquals(403, match.maxOversForNextInnings());
        assertNull(match.currentInterval());
    }

    @Test
    void changeOfInningsAtABreakTakesNoTime() {
        MatchType t = MatchType.TEST;
        Match match = match(t, bowled(innings(a, b, t, 300, 10), 60));
        assertEquals(60, match.oversElapsed());
        assertEquals(new Interval(Interval.Kind.TEA, 1), match.currentInterval());
    }

    @Test
    void changeOfInningsJustBeforeABreakBringsTheBreakForward() {
        MatchType t = MatchType.TEST;
        Match match = match(t, bowled(innings(a, b, t, 300, 10), 89));
        assertEquals(90, match.oversElapsed());
        assertEquals(new Interval(Interval.Kind.STUMPS, 1), match.currentInterval());
        assertEquals(2, match.day());
    }

    @Test
    void everyChangeOfInningsCounts() {
        MatchType t = MatchType.TEST;
        Match match = match(t, bowled(innings(a, b, t, 300, 10), 45), bowled(innings(b, a, t, 300, 10), 45),
                inProgress(bowled(innings(a, b, t, 10, 0), 5)));
        assertEquals(99, match.oversElapsed());
    }

    @Test
    void noChangeOfInningsAfterTheMatchIsWon() {
        MatchType t = MatchType.TEST;
        Match match = match(t, bowled(innings(a, b, t, 200, 10), 50), bowled(innings(b, a, t, 500, 10), 100),
                bowled(innings(a, b, t, 120, 10), 41));
        assertTrue(match.isComplete());
        assertEquals(50 + 2 + 100 + 2 + 41, match.oversElapsed());
    }

    @Test
    void oneDayMatchesHaveNoChangeoverTime() {
        MatchType t = MatchType.TWENTY_OVER;
        assertEquals(17, match(t, bowled(innings(a, b, t, 150, 10), 17)).oversElapsed());
    }

    @Test
    void thirdInningsCutShortByTimeIsADrawNotAnInningsDefeat() {
        MatchType t = MatchType.TEST;
        Match match = match(t, bowled(innings(a, b, t, 200, 10), 150), bowled(innings(b, a, t, 500, 10), 150),
                bowled(innings(a, b, t, 100, 2), 150));
        assertEquals(450, match.oversElapsed());
        assertTrue(match.isComplete());
        assertTrue(match.result().drawn());
    }

    private Innings declared(Team batting, Team bowling, int runs) {
        Innings innings = new Innings(bowling, batting, overs -> false, MatchType.TEST);
        innings.setRuns(runs);
        innings.setWickets(3);
        innings.declare();
        return innings;
    }

    @Test
    void declaringBehindInTheSecondInningsLosesByAnInnings() {
        MatchType t = MatchType.TEST;
        Match match = match(t, innings(a, b, t, 200, 10), innings(b, a, t, 400, 10), declared(a, b, 150));
        assertTrue(match.isComplete(), "the side behind has nothing left to bat with");
        assertEquals(b, match.result().winner());
        assertEquals("by an innings and 50 runs", match.result().margin());
    }

    @Test
    void declaringAheadInTheSecondInningsSetsATarget() {
        MatchType t = MatchType.TEST;
        Match match = match(t, innings(a, b, t, 200, 10), innings(b, a, t, 400, 10), declared(a, b, 250));
        assertFalse(match.isComplete());
        assertTrue(match.isFinalInningsNext());
        assertEquals("B need 51 runs to win", match.situation());
    }

    @Test
    void theSidesTakeTurnsToBat() {
        MatchType t = MatchType.TEST;
        assertNull(match(t).nextBattingTeam(), "either side may bat first");
        assertEquals(b, match(t, innings(a, b, t, 300, 10)).nextBattingTeam());
        assertEquals(a, match(t, innings(a, b, t, 300, 10), innings(b, a, t, 200, 10)).nextBattingTeam());
    }
}
