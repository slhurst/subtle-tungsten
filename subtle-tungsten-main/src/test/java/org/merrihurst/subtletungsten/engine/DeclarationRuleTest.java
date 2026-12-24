package org.merrihurst.subtletungsten.engine;

import java.util.List;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.MatchWeather;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.DeclarationRule.Situation;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.Collections;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.merrihurst.subtletungsten.engine.DeclarationRule.shouldDeclare;
import static org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures.innings;

class DeclarationRuleTest {

    private static final Team US = team(1);
    private static final Team THEM = team(2);

    private static Team team(long id) {
        return Teams.numbered("Team " + id, id, id + "-");
    }

    /**
     * @return {@code count} overs, each scoring {@code runsPerOver} off its first ball
     */
    private static ImmutableList<Over> overs(int count, int runsPerOver) {
        Player batter = US.players().getFirst();
        Player bowler = THEM.players().getLast();
        ImmutableList.Builder<BallResult> balls = ImmutableList.builder();
        balls.add(new BallResult(runsPerOver, false, batter, null));
        Collections.nCopies(5, new BallResult(0, false, batter, null)).forEach(balls::add);
        Over over = new Over(bowler, balls.build(), batter, US.players().get(1));
        return ImmutableList.copyOf(Collections.nCopies(count, over));
    }

    @Test
    void aFourDaySideAsksMoreOfATargetThanATestSide() {
        Situation situation = new Situation(3, 300, 400, 100, 0.75);

        assertTrue(shouldDeclare(MatchType.TEST, situation));
        assertFalse(shouldDeclare(MatchType.FOUR_DAY, situation));
        assertTrue(shouldDeclare(MatchType.FOUR_DAY, new Situation(3, 300, 460, 100, 0.75)));
    }

    @Test
    void aSideBattingFirstBatsOnToABigTotal() {
        assertFalse(shouldDeclare(new Situation(1, 500, 500, 340, 0.25)));
        assertTrue(shouldDeclare(new Situation(1, 650, 650, 340, 0.25)));
    }

    @Test
    void aSideSettlesForLessAsThePitchWears() {
        assertFalse(shouldDeclare(new Situation(1, 480, 480, 340, 0.25)));
        assertTrue(shouldDeclare(new Situation(1, 480, 480, 220, 0.5)));
    }

    @Test
    void aSideBattingSecondOnlyDeclaresWellAhead() {
        assertFalse(shouldDeclare(new Situation(2, 600, 100, 200, 0.55)), "a lead of 100 isn't enough");
        assertTrue(shouldDeclare(new Situation(2, 600, 200, 200, 0.55)));
    }

    @Test
    void aSideShortOfTimeDeclaresOnACompetitiveTotal() {
        assertFalse(shouldDeclare(new Situation(1, 320, 320, 181, 0.2)), "there's still time");
        assertTrue(shouldDeclare(new Situation(1, 320, 320, 180, 0.2)));
        assertFalse(shouldDeclare(new Situation(1, 299, 299, 180, 0.2)), "not yet competitive");
        assertTrue(shouldDeclare(new Situation(1, 320, 320, 20, 0.2)));
        assertFalse(shouldDeclare(new Situation(1, 320, 320, 19, 0.2)), "too late to bowl anyone out");
    }

    @Test
    void aSideBattingSecondShortOfTimeDeclaresOnceWellAhead() {
        assertFalse(shouldDeclare(new Situation(2, 320, 149, 150, 0.2)));
        assertTrue(shouldDeclare(new Situation(2, 250, 150, 150, 0.2)));
    }

    @Test
    void aSideSettingATargetLeavesTimeToBowlTheOtherSideOut() {
        assertFalse(shouldDeclare(new Situation(3, 200, 300, 100, 0.75)), "they could score 3 an over");
        assertTrue(shouldDeclare(new Situation(3, 300, 400, 100, 0.75)), "they'd need 4 an over");
        assertTrue(shouldDeclare(new Situation(3, 300, 450, 200, 0.55)), "nobody chases 450");
    }

    @Test
    void aSideSettingATargetWithNoTimeLeftBatsOn() {
        assertFalse(shouldDeclare(new Situation(3, 300, 400, 19, 0.95)));
    }

    @Test
    void anEveningUnderTheLightsIsWorthDeclaringForOnLess() {
        assertFalse(shouldDeclare(new Situation(1, 460, 460, 340, 0.25)));
        assertTrue(shouldDeclare(new Situation(1, 460, 460, 340, 0.25, 6, 30)));
        assertFalse(shouldDeclare(new Situation(1, 260, 260, 340, 0.25, 8, 30)), "there are runs to come");
        assertTrue(shouldDeclare(new Situation(1, 260, 260, 340, 0.25, 9, 30)), "only the last pair is in");
        assertTrue(shouldDeclare(new Situation(2, 500, 140, 340, 0.25, 5, 30)));
        assertFalse(shouldDeclare(new Situation(2, 300, -20, 340, 0.25, 9, 30)), "behind, every run counts");
        assertFalse(shouldDeclare(new Situation(3, 300, 410, 200, 0.55)));
        assertTrue(shouldDeclare(new Situation(3, 300, 410, 200, 0.55, 5, 30)));
        assertFalse(shouldDeclare(new Situation(4, 700, 300, 200, 0.55, 5, 30)));
    }

