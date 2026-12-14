package org.merrihurst.subtletungsten.model;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * How rain and bad light take time out of a match. A Test has days of 90 overs in sessions of 30.
 */
class MatchStoppageTest {

    private static final MatchType TEST = MatchType.TEST;

    private final Team a = team("A", 1);
    private final Team b = team("B", 2);

    private static Team team(String name, long id) {
        return Teams.numbered(name, id, name);
    }

    private static Stoppage rain(int from, int overs) {
        return new Stoppage(Stoppage.Cause.RAIN, from, overs);
    }

    private static Stoppage light(int from, int overs) {
        return new Stoppage(Stoppage.Cause.BAD_LIGHT, from, overs);
    }

    private Match match(MatchType type, List<Stoppage> stoppages, Innings... inningses) {
        return new Match(1, ImmutableList.copyOf(Arrays.asList(inningses)), a, b, type, null,
                MatchWeather.NEUTRAL.withStoppages(stoppages));
    }

    private Innings going(int overs) {
        return InningsFixtures.innings(a, b, TEST).overs(overs).inProgress().build();
    }

    private Innings allOut(Team batting, Team bowling, int runs, int overs) {
        return InningsFixtures.innings(batting, bowling, TEST).runs(runs).wickets(10).overs(overs).build();
    }

    @Test
    void rainTakesTimeOutOfAMatch() {
        Match match = match(TEST, List.of(rain(10, 12)), going(10));

        assertEquals(22, match.oversElapsed());
        assertEquals(12, match.oversLostToWeather());
        assertEquals(new BreakInPlay("Rain stopped play", "12 overs lost to rain.", "Resume play"),
                match.currentBreak());
        assertNull(match.currentInterval());
        assertEquals(450 - 22 + 10, match.oversAvailableToLatestInnings());
    }

    @Test
    void aStoppageStillToComeIsNotAllowedFor() {
        Match match = match(TEST, List.of(rain(100, 50)), going(10));

        assertEquals(10, match.oversElapsed());
        assertEquals(0, match.oversLostToWeather());
        assertNull(match.currentBreak());
        assertEquals(440, match.maxOversForNextInnings());
    }

    @Test
    void playGoesOnOnceTheStoppageHasBeenShown() {
        Match match = match(TEST, List.of(rain(10, 12)), going(11));

        assertEquals(23, match.oversElapsed());
        assertNull(match.currentBreak());
        assertEquals(12, match.oversLostToWeather());
    }

    @Test
    void rainToTheEndOfASessionBringsOnTheBreak() {
        BreakInPlay shown = match(TEST, List.of(rain(20, 10)), going(20)).currentBreak();

        assertEquals(new BreakInPlay("Lunch on day 1", "10 overs lost to rain.", "Resume play"), shown);
    }

    @Test
    void aBreakReachedIsShownEvenIfTheNextDayIsWashedOut() {
        Match match = match(TEST, List.of(rain(90, 90)), going(90));

        assertEquals(new BreakInPlay("Stumps on day 1", "90 overs lost to rain.", "Start day 3"), match.currentBreak());
        assertEquals(3, match.day());
    }

    @Test
    void badLightEndsADayEarly() {
        Match match = match(TEST, List.of(light(80, 10)), going(80));

        assertEquals(new BreakInPlay("Stumps on day 1", "10 overs lost to bad light.", "Start day 2"),
                match.currentBreak());
    }

    @Test
    void rainThenBadLightAreBothNamed() {
        BreakInPlay shown = match(TEST, List.of(rain(70, 10), light(80, 10)), going(70)).currentBreak();

        assertEquals("20 overs lost to rain and bad light.", shown.detail());
    }

    @Test
    void aScheduledBreakCostsNothing() {
        assertEquals(new BreakInPlay("Lunch on day 1", null, "Resume play"),
                match(TEST, List.of(), going(30)).currentBreak());
    }

    @Test
    void rainCanDelayTheStart() {
        Match match = match(TEST, List.of(rain(0, 25)));

        assertEquals(25, match.oversElapsed());
        assertEquals(25, match.oversLostToWeather());
        assertEquals(425, match.maxOversForNextInnings());
    }

