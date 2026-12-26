package org.merrihurst.subtletungsten.model;

import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * How rain during a limited-overs match takes overs from each side, and what that does to the result.
 */
class MatchRainTest {

    private static final MatchType T20 = MatchType.TWENTY_OVER;

    private final Team a = Teams.numbered("A", 1, "A");
    private final Team b = Teams.numbered("B", 2, "B");

    private static Stoppage rain(int from, int overs) {
        return new Stoppage(Stoppage.Cause.RAIN, from, overs);
    }

    private Match match(Stoppage stoppage, Innings... inningses) {
        return new Match(1, ImmutableList.copyOf(Arrays.asList(inningses)), a, b, T20, null,
                MatchWeather.NEUTRAL.withStoppages(List.of(stoppage)));
    }

    private Innings first(int runs, int overs) {
        return InningsFixtures.innings(a, b, T20).runs(runs).overs(overs).build();
    }

    private InningsFixtures.Builder chase(int runs, int overs) {
        return InningsFixtures.innings(b, a, T20).runs(runs).overs(overs);
    }

    @Test
    void rainStillToComeTakesNothing() {
        Match match = match(rain(10, 6), InningsFixtures.innings(a, b, T20).overs(9).inProgress().build());

        assertEquals(20, match.oversAvailableToLatestInnings());
        assertEquals(0, match.oversLostToWeather());
    }

    @Test
    void timeLostInTheFirstInningsIsShared() {
        Match match = match(rain(10, 6), InningsFixtures.innings(a, b, T20).overs(10).inProgress().build());

        assertEquals(17, match.oversAvailableToLatestInnings());
    }

    @Test
    void anOddOverLostComesOffBothSides() {
        Match match = match(rain(10, 5), InningsFixtures.innings(a, b, T20).overs(10).inProgress().build());

        assertEquals(17, match.oversAvailableToLatestInnings());
        assertEquals(3, match.oversLostToWeather());
    }

    @Test
    void theSecondSideLosesWhatTheFirstCannot() {
        Match match = match(rain(18, 10), InningsFixtures.innings(a, b, T20).overs(18).inProgress().build());

        assertEquals(18, match.oversAvailableToLatestInnings());
        assertEquals(12, match(rain(18, 10), first(100, 18)).maxOversForNextInnings());
    }

    @Test
    void timeLostBetweenTheInningsComesOffTheChase() {
        Match match = match(rain(20, 8), first(160, 20));

        assertEquals(12, match.maxOversForNextInnings());
    }

    @Test
    void aWomensMatchIsRevisedByTheWomensRule() {
        // Eight overs are lost to the chase, so its target is what twelve overs are worth of the first innings
        Match mens = match(rain(20, 8), first(160, 20));
        Match womens = mens.withCategory(Category.WOMEN);
        RainRule rule = RainRule.of(T20, Category.WOMEN);

        assertEquals(rule.target(160, 1, rule.resources(12, 0)), womens.target());
        assertNotEquals(mens.target(), womens.target());
    }

    @Test
    void aWomensChaseIsSetTheWomensTargetAndPar() {
        Innings chasing = chase(40, 5).inProgress().build();
        Match womens = match(rain(25, 6), first(160, 20), chasing).withCategory(Category.WOMEN);
        RainRule rule = RainRule.of(T20, Category.WOMEN);
        double left = 1 - rule.resourcesLost(15, 9, 0);

        womens.applyRain();

        assertEquals(rule.target(160, 1, left), chasing.getRunsToWin());
        assertEquals(rule.parScore(160, 1, left, 9, 0), womens.parScore().orElseThrow());
    }

    @Test
    void aChaseIsJudgedAgainstItsTarget() {
        Innings second = chase(101, 12).build();
        second.setRunsToWin(100);

        MatchResult result = match(rain(20, 8), first(160, 20), second).result();

        assertEquals(b, result.winner());
        assertEquals("by 10 wickets (DLS method)", result.margin());
    }

