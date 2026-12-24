package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.FollowOnRule.Judgement;
import org.merrihurst.subtletungsten.engine.FollowOnRule.Situation;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchFitness;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FollowOnRuleTest {

    private static final Team US = team("Us", 1);
    private static final Team THEM = team("Them", 2);

    private static Team team(String name, long id) {
        return Teams.numbered(name, id, name, (i, b) -> b.bowling(40 + i).keeper(i == 1));
    }

    /** A Test with plenty of time left, in which nothing but the lead given leans much either way. */
    private static Situation test(int lead) {
        return new Situation(lead, 280, 0, 0.38, 60, 0.7, 5, PitchType.GREEN_SEAMER);
    }

    private static Judgement judge(Situation situation) {
        return FollowOnRule.judge(MatchType.TEST, situation);
    }

    private static Situation with(Situation s, int oversLeft, double oversToRain) {
        return new Situation(s.lead(), oversLeft, oversToRain, s.progress(), s.oversInField(), s.tiredness(), s.edge(),
                s.pitch());
    }

    private static Situation with(Situation s, double tiredness, double edge, PitchType pitch) {
        return new Situation(s.lead(), s.oversLeft(), s.oversToRain(), s.progress(), s.oversInField(), tiredness, edge,
                pitch);
    }

    @Test
    void aBigLeadIsEnforcedAndASmallOneIsnt() {
        Judgement big = judge(test(350));
        assertTrue(big.enforce());
        assertEquals("a lead of 350 could win it without batting again", big.reason());

        Judgement small = judge(test(205));
        assertFalse(small.enforce());
        assertEquals("a lead of 205 could still leave a chase in the last innings", small.reason());
    }

    @Test
    void aSideShortOfTimeAlwaysEnforcesIt() {
        Judgement rushed = judge(with(test(205), 130, 0));
        assertTrue(rushed.enforce());
        assertEquals("there isn't time to bat again and still bowl them out", rushed.reason());
    }

    @Test
    void aForecastOfRainCanLeaveTooLittleTime() {
        Situation tight = with(test(205), 200, 0);
        assertFalse(judge(tight).enforce());

        Judgement gloomy = judge(with(test(205), 200, 40));
        assertTrue(gloomy.enforce());
        assertEquals("rain may take too much time to bat again and still bowl them out", gloomy.reason());
    }

    @Test
    void tiredBowlersAreRested() {
        assertTrue(judge(with(test(270), 0.4, 5, PitchType.GREEN_SEAMER)).enforce());

        Judgement tired = judge(with(test(270), 1.5, 5, PitchType.GREEN_SEAMER));
        assertFalse(tired.enforce());
        assertEquals("the bowlers need a rest after 60 overs in the field", tired.reason());
    }

    @Test
    void theOtherSideIsLeftToBatLastOnAPitchThatWillTurn() {
        Judgement turning = judge(with(test(265), 0.7, 5, PitchType.DUSTBOWL));
        assertFalse(turning.enforce());
        assertEquals("the pitch will be at its hardest for whoever bats last", turning.reason());
        assertTrue(judge(with(test(265), 0.7, 5, PitchType.ROAD)).enforce());
    }

    @Test
    void aStrongAttackIsBackedToDoItAgain() {
        Judgement strong = judge(with(test(255), 0.7, 15, PitchType.GREEN_SEAMER));
        assertTrue(strong.enforce());
        assertEquals("the attack is good enough to bowl them out twice running", strong.reason());
        assertFalse(judge(with(test(255), 0.7, -5, PitchType.GREEN_SEAMER)).enforce());
    }

    @Test
    void aMissedCallIsTheOtherOneWithItsOwnReason() {
        Judgement judgement = judge(test(350));
        assertFalse(judgement.missed().enforce());
        assertNotEquals(judgement.reason(), judgement.missed().reason());
        assertEquals(judgement, judgement.missed().missed());
    }

    private static Match match(MatchWeather weather, int firstOvers, int secondOvers) {
        return new Match(1, ImmutableList.of(
                InningsFixtures.innings(US, THEM, MatchType.TEST).runs(450).wickets(10).overs(firstOvers).build(),
                InningsFixtures.innings(THEM, US, MatchType.TEST).runs(200).wickets(10).overs(secondOvers).build()),
                US, THEM, MatchType.TEST, null, weather);
    }

    @Test
    void theSituationIsReadFromTheMatch() {
        Situation situation = FollowOnRule.situationOf(match(new MatchWeather(List.of(Weather.Sky.CLEAR), false), 110, 70));

        assertEquals(250, situation.lead());
        assertEquals(70, situation.oversInField());
        assertEquals(0, situation.oversToRain());
        assertEquals(PitchType.BALANCED, situation.pitch());
    }

    @Test
    void theDrawingInOfTheDaysCounts() {
        List<Weather.Sky> skies = List.of(Weather.Sky.OVERCAST);
        double usual = FollowOnRule.situationOf(match(new MatchWeather(skies, false), 110, 70)).oversToRain();
        double september = FollowOnRule.situationOf(match(new MatchWeather(skies, false, List.of(),
                TimeOfYear.SEPTEMBER.badLightCost()), 110, 70)).oversToRain();

        assertTrue(september > usual + 3, september + " against " + usual);
    }

    @Test
    void theForecastCountsButNotTheRainToCome() {
        MatchWeather clear = new MatchWeather(List.of(Weather.Sky.CLEAR), false);
        MatchWeather gloomy = new MatchWeather(List.of(Weather.Sky.CLEAR, Weather.Sky.CLEAR, Weather.Sky.OVERCAST,
                Weather.Sky.OVERCAST, Weather.Sky.OVERCAST), false);

        assertTrue(FollowOnRule.situationOf(match(gloomy, 110, 70)).oversToRain() > 20);
        assertEquals(FollowOnRule.judge(match(clear, 110, 70)), FollowOnRule.judge(match(clear.withStoppages(
                List.of(new Stoppage(Stoppage.Cause.RAIN, 300, 100))), 110, 70)), "nobody knows it will rain");
    }

    @Test
    void tirednessBroughtIntoTheMatchCounts() {
        Match fresh = match(MatchWeather.NEUTRAL, 100, 60);
        Map<String, Double> carried = new HashMap<>();
        US.players().forEach(p -> carried.put(p.name(), 20.0));
        Match weary = fresh.withFitness(new MatchFitness(carried, Map.of(), Map.of(), 0, Map.of(),
                fresh.fitness().history()));

        assertTrue(FollowOnRule.situationOf(weary).tiredness() > FollowOnRule.situationOf(fresh).tiredness());
    }

    @Test
    void aBowlerWhoHasBrokenDownIsNoPartOfTheAttack() {
        Match match = match(MatchWeather.NEUTRAL, 100, 60);
        Player best = US.players().getLast();
        double before = FollowOnRule.situationOf(match).edge();

        match.getLatestInnings().injure(best);

        assertTrue(FollowOnRule.situationOf(match).edge() < before);
    }

    @Test
    void itIsOnlyAskedWhenTheFollowOnIsAvailable() {
        Innings only = InningsFixtures.innings(US, THEM, MatchType.TEST).runs(450).wickets(10).build();
        Match early = new Match(1, ImmutableList.of(only), US, THEM, MatchType.TEST);
        assertThrows(IllegalArgumentException.class, () -> FollowOnRule.judge(early));
    }

    @Test
    void aMissedCallWithNothingBehindItHasAVaguerReason() {
        // Everything leans one way, so nothing the captain weighs is a reason for the other
        assertEquals("more runs would put the match beyond them",
                judge(with(test(350), 0.4, 15, PitchType.ROAD)).missed().reason());
        assertEquals("it's the quickest way to win",
                judge(with(test(205), 1.5, -5, PitchType.DUSTBOWL)).missed().reason());
    }
}