    @Test
    void aSideBehindNeverDeclares() {
        assertFalse(shouldDeclare(new Situation(3, 100, -50, 200, 0.55)));
    }

    @Test
    void theSideBattingLastNeverDeclares() {
        assertFalse(shouldDeclare(new Situation(4, 700, 300, 200, 0.55)));
    }

    @Test
    void aOneDayMatchIsNeverDeclared() {
        Match match = new Match(1, ImmutableList.of(), US, THEM, MatchType.FIFTY_OVER);
        assertFalse(DeclarationRule.forNextInnings(match, US).apply(overs(49, 36)));
        assertFalse(DeclarationRule.forSingleInnings(MatchType.TWENTY_OVER).apply(overs(19, 36)));
    }

    @Test
    void theRuleForAMatchCountsTheRunsAlreadyScored() {
        // They made 100 in 60 overs, so after 130 overs of our reply we're 290 or 420 ahead
        Match match = new Match(1, ImmutableList.of(innings(THEM, US, MatchType.TEST).runs(100).wickets(10).overs(60).build()),
                US, THEM, MatchType.TEST);
        assertFalse(DeclarationRule.forNextInnings(match, US).apply(overs(130, 3)), "390 is short of the big total");
        assertTrue(DeclarationRule.forNextInnings(match, US).apply(overs(130, 4)));
    }

    @Test
    void aSingleInningsIsTakenAsTheFirstOfAMatch() {
        assertFalse(DeclarationRule.forSingleInnings(MatchType.TEST).apply(overs(100, 5)));
        assertTrue(DeclarationRule.forSingleInnings(MatchType.TEST).apply(overs(130, 5)));
    }

    @Test
    void timeLostToRainMakesASideSettleForLess() {
        MatchWeather wet = MatchWeather.NEUTRAL.withStoppages(List.of(new Stoppage(Stoppage.Cause.RAIN, 10, 100)));
        Match dry = new Match(1, ImmutableList.of(), US, THEM, MatchType.TEST);
        Match rained = new Match(1, ImmutableList.of(), US, THEM, MatchType.TEST, null, wet);

        assertFalse(DeclarationRule.forNextInnings(dry, US).apply(overs(100, 5)));
        assertTrue(DeclarationRule.forNextInnings(rained, US).apply(overs(100, 5)));
    }

    /** A Test in which they have been bowled out for 100 and we are about to bat. */
    private static Match afterTheirHundred() {
        return new Match(1, ImmutableList.of(innings(THEM, US, MatchType.TEST).runs(100).wickets(10).overs(60).build()),
                US, THEM, MatchType.TEST);
    }

    /** Overs that each went for a different number of runs, so that no two are the same over. */
    private static ImmutableList<Over> differentOvers(int count, int extraRuns) {
        ImmutableList.Builder<Over> overs = ImmutableList.builder();
        for (int i = 0; i < count; i++) {
            overs.addAll(overs(1, i % 5 + extraRuns));
        }
        return overs.build();
    }

    @Test
    void aRuleAskedAfterEveryOverDecidesAsOneAskedForTheFirstTime() {
        Match match = afterTheirHundred();
        Function<ImmutableList<Over>, Boolean> followed = DeclarationRule.forNextInnings(match, US);
        Function<ImmutableList<Over>, Boolean> single = DeclarationRule.forSingleInnings(MatchType.TEST);
        ImmutableList<Over> all = differentOvers(200, 2);
        int declaredAfter = 0;

        for (int bowled = 1; bowled <= all.size(); bowled++) {
            ImmutableList<Over> overs = all.subList(0, bowled);
            boolean declares = DeclarationRule.forNextInnings(match, US).apply(overs);
            assertEquals(declares, followed.apply(overs), bowled + " overs");
            assertEquals(DeclarationRule.forSingleInnings(MatchType.TEST).apply(overs), single.apply(overs),
                    bowled + " overs of an innings by itself");
            declaredAfter = declares && declaredAfter == 0 ? bowled : declaredAfter;
        }
        assertTrue(declaredAfter > 1 && declaredAfter < all.size(), "the answer changes as the runs mount");
    }

    @Test
    void aRuleShownOtherOversCountsThemFromTheFirst() {
        Match match = afterTheirHundred();
        Function<ImmutableList<Over>, Boolean> rule = DeclarationRule.forNextInnings(match, US);
        ImmutableList<Over> slow = differentOvers(140, 0);
        ImmutableList<Over> quick = differentOvers(140, 3);
        assertFalse(rule.apply(slow));

        // As many overs but none of them the same, and then fewer of them
        assertEquals(DeclarationRule.forNextInnings(match, US).apply(quick), rule.apply(quick));
        assertTrue(rule.apply(quick));
        assertEquals(DeclarationRule.forNextInnings(match, US).apply(quick.subList(0, 60)),
                rule.apply(quick.subList(0, 60)));
        assertFalse(rule.apply(slow));
    }
}
