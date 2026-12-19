package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.career.UserEvents;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.moment.Stakes;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.versus.CupRound;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.league.cricket.SideScore;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FixtureStakesTest {

    private final Career founded = Worlds.founded();
    private final List<Fixture> fixtures = new ArrayList<>();
    private final List<FixtureResult> results = new ArrayList<>();
    private long nextId = 1;

    private List<Integer> clubs(Division division) {
        return founded.competition().members(CountyPyramid.PYRAMID).get(division);
    }

    private Fixture fixture(Division division, CompetitionFormat format, int home, int away) {
        Fixture fixture = new Fixture(nextId++, founded.season(), 22, format, division, 0, home, away, false);
        fixtures.add(fixture);
        return fixture;
    }

    /** A four-day match the home side has won. */
    private void homeWin(Division division, int home, int away) {
        Fixture played = fixture(division, CricketFormats.FOUR_DAY, home, away);
        results.add(new FixtureResult(played.id(), Outcome.HOME_WIN.classify(played), List.of(), "Home win", 4,
                new ScoreSummary(SideScore.NONE, SideScore.NONE)));
    }

    private Fixture cupTie(CupRound round) {
        return new Fixture(99, founded.season(), 24, CricketFormats.ONE_DAY, null, round.number(), 1, 2,
                round == CupRound.FINAL);
    }

    private Stakes stakes(Fixture fixture) {
        return FixtureStakes.of(founded.withCompetition(founded.competition().withFixtures(fixtures)
                .withResults(results)), fixture);
    }

    /** Leaves the first club of the division clear at the top and the last two adrift at the bottom. */
    private void settle(Division division) {
        List<Integer> clubs = clubs(division);
        int leader = clubs.getFirst();
        List<Integer> bottom = clubs.subList(clubs.size() - 2, clubs.size());
        for (int club : clubs.subList(0, clubs.size() - 2)) {
            homeWin(division, club, bottom.get(0));
            homeWin(division, club, bottom.get(1));
        }
        homeWin(division, leader, bottom.get(0));
        homeWin(division, leader, bottom.get(1));
    }

    @Test
    void aCupTieMattersMoreTheLaterTheRound() {
        assertEquals(FixtureStakes.CUP_TIE, stakes(cupTie(CupRound.FIRST_QUALIFYING)));
        assertEquals(FixtureStakes.CUP_TIE, stakes(cupTie(CupRound.QUARTER_FINAL)));
        assertEquals(FixtureStakes.CUP_SEMI_FINAL, stakes(cupTie(CupRound.SEMI_FINAL)));
        assertEquals(FixtureStakes.CUP_FINAL, stakes(cupTie(CupRound.FINAL)));
        assertTrue(FixtureStakes.CUP_FINAL.lift() > FixtureStakes.CUP_SEMI_FINAL.lift());
        assertTrue(FixtureStakes.CUP_SEMI_FINAL.lift() > FixtureStakes.CUP_TIE.lift());
    }

    @Test
    void aLeagueFixtureEarlyInTheSeasonIsPlayedForItself() {
        Career weekOne = Worlds.ENGINE.advance(founded, UserEvents.NONE).career();
        Fixture first = Worlds.ENGINE.own(weekOne).getFirst();
        assertEquals(Stakes.NONE, FixtureStakes.of(weekOne, first));
    }

    @Test
    void aFixtureThatCanSettleTheTitleIsADecider() {
        List<Integer> one = clubs(CountyPyramid.ONE);
        // Nobody has a point, and these two have one match left, so either can still finish top
        Fixture last = fixture(CountyPyramid.ONE, CricketFormats.T20, one.get(0), one.get(1));
        assertEquals(FixtureStakes.TITLE, stakes(last));
    }

    @Test
    void aFixtureThatCanSettlePromotionOrRelegationIsADecider() {
        for (Division division : List.of(CountyPyramid.TWO, CountyPyramid.FOUR, CountyPyramid.NATIONAL_NORTH)) {
            List<Integer> clubs = clubs(division);
            Fixture last = fixture(division, CricketFormats.T20, clubs.get(0), clubs.get(1));
            assertEquals(FixtureStakes.PROMOTION_OR_RELEGATION, stakes(last), division.label());
        }
    }

    @Test
    void aFixtureBetweenClubsWithNothingLeftToPlayForIsPlayedForItself() {
        settle(CountyPyramid.ONE);
        List<Integer> one = clubs(CountyPyramid.ONE);
        // Mid-table, a win short of the leader and a long way clear of the bottom two
        Fixture last = fixture(CountyPyramid.ONE, CricketFormats.T20, one.get(2), one.get(3));
        assertEquals(Stakes.NONE, stakes(last));
    }

    @Test
    void oneClubWithSomethingToPlayForMakesItADecider() {
        settle(CountyPyramid.TWO);
        List<Integer> two = clubs(CountyPyramid.TWO);
        // Second and third are level, with one promotion place between them and a match each to play
        Fixture last = fixture(CountyPyramid.TWO, CricketFormats.T20, two.get(1), two.get(two.size() - 1));
        assertEquals(FixtureStakes.PROMOTION_OR_RELEGATION, stakes(last));
    }

    @Test
    void theBottomClubsOfTheLeaguePlayToStayUp() {
        settle(CountyPyramid.ONE);
        List<Integer> one = clubs(CountyPyramid.ONE);
        // The bottom two are far behind the rest, so can't escape; but give one of the rest a long losing run...
        int bottom = one.getLast();
        Fixture hopeless = fixture(CountyPyramid.ONE, CricketFormats.T20, bottom, one.get(2));
        assertEquals(Stakes.NONE, stakes(hopeless), "too far adrift for one match to save them");
        fixtures.remove(hopeless);
        // ...and a four-day match is worth enough to nobody here either, but two wins' worth of matches would be
        Fixture oneOfThree = fixture(CountyPyramid.ONE, CricketFormats.FOUR_DAY, bottom, one.get(2));
        fixture(CountyPyramid.ONE, CricketFormats.FOUR_DAY, bottom, one.get(3));
        assertEquals(FixtureStakes.PROMOTION_OR_RELEGATION, stakes(oneOfThree));
    }

    @Test
    void aClubWithMoreThanItsRunInLeftIsNotYetPlayingADecider() {
        List<Integer> one = clubs(CountyPyramid.ONE);
        Fixture next = fixture(CountyPyramid.ONE, CricketFormats.T20, one.get(0), one.get(1));
        for (int i = 0; i < FixtureStakes.RUN_IN; i++) {
            fixture(CountyPyramid.ONE, CricketFormats.T20, one.get(0), one.get(2));
            fixture(CountyPyramid.ONE, CricketFormats.T20, one.get(1), one.get(3));
        }
        assertEquals(Stakes.NONE, stakes(next));
    }
}