    @Test
    void aChaseCutOffShortOfParLosesByTheShortfall() {
        Innings second = chase(70, 8).build();
        second.setRunsToWin(81);

        MatchResult result = match(rain(28, 12), first(160, 20), second).result();

        assertEquals("A won by 10 runs (DLS method)", result.summary());
        assertEquals(160, result.winnerRuns());
    }

    @Test
    void aChaseCutOffOnParIsATie() {
        Innings second = chase(80, 8).build();
        second.setRunsToWin(81);

        assertTrue(match(rain(28, 12), first(160, 20), second).result().isTie());
    }

    @Test
    void aChaseCutOffTooSoonHasNoResult() {
        Innings second = chase(30, 4).build();
        second.setRunsToWin(41);

        MatchResult result = match(rain(24, 16), first(160, 20), second).result();

        assertEquals("No result", result.summary());
        assertFalse(result.isTie());
    }

    @Test
    void aTargetPassedBeforeTheFewestOversStillWins() {
        Innings second = chase(60, 4).build();
        second.setRunsToWin(60);

        assertEquals(b, match(rain(24, 16), first(160, 20), second).result().winner());
    }

    @Test
    void rainThatLeavesTooFewOversForTheChaseEndsTheMatch() {
        Match match = match(rain(10, 34), first(60, 10));

        assertTrue(match.isComplete());
        assertTrue(match.result().noResult());
    }

    @Test
    void aWashoutBeforeTheStartHasNoResult() {
        Match match = match(rain(0, 20));

        assertTrue(match.isComplete());
        assertTrue(match.result().noResult());
    }

    @Test
    void timeLostAfterASideIsBowledOutComesOffTheChase() {
        Innings out = InningsFixtures.innings(a, b, T20).runs(60).wickets(10).overs(12).build();

        assertEquals(14, match(rain(12, 6), out).maxOversForNextInnings());
    }

    @Test
    void aSideBowledOutInAShortenedChaseStillLoses() {
        Innings second = InningsFixtures.innings(b, a, T20).runs(30).wickets(10).overs(4).build();
        second.setRunsToWin(41);

        MatchResult result = match(rain(24, 16), first(160, 20), second).result();

        assertEquals(a, result.winner());
        assertFalse(result.noResult());
    }

    @Test
    void equalLossesLeaveTheTargetOneMoreThanTheFirstInnings() {
        Match match = match(rain(0, 5), first(120, 15));

        assertEquals(121, match.target());
    }

    @Test
    void aShortenedChaseHasALowerTargetAndAParScore() {
        Innings second = chase(30, 6).inProgress().build();
        Match match = match(rain(26, 6), first(160, 20), second);

        match.applyRain();

        assertEquals(match.target(), second.getRunsToWin());
        assertTrue(second.getRunsToWin() < 161);
        assertEquals(14, second.getMaxOvers());
        assertTrue(match.parScore().getAsInt() < second.getRunsToWin());
        assertEquals("Rain stopped play", match.currentBreak().title());
        assertEquals("This innings is now 14 overs long. The target is " + second.getRunsToWin() + ".",
                match.currentBreak().detail());
    }

    @Test
    void aRevisedTargetAlreadyPassedEndsTheChase() {
        Innings second = chase(150, 10).inProgress().build();
        Match match = match(rain(30, 9), first(160, 20), second);

        match.applyRain();

        assertEquals(b, match.result().winner());
    }

    @Test
    void rainThatLeavesNoChaseEndsTheFirstInnings() {
        Innings opening = InningsFixtures.innings(a, b, T20).overs(10).inProgress().build();
        Match match = match(rain(10, 34), opening);

        match.applyRain();

        assertEquals(InningsStatus.COMPLETE, opening.getStatus());
        assertTrue(match.result().noResult());
    }

    @Test
    void anInningsRainHasNotReachedIsLeftAlone() {
        Innings opening = InningsFixtures.innings(a, b, T20).overs(10).inProgress().build();
        Match match = match(rain(15, 6), opening);

        match.applyRain();

        assertEquals(20, opening.getMaxOvers());
        assertNull(match.currentBreak());
        assertTrue(match.parScore().isEmpty());
    }
}
