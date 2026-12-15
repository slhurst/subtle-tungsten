package org.merrihurst.subtletungsten.model;

import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.End;
import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.Arrays;
import java.util.List;
import java.util.OptionalLong;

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

    /**
     * @return a builder for a complete innings, in as few overs as the score fits into; {@link #inProgress} and the
     * builder's {@code overs} change that
     */
    private InningsFixtures.Builder innings(Team batting, Team bowling, MatchType type, int runs, int wickets) {
        return InningsFixtures.innings(batting, bowling, type).runs(runs).wickets(wickets);
    }

    private Match match(MatchType type, InningsFixtures.Builder... inningses) {
        return new Match(1, ImmutableList.copyOf(Arrays.stream(inningses).map(InningsFixtures.Builder::build).toList()),
                a, b, type);
    }

    @Test
    void inProgressMatchHasNoResult() {
        Match match = match(MatchType.TWENTY_OVER, innings(a, b, MatchType.TWENTY_OVER, 150, 6));
        assertFalse(match.isComplete());
        assertNull(match.result());
        assertTrue(match.isFinalInningsNext());
    }

    private InningsFixtures.Builder inProgress(InningsFixtures.Builder innings) {
        return innings.inProgress();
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
    void chasingSideNeedsARateOfRunsPerRemainingOver() {
        MatchType t = MatchType.TWENTY_OVER;
        // 71 needed from the 10 overs left in a 20-over innings: 7.10 an over
        assertEquals("7.10", match(t, innings(a, b, t, 150, 6), inProgress(innings(b, a, t, 80, 2).overs(10))).requiredRunRate());
        // 71 needed from the 11 overs left after 9: 6.45 an over
        assertEquals("6.45", match(t, innings(a, b, t, 150, 6), inProgress(innings(b, a, t, 80, 2).overs(9))).requiredRunRate());
    }

    @Test
    void noRequiredRateWhenNobodyIsChasing() {
        MatchType t = MatchType.TWENTY_OVER;
        assertNull(match(t, inProgress(innings(a, b, t, 80, 2))).requiredRunRate());
        assertNull(match(t, innings(a, b, t, 150, 6)).requiredRunRate());
        assertNull(match(t, innings(a, b, t, 150, 6), innings(b, a, t, 120, 10)).requiredRunRate());
    }

    @Test
    void noRequiredRateOnceThePassIsMade() {
        MatchType t = MatchType.TWENTY_OVER;
        // Already 151 against a total of 150: nothing is needed, so there's no rate to ask for
        assertNull(match(t, innings(a, b, t, 150, 6), inProgress(innings(b, a, t, 151, 2))).requiredRunRate());
    }

    @Test
    void multiDayChaseUsesTheTimeLeftInTheMatch() {
        MatchType t = MatchType.TEST;
        // Four innings of 80, 80, 80 and 15 overs, with changes of innings in between: 261 overs used, so 189 are left.
        // 101 needed from them, not from the innings' unlimited overs: 0.53 an over
        Match match = match(t, innings(a, b, t, 300, 10).overs(80), innings(b, a, t, 250, 10).overs(80),
                innings(a, b, t, 100, 10).overs(80), inProgress(innings(b, a, t, 50, 1).overs(15)));
        assertEquals("0.53", match.requiredRunRate());
    }

    @Test
    void noRequiredRateWhenTheMatchHasNoTimeLeft() {
        MatchType t = MatchType.TEST;
        // Both sides have used up the 450 scheduled overs between them, so the chase has no overs left
        assertNull(match(t, innings(a, b, t, 300, 10).overs(440), innings(b, a, t, 250, 10).overs(440),
                innings(a, b, t, 0, 0).overs(1), inProgress(innings(b, a, t, 50, 1).overs(2))).requiredRunRate());
    }

    @Test
    void partOverBallsComeOffTheBallsLeft() {
        MatchType t = MatchType.TWENTY_OVER;
        Innings chase = innings(b, a, t, 80, 2).overs(9).inProgress().build();
        Player bowler = a.players().get(0);
        Player striker = b.players().get(0);
        Player nonStriker = b.players().get(1);
        chase.setPartOver(new PartOver(bowler, ImmutableList.of(new BallResult(0, false, striker, null),
                new BallResult(0, false, striker, null), new BallResult(0, false, striker, null)), striker, nonStriker));
        Match match = new Match(1, ImmutableList.of(innings(a, b, t, 150, 6).build(), chase), a, b, t);
        // 71 needed from 11 overs less the 3 balls already bowled in the over: 6.76 an over
        assertEquals("6.76", match.requiredRunRate());
    }

    @Test
    void aWideInThePartOverAddsARunButNoBall() {
        MatchType t = MatchType.TWENTY_OVER;
        Innings chase = innings(b, a, t, 80, 2).overs(9).inProgress().build();
        Player striker = b.players().get(0);
        chase.setPartOver(new PartOver(a.players().get(0), ImmutableList.of(BallResult.extra(Extra.WIDE, 1, striker),
                new BallResult(0, false, striker, null)), striker, b.players().get(1)));
        Match match = new Match(1, ImmutableList.of(innings(a, b, t, 150, 6).build(), chase), a, b, t);
        // 70 needed from 11 overs less the one legal ball bowled in the over: 6.46 an over
        assertEquals("6.46", match.requiredRunRate());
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
    void aLimitedOversChaseCountsTheBallsLeft() {
        MatchType t = MatchType.TWENTY_OVER;
        Innings chase = innings(b, a, t, 151, 7).overs(18).build();
        // The fixture ends an innings that isn't all out after its overs, as if they were all it had
        chase.setMaxOvers(t.getMaxOvers());
        MatchResult won = new Match(1, ImmutableList.of(innings(a, b, t, 150, 6).build(), chase), a, b, t).result();
        assertEquals(12, won.ballsRemaining());
        assertEquals("B won by 3 wickets (with 12 balls remaining)", won.summary());
        MatchResult defended = match(t, innings(a, b, t, 150, 6), innings(b, a, t, 120, 10).overs(18)).result();
        assertEquals(0, defended.ballsRemaining(), "only a chase has balls to spare");
        Innings lastBall = innings(b, a, t, 151, 7).overs(20).build();
        MatchResult offTheLast = new Match(1, ImmutableList.of(innings(a, b, t, 150, 6).build(), lastBall), a, b, t)
                .result();
        assertEquals("B won by 3 wickets", offTheLast.summary(), "won off the last ball, with none to spare");
    }

    @Test
    void aMultiDayChaseHasNoBallsToCount() {
        MatchType t = MatchType.TEST;
        Match match = match(t, innings(a, b, t, 300, 10), innings(b, a, t, 200, 10), innings(a, b, t, 150, 10),
                innings(b, a, t, 251, 4));
        assertEquals("B won by 6 wickets", match.result().summary());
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
        assertEquals(-1, match.leadOf(a));
        assertEquals(1, match.leadOf(b));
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
        Innings second = innings(b, a, t, 10, 0).build();
        Match after = before.withInnings(second);
        assertEquals(1, before.inningses().size());
        assertEquals(2, after.inningses().size());
        assertSame(second, after.getLatestInnings());
        assertEquals(before.id(), after.id());
        assertEquals(before.type(), after.type());
    }

    @Test
    void beforeTheLatestInningsIsTheMatchWithoutIt() {
        MatchType t = MatchType.TWENTY_OVER;
        Match before = match(t, innings(a, b, t, 150, 6));
        assertEquals(before, before.withInnings(innings(b, a, t, 10, 0).build()).beforeLatestInnings());
        assertEquals(List.of(), before.beforeLatestInnings().inningses());
        assertThrows(IllegalStateException.class, () -> before.beforeLatestInnings().beforeLatestInnings());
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

    @Test
    void onlyTestMatchesHaveDays() {
        assertTrue(MatchType.TEST.isMultiDay());
        assertEquals(5, MatchType.TEST.getDays());
        assertEquals(90, MatchType.TEST.getOversPerDay());
        assertFalse(MatchType.TWENTY_OVER.isMultiDay());
        assertEquals(0, match(MatchType.TWENTY_OVER).day());
        assertEquals(20, match(MatchType.TWENTY_OVER).maxOversForNextInnings());
        MatchType t20 = MatchType.TWENTY_OVER;
        assertEquals(20, match(t20, innings(a, b, t20, 90, 10).overs(12)).maxOversForNextInnings(),
                "overs one side didn't use don't pass to the other");
    }

    @Test
    void dayCountsOversAcrossInnings() {
        MatchType t = MatchType.TEST;
        assertEquals(1, match(t).day());
        assertEquals(450, match(t).maxOversForNextInnings());
        Match match = match(t, innings(a, b, t, 300, 10).overs(80), inProgress(innings(b, a, t, 50, 1).overs(15)));
        assertEquals(95, match.oversBowled());
        assertEquals(97, match.oversElapsed(), "the change of innings takes two overs");
        assertEquals(353, match.maxOversForNextInnings());
        assertEquals(2, match.day());
        assertNull(match.currentInterval());
    }

    @Test
    void eachInningsStartsOnceTheTimeOfTheEarlierOnesHasGone() {
        MatchType t = MatchType.TEST;
        Match match = match(t, innings(a, b, t, 300, 10).overs(80), inProgress(innings(b, a, t, 50, 1).overs(15)));
        assertEquals(0, match.oversElapsedBefore(0));
        assertEquals(82, match.oversElapsedBefore(1), "the change of innings takes two overs");
        assertEquals(match.oversElapsed(), match.oversElapsedBefore(2));
        assertEquals(30, match.oversPerSession());
    }

    @Test
    void limitedOversInningsFollowOnStraightAwayWithNoSessions() {
        MatchType t = MatchType.TWENTY_OVER;
        Match match = match(t, innings(a, b, t, 150, 6).overs(20), inProgress(innings(b, a, t, 50, 1).overs(5)));
        assertEquals(20, match.oversElapsedBefore(1));
        assertEquals(25, match.oversElapsed());
        assertEquals(0, match.oversPerSession());
    }

    private Match testMatchAfter(int overs) {
        MatchType t = MatchType.TEST;
        // Only the overs matter, and with no score the innings fits into any number of them, even 0
        return match(t, inProgress(innings(a, b, t, 0, 0).overs(overs)));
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
        assertEquals(0, match(MatchType.TWENTY_OVER, innings(a, b, MatchType.TWENTY_OVER, 150, 6).overs(20)).oversUntilBreak());
    }

    @Test
    void nextBreakNamesTheSessionAfterThePlayedOne() {
        assertEquals("Lunch in 30 overs", testMatchAfter(0).nextBreakSummary());
        assertEquals("Lunch in 1 over", testMatchAfter(29).nextBreakSummary());
        assertEquals("Tea in 30 overs", testMatchAfter(30).nextBreakSummary());
        assertEquals("Stumps in 1 over", testMatchAfter(89).nextBreakSummary());
        assertEquals("Lunch in 30 overs", testMatchAfter(90).nextBreakSummary(), "stumps on day 1, so lunch on day 2");
        assertEquals("", match(MatchType.TWENTY_OVER, innings(a, b, MatchType.TWENTY_OVER, 150, 6).overs(20)).nextBreakSummary());
    }

    @Test
    void breaksCountOversAcrossInnings() {
        MatchType t = MatchType.TEST;
        Match endOfDay1 = match(t, innings(a, b, t, 300, 10).overs(78), inProgress(innings(b, a, t, 50, 1).overs(10)));
        assertEquals(Interval.Kind.STUMPS, endOfDay1.currentInterval().kind());
        assertEquals(2, endOfDay1.day(), "play resumes on day 2");
    }

    @Test
    void noBreaksBeforePlayOrInOneDayMatches() {
        assertNull(match(MatchType.TEST).currentInterval());
        assertNull(match(MatchType.TWENTY_OVER, innings(a, b, MatchType.TWENTY_OVER, 150, 6).overs(20)).currentInterval());
    }

    @Test
    void pitchWearsAsTheMatchGoesOn() {
        assertEquals(PitchAttributes.FRESH, match(MatchType.TEST).pitch());
        assertEquals(new PitchAttributes(45, 35, 40), testMatchAfter(225).pitch());
        assertEquals(PitchAttributes.WORN, testMatchAfter(450).pitch());

        MatchType t20 = MatchType.TWENTY_OVER;
        PitchAttributes halfway = match(t20, innings(a, b, t20, 150, 6).overs(20)).pitch();
        assertEquals(new PitchAttributes(45, 35, 40), halfway);

        MatchType fifty = MatchType.FIFTY_OVER;
        Match fiftyHalfway = match(fifty, innings(a, b, fifty, 120, 10).overs(30),
                inProgress(innings(b, a, fifty, 80, 2).overs(20)));
        assertEquals(new PitchAttributes(45, 35, 40), fiftyHalfway.pitch());
    }

    @Test
    void progressIsTheShareOfScheduledOversElapsed() {
        assertEquals(0, match(MatchType.TEST).progress());
        assertEquals(0.5, testMatchAfter(225).progress());
        assertEquals(1, testMatchAfter(450).progress());
    }

    @Test
    void firstSessionRunsUntilLunchEachDay() {
        assertTrue(match(MatchType.TEST).isFirstSessionOfDay());
        assertTrue(testMatchAfter(29).isFirstSessionOfDay(), "the last over before lunch");
        assertFalse(testMatchAfter(30).isFirstSessionOfDay(), "after lunch");
        assertFalse(testMatchAfter(89).isFirstSessionOfDay(), "the last over of day 1");
        assertTrue(testMatchAfter(90).isFirstSessionOfDay(), "the start of day 2");
        assertTrue(testMatchAfter(180).isFirstSessionOfDay(), "the start of day 3");
        assertFalse(testMatchAfter(210).isFirstSessionOfDay(), "after lunch on day 3");
        assertFalse(match(MatchType.FIFTY_OVER).isFirstSessionOfDay(), "one-day matches have no sessions");
    }

    @Test
    void seamMovementFollowsTheDaysOfATest() {
        assertEquals(54, testMatchAfter(89).pitch().seamMovement(), "before the last over of day 1");
        assertEquals(62, testMatchAfter(90).pitch().seamMovement(), "start of day 2, lower than day 1's 70");
        assertEquals(37, testMatchAfter(360).pitch().seamMovement(), "start of day 5");
    }

    @Test
    void changesOfInningsWearThePitch() {
        MatchType t = MatchType.TEST;
        // Only the overs matter here; the score just has to fit into one over (10 wickets in one over can't happen)
        Match match = match(t, innings(a, b, t, 10, 4).overs(1), inProgress(innings(b, a, t, 5, 0).overs(1)));
        assertEquals(4, match.oversElapsed());
        assertEquals(69, match.pitch().seamMovement(), "seam movement is 69.26 after 4 overs, but 69.63 after 2");
    }

    @Test
    void limitedOversMatchThatFinishesEarlyLeavesThePitchShortOfWorn() {
        MatchType t20 = MatchType.TWENTY_OVER;
        Match match = match(t20, innings(a, b, t20, 90, 10).overs(12), innings(b, a, t20, 91, 2).overs(15));
        assertTrue(match.isComplete());
        // 27 overs of 40 is 0.675 of the way, which a one-day pitch takes as 0.5525 (see PitchAttributes.ONE_DAY_WEAR)
        assertEquals(new PitchAttributes(42, 38, 42), match.pitch());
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
        Match match = match(t, innings(a, b, t, 400, 10).overs(150), innings(b, a, t, 350, 10).overs(140),
                inProgress(innings(a, b, t, 200, 3).overs(158)));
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
        Match match = match(t, innings(a, b, t, 300, 10).overs(120), innings(b, a, t, 300, 10).overs(120),
                innings(a, b, t, 200, 10).overs(100), innings(b, a, t, 150, 6).overs(108));
        assertTrue(match.result().drawn());
    }

    @Test
    void finalInningsFinishedOnTheLastOverIsStillDecided() {
        MatchType t = MatchType.TEST;
        Match allOut = match(t, innings(a, b, t, 300, 10).overs(120), innings(b, a, t, 300, 10).overs(120),
                innings(a, b, t, 200, 10).overs(100), innings(b, a, t, 150, 10).overs(110));
        assertEquals(a, allOut.result().winner());
        Match chased = match(t, innings(a, b, t, 300, 10).overs(120), innings(b, a, t, 300, 10).overs(120),
                innings(a, b, t, 200, 10).overs(100), innings(b, a, t, 201, 4).overs(110));
        assertEquals(b, chased.result().winner());
        Match tied = match(t, innings(a, b, t, 300, 10).overs(120), innings(b, a, t, 300, 10).overs(120),
                innings(a, b, t, 200, 10).overs(100), innings(b, a, t, 200, 10).overs(110));
        assertTrue(tied.result().isTie());
    }

    @Test
    void inningsVictoryOnTheLastOverIsStillDecided() {
        MatchType t = MatchType.TEST;
        Match match = match(t, innings(a, b, t, 200, 10).overs(150), innings(b, a, t, 500, 10).overs(150),
                innings(a, b, t, 120, 10).overs(150));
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
        Match match = match(t, innings(a, b, t, 300, 10).overs(45));
        assertEquals(47, match.oversElapsed());
        assertEquals(403, match.maxOversForNextInnings());
        assertNull(match.currentInterval());
    }

    @Test
    void changeOfInningsAtABreakTakesNoTime() {
        MatchType t = MatchType.TEST;
        Match match = match(t, innings(a, b, t, 300, 10).overs(60));
        assertEquals(60, match.oversElapsed());
        assertEquals(new Interval(Interval.Kind.TEA, 1), match.currentInterval());
    }

    @Test
    void changeOfInningsJustBeforeABreakBringsTheBreakForward() {
        MatchType t = MatchType.TEST;
        Match match = match(t, innings(a, b, t, 300, 10).overs(89));
        assertEquals(90, match.oversElapsed());
        assertEquals(new Interval(Interval.Kind.STUMPS, 1), match.currentInterval());
        assertEquals(2, match.day());
    }

    @Test
    void everyChangeOfInningsCounts() {
        MatchType t = MatchType.TEST;
        Match match = match(t, innings(a, b, t, 300, 10).overs(45), innings(b, a, t, 300, 10).overs(45),
                inProgress(innings(a, b, t, 10, 0).overs(5)));
        assertEquals(99, match.oversElapsed());
    }

    @Test
    void noChangeOfInningsAfterTheMatchIsWon() {
        MatchType t = MatchType.TEST;
        Match match = match(t, innings(a, b, t, 200, 10).overs(50), innings(b, a, t, 500, 10).overs(100),
                innings(a, b, t, 120, 10).overs(41));
        assertTrue(match.isComplete());
        assertEquals(50 + 2 + 100 + 2 + 41, match.oversElapsed());
    }

    @Test
    void oneDayMatchesHaveNoChangeoverTime() {
        MatchType t = MatchType.TWENTY_OVER;
        assertEquals(17, match(t, innings(a, b, t, 150, 10).overs(17)).oversElapsed());
    }

    @Test
    void thirdInningsCutShortByTimeIsADrawNotAnInningsDefeat() {
        MatchType t = MatchType.TEST;
        Match match = match(t, innings(a, b, t, 200, 10).overs(150), innings(b, a, t, 500, 10).overs(150),
                innings(a, b, t, 100, 2).overs(150));
        assertEquals(450, match.oversElapsed());
        assertTrue(match.isComplete());
        assertTrue(match.result().drawn());
    }

    private InningsFixtures.Builder declared(Team batting, Team bowling, int runs) {
        return innings(batting, bowling, MatchType.TEST, runs, 3).declared();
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

    @Test
    void followOnIsOfferedFromALeadOf200() {
        MatchType t = MatchType.TEST;
        Match atThreshold = match(t, innings(a, b, t, 400, 10), innings(b, a, t, 200, 10));
        assertTrue(atThreshold.isFollowOnAvailable());
        assertNull(atThreshold.nextBattingTeam(), "the user's side chooses whether to enforce it");
        assertEquals("A lead B by 200", atThreshold.situation());

        Match below = match(t, innings(a, b, t, 399, 10), innings(b, a, t, 200, 10));
        assertFalse(below.isFollowOnAvailable());
        assertEquals(a, below.nextBattingTeam());
    }

    @Test
    void followOnNeedsBothFirstInningsesFinished() {
        MatchType t = MatchType.TEST;
        assertFalse(match(t, innings(a, b, t, 400, 10)).isFollowOnAvailable());
        assertFalse(match(t, innings(a, b, t, 400, 10), inProgress(innings(b, a, t, 100, 5))).isFollowOnAvailable());
        assertFalse(match(t, innings(a, b, t, 400, 10), innings(b, a, t, 150, 10), inProgress(innings(b, a, t, 50, 1)))
                .isFollowOnAvailable(), "only straight after the second innings");
    }

    @Test
    void followOnCanBeEnforcedAfterADeclaration() {
        MatchType t = MatchType.TEST;
        assertTrue(match(t, innings(a, b, t, 400, 10), declared(b, a, 150)).isFollowOnAvailable());
    }

    @Test
    void noFollowOnOnceTimeHasRunOut() {
        MatchType t = MatchType.TEST;
        Match match = match(t, innings(a, b, t, 400, 10).overs(200), innings(b, a, t, 100, 3).overs(250));
        assertTrue(match.isComplete());
        assertFalse(match.isFollowOnAvailable());
    }

    @Test
    void limitedOversMatchesHaveNoFollowOn() {
        MatchType t = MatchType.FIFTY_OVER;
        assertEquals(0, t.getFollowOnLead());
        assertFalse(match(t, innings(a, b, t, 400, 10), inProgress(innings(b, a, t, 100, 5))).isFollowOnAvailable());
    }

    @Test
    void theComputerAlwaysEnforcesTheFollowOn() {
        MatchType t = MatchType.TEST;
        assertEquals(a, match(t, innings(b, a, t, 400, 10), innings(a, b, t, 200, 10)).nextBattingTeam());
    }

    @Test
    void sideFollowingOnCanLoseByAnInnings() {
        MatchType t = MatchType.TEST;
        Match match = match(t, innings(a, b, t, 400, 10), innings(b, a, t, 150, 10), innings(b, a, t, 200, 10));
        assertTrue(match.isComplete());
        assertEquals(a, match.result().winner());
        assertEquals("by an innings and 50 runs", match.result().margin());
    }

    @Test
    void sideFollowingOnCanSetATarget() {
        MatchType t = MatchType.TEST;
        Match match = match(t, innings(a, b, t, 400, 10), innings(b, a, t, 150, 10), innings(b, a, t, 350, 10));
        assertFalse(match.isComplete());
        assertTrue(match.isFinalInningsNext());
        assertEquals(a, match.nextBattingTeam());
        assertEquals("A need 101 runs to win", match.situation());

        Match won = match(t, innings(a, b, t, 400, 10), innings(b, a, t, 150, 10), innings(b, a, t, 350, 10),
                innings(a, b, t, 101, 2));
        assertEquals(a, won.result().winner());
        assertEquals("by 8 wickets", won.result().margin());

        Match lost = match(t, innings(a, b, t, 400, 10), innings(b, a, t, 150, 10), innings(b, a, t, 350, 10),
                innings(a, b, t, 90, 10));
        assertEquals(b, lost.result().winner());
        assertEquals("by 10 runs", lost.result().margin());
    }

    @Test
    void theTossDecidesWhoBatsFirst() {
        MatchType t = MatchType.TEST;
        assertNull(match(t).withToss(new Toss(Toss.Coin.HEADS, a, null)).nextBattingTeam(),
                "the user won the toss, so either side may bat first until they choose");
        Match chosen = match(t).withToss(new Toss(Toss.Coin.TAILS, b, a));
        assertEquals(a, chosen.nextBattingTeam(), "the winner chose to bowl first");
        Match started = chosen.withInnings(innings(a, b, t, 300, 10).build());
        assertEquals(chosen.toss(), started.toss(), "the toss stays with the match");
        assertEquals(b, started.nextBattingTeam());
    }

    private static Match withWeather(Match match, MatchWeather weather) {
        return new Match(match.id(), match.inningses(), match.playerTeam(), match.opposingTeam(), match.type(),
                match.toss(), weather);
    }

    @Test
    void aMatchIsInNeutralWeatherUnlessGivenAny() {
        assertEquals(MatchWeather.NEUTRAL, match(MatchType.TEST).weather());
        assertEquals(Weather.NEUTRAL, match(MatchType.TWENTY_OVER).weatherNow());
    }

    @Test
    void theWeatherStaysWithTheMatch() {
        MatchType t = MatchType.TWENTY_OVER;
        MatchWeather weather = new MatchWeather(List.of(Weather.Sky.OVERCAST), true);
        Match match = withWeather(match(t), weather).withToss(new Toss(Toss.Coin.HEADS, a, a))
                .withInnings(innings(a, b, t, 150, 6).build());
        assertEquals(weather, match.weather());
    }

    @Test
    void eachDayOfATestHasItsOwnSky() {
        MatchType t = MatchType.TEST;
        MatchWeather weather = new MatchWeather(List.of(Weather.Sky.OVERCAST, Weather.Sky.CLEAR, Weather.Sky.CLOUDY,
                Weather.Sky.CLOUDY, Weather.Sky.CLOUDY), false);
        assertEquals(new Weather(Weather.Sky.OVERCAST, false), withWeather(match(t), weather).weatherNow());
        Match dayTwo = withWeather(match(t, innings(a, b, t, 300, 10).overs(80),
                inProgress(innings(b, a, t, 50, 1).overs(15))), weather);
        assertEquals(new Weather(Weather.Sky.CLEAR, false), dayTwo.weatherNow());
    }

    @Test
    void aTestHasNoDewEvenIfTheForecastSaysSo() {
        MatchType t = MatchType.TEST;
        Match match = withWeather(match(t, innings(a, b, t, 300, 10), inProgress(innings(b, a, t, 50, 1))),
                new MatchWeather(List.of(Weather.Sky.CLOUDY), true));
        assertFalse(match.weatherNow().dew());
        assertFalse(match.isDewToCome());
    }

    @Test
    void dewSettlesForTheSecondInningsOfALimitedOversMatch() {
        MatchType t = MatchType.FIFTY_OVER;
        MatchWeather dewy = new MatchWeather(List.of(Weather.Sky.CLEAR), true);
        Match first = withWeather(match(t, inProgress(innings(a, b, t, 100, 2))), dewy);
        assertFalse(first.weatherNow().dew());
        assertTrue(first.isDewToCome());
        Match between = withWeather(match(t, innings(a, b, t, 250, 10)), dewy);
        assertFalse(between.weatherNow().dew(), "nothing's bowled until the second innings starts");
        assertTrue(between.isDewToCome());
        Match second = withWeather(match(t, innings(a, b, t, 250, 10), inProgress(innings(b, a, t, 50, 1))), dewy);
        assertEquals(new Weather(Weather.Sky.CLEAR, true), second.weatherNow());
        assertFalse(second.isDewToCome());
    }

    @Test
    void whatIsPlayedAfterALimitedOversMatchIsInItsDew() {
        MatchType t = MatchType.TWENTY_OVER;
        MatchWeather dewy = new MatchWeather(List.of(Weather.Sky.CLEAR), true);
        Match tied = withWeather(match(t, innings(a, b, t, 150, 10), innings(b, a, t, 150, 10)), dewy);
        assertEquals(new Weather(Weather.Sky.CLEAR, true), tied.weatherAfterPlay());
        Match washedOut = withWeather(match(t, innings(a, b, t, 150, 10)), dewy);
        assertTrue(washedOut.weatherAfterPlay().dew(), "a super over comes under the lights whenever the match stopped");
        assertFalse(withWeather(match(t), new MatchWeather(List.of(Weather.Sky.CLEAR), false)).weatherAfterPlay()
                .dew());
        assertFalse(withWeather(match(MatchType.TEST), new MatchWeather(List.of(Weather.Sky.CLEAR), true))
                .weatherAfterPlay().dew());
    }

    @Test
    void noDewIsToComeWithoutAnyInTheForecast() {
        MatchType t = MatchType.TWENTY_OVER;
        assertFalse(match(t, inProgress(innings(a, b, t, 100, 2))).isDewToCome());
    }

    @Test
    void pitchAtASpotFollowsTheMatchesDaysAndFeatures() {
        PitchSpot spot = new PitchSpot(6, 0);
        PitchSurface surface = new PitchSurface(PitchType.DUSTBOWL,
                List.of(new PitchFeature.LowPatch(End.A, new PitchArea(spot, 1, 20))));
        Match match = new Match(1, ImmutableList.of(), a, b,
                MatchType.TEST, null, MatchWeather.NEUTRAL, surface);

        assertEquals(PitchType.DUSTBOWL.at(0, 5), match.pitch());
        assertEquals(match.pitch(), match.pitchAt(End.B, spot));
        assertEquals(surface.at(End.A, spot, 0, 5), match.pitchAt(End.A, spot));
    }

    @Test
    void aMatchIsAtTheNeutralGroundUnlessItSaysOtherwise() {
        assertEquals(MatchGround.NEUTRAL, new Match(1, ImmutableList.of(), a, b, MatchType.TEST).ground());
    }

    @Test
    void theGroundStaysWithTheMatchAsItIsPlayed() {
        MatchGround ground = new MatchGround("Fenside", Boundary.round(66), OptionalLong.of(b.id()));
        Match match = new Match(1, ImmutableList.of(), a, b, MatchType.TWENTY_OVER).withGround(ground)
                .withToss(new Toss(Toss.Coin.HEADS, a, a));

        Match played = match.withInnings(innings(a, b, MatchType.TWENTY_OVER, 150, 6).build());

        assertEquals(ground, played.ground());
        assertEquals(ground, played.beforeLatestInnings().ground());
        assertEquals(ground, played.withFitness(MatchFitness.NONE).ground());
    }

    @Test
    void aGroundsHomeSideIsOneOfTheTwoPlaying() {
        Match match = new Match(1, ImmutableList.of(), a, b, MatchType.TEST);
        MatchGround elsewhere = new MatchGround("Fenside", Boundary.round(66), OptionalLong.of(3));

        assertThrows(IllegalArgumentException.class, () -> match.withGround(elsewhere));
    }
}