    @Test
    void aChangeOfInningsDuringRainCostsNothingMore() {
        Match match = match(TEST, List.of(rain(10, 12)), allOut(a, b, 100, 10));

        assertEquals(22, match.oversElapsed());
        assertEquals(12, match.oversLostToWeather());
    }

    @Test
    void aChangeOfInningsOutlastingAShortShowerStillCostsItsTime() {
        assertEquals(12, match(TEST, List.of(rain(10, 1)), allOut(a, b, 100, 10)).oversElapsed());
    }

    @Test
    void rainCanFallDuringAChangeOfInnings() {
        assertEquals(12, match(TEST, List.of(rain(11, 1)), allOut(a, b, 100, 10)).oversElapsed(),
                "the shower is over before the change is");
        Match longer = match(TEST, List.of(rain(11, 9)), allOut(a, b, 100, 10));
        assertEquals(20, longer.oversElapsed());
        assertEquals("8 overs lost to rain.", longer.currentBreak().detail());
    }

    @Test
    void anInningsEndingAtABreakThatRainFollowsShowsBoth() {
        Match match = match(TEST, List.of(rain(30, 5)), allOut(a, b, 100, 30));

        assertEquals(35, match.oversElapsed(), "a change of innings at a break costs nothing");
        assertEquals(new BreakInPlay("Lunch on day 1", "5 overs lost to rain.", "Resume play"), match.currentBreak());
    }

    @Test
    void rainCanLeaveAMatchDrawn() {
        Innings chasing = InningsFixtures.innings(b, a, TEST).runs(10).overs(10).inProgress().build();
        chasing.setRunsToWin(100);
        Innings[] inningses = {allOut(a, b, 300, 100), allOut(b, a, 250, 100), allOut(a, b, 150, 100), chasing};
        Match dry = match(TEST, List.of(), inningses);
        assertFalse(dry.isComplete());

        Match wet = match(TEST, List.of(rain(310, 140)), inningses);
        assertTrue(wet.isComplete());
        assertTrue(wet.result().drawn());
        assertNull(wet.currentBreak(), "there's nothing to resume");
    }

    @Test
    void aDelayedLimitedOversMatchGivesEachSideTheSameFewerOvers() {
        MatchType t = MatchType.TWENTY_OVER;
        Match first = match(t, List.of(rain(0, 8)));
        assertEquals(12, first.oversPerInnings());
        assertEquals(12, first.maxOversForNextInnings());
        assertEquals(8, first.oversLostToWeather());

        Match chase = match(t, List.of(rain(0, 8)),
                InningsFixtures.innings(a, b, t).runs(100).wickets(3).overs(12).build());
        assertEquals(12, chase.maxOversForNextInnings());
        assertEquals(12, chase.oversElapsed(), "the pitch is only worn by the overs bowled");
        assertNull(chase.currentBreak());
    }

    @Test
    void anInningsThatHasBowledAllItNowCanIsOver() {
        Innings innings = going(10);

        innings.cutShort(11);
        assertEquals(InningsStatus.IN_PROGRESS, innings.getStatus());
        assertEquals(11, innings.getMaxOvers());
        innings.cutShort(20);
        assertEquals(11, innings.getMaxOvers(), "time lost is never given back");
        innings.cutShort(10);
        assertEquals(InningsStatus.COMPLETE, innings.getStatus());
        innings.cutShort(5);
        assertEquals(10, innings.getMaxOvers());
    }

    @Test
    void theClockIsWhereTakingItOverByOverPutsIt() {
        // A delayed start, a shower, two stoppages back to back and one that runs into the next
        List<Stoppage> stoppages = List.of(rain(0, 3), rain(20, 1), light(47, 6), rain(53, 9), rain(100, 30));
        for (int overs = 1; overs <= 110; overs++) {
            int elapsed = Stoppage.playResumes(stoppages, 0);
            int lost = elapsed;
            for (int over = 0; over < overs; over++) {
                int resumes = Stoppage.playResumes(stoppages, elapsed + 1);
                lost += resumes - (elapsed + 1);
                elapsed = resumes;
            }

            Match match = match(TEST, stoppages, going(overs));

            assertEquals(elapsed, match.oversElapsed(), "after " + overs + " overs");
            assertEquals(lost, match.oversLostToWeather(), "after " + overs + " overs");
        }
    }
}
