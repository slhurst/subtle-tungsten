package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.cricket.ResultsNews;
import org.merrihurst.subtletungsten.league.cricket.FixtureStakes;
import org.merrihurst.subtletungsten.league.cricket.Press;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CupRound;
import org.merrihurst.subtletungsten.league.competition.Rivalries;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.league.cricket.SideScore;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PressTest {

    private final Career founded = Worlds.founded();
    private final ClubRepository repository = Worlds.CLUBS;
    private final List<Fixture> fixtures = new ArrayList<>();
    private final List<FixtureResult> results = new ArrayList<>();
    private final List<Integer> two = founded.competition().members(CountyPyramid.PYRAMID).get(CountyPyramid.TWO);
    private final int us = two.get(0);
    private final int them = two.get(1);
    private long nextId = 1;

    private Fixture fixture(int week, int home, int away) {
        Fixture fixture = new Fixture(nextId++, founded.season(), week, CricketFormats.T20, CountyPyramid.TWO, 0, home,
                away, false);
        fixtures.add(fixture);
        return fixture;
    }

    private FixtureResult result(Fixture fixture, Outcome outcome) {
        FixtureResult result = new FixtureResult(fixture.id(), outcome.classify(fixture), List.of(), "A result", 1,
                new ScoreSummary(SideScore.NONE, SideScore.NONE));
        results.add(result);
        return result;
    }

    private void played(int week, int home, int away, Outcome outcome) {
        result(fixture(week, home, away), outcome);
    }

    private Career career() {
        return founded.withCompetition(founded.competition().withFixtures(fixtures).withResults(results));
    }

    private Clubs names() {
        return new Clubs(repository, career());
    }

    private String name(int club) {
        return names().club(club).name();
    }

    @Test
    void aSideWithNoFixtureLeftHasNoPreview() {
        played(1, us, them, Outcome.HOME_WIN);

        assertTrue(Press.preview(career(), names(), us).isEmpty());
    }

    @Test
    void theSeasonsFirstPreviewHasNoFormToGoOn() {
        Fixture first = fixture(1, us, them);
        fixture(2, them, us);

        Press.Preview preview = Press.preview(career(), names(), us).orElseThrow();

        assertEquals(first.id(), preview.fixtureId());
        assertTrue(preview.text().contains(name(us) + " host " + name(them)), preview.text());
        assertTrue(preview.text().contains("everything to prove"), preview.text());
        assertFalse(preview.headline().isEmpty());
    }

    @Test
    void aPreviewTellsOfBothSidesFormAndPlaces() {
        for (int week = 1; week <= 4; week++) {
            played(week, us, two.get(2), Outcome.HOME_WIN);
            played(week, them, two.get(3), Outcome.AWAY_WIN);
        }
        fixture(5, us, them);

        String text = Press.preview(career(), names(), us).orElseThrow().text();

        assertTrue(text.contains(name(us) + " have won their last four."), text);
        assertTrue(text.contains(name(them) + " have lost their last four."), text);
        assertTrue(text.contains(name(us) + " are 1st") || text.contains(name(us) + " are 2nd"), text);
    }

    @Test
    void aReactionTellsOfARunAndOfOneEnded() {
        played(1, us, two.get(2), Outcome.HOME_WIN);
        played(2, us, two.get(2), Outcome.HOME_WIN);
        Fixture third = fixture(3, us, two.get(3));
        FixtureResult won = result(third, Outcome.HOME_WIN);

        String reaction = Press.reaction(career(), names(), third, won, us);

        assertTrue(reaction.contains("three wins in a row"), reaction);
        Fixture fourth = fixture(4, us, two.get(3));
        assertTrue(Press.reaction(career(), names(), fourth, result(fourth, Outcome.HOME_WIN), us)
                .contains("four wins in a row"));
        Fixture fifth = fixture(5, two.get(3), us);
        assertTrue(Press.reaction(career(), names(), fifth, result(fifth, Outcome.HOME_WIN), us)
                .contains("unbeaten run of four"));
    }

    @Test
    void aMatchNeverPlayedOutIsNotReactedTo() {
        Fixture washed = fixture(1, us, them);

        assertEquals("", Press.reaction(career(), names(), washed, result(washed, Outcome.ABANDONED), us));
    }

    @Test
    void aCupTiesReactionSaysWhetherTheRunGoesOn() {
        Fixture tie = new Fixture(99, founded.season(), 3, CricketFormats.ONE_DAY, null,
                CupRound.FIRST.number(), us, them, false);
        fixtures.add(tie);

        String won = Press.reaction(career(), names(), tie, result(tie, Outcome.HOME_WIN), us);
        results.clear();
        String lost = Press.reaction(career(), names(), tie, result(tie, Outcome.AWAY_WIN), us);

        assertTrue(won.contains("cup run goes on") || won.contains("march on"), won);
        assertTrue(lost.contains("cup dream is over") || lost.contains("No more cup cricket"), lost);
    }

    @Test
    void aCupFinalIsForTheCup() {
        Fixture last = new Fixture(98, founded.season(), 24, CricketFormats.ONE_DAY, null,
                CupRound.FINAL.number(), us, them, true);
        fixtures.add(last);

        String preview = Press.preview(career(), names(), us).orElseThrow().text();
        String won = Press.reaction(career(), names(), last, result(last, Outcome.HOME_WIN), us);

        assertTrue(preview.contains(name(us) + " meet " + name(them)), preview);
        assertTrue(won.contains("hands on the cup"), won);
    }

    @Test
    void theNewsOfAResultEndsWithTheReaction() {
        Fixture tie = new Fixture(99, founded.season(), 3, CricketFormats.ONE_DAY, null,
                CupRound.FIRST.number(), us, them, false);
        fixtures.add(tie);
        result(tie, Outcome.HOME_WIN);
        Career career = career().withManagement(founded.management()).at(founded.season(), 3);
        int mine = career.userClub().orElseThrow();
        fixtures.set(0, new Fixture(99, founded.season(), 3, CricketFormats.ONE_DAY, null,
                CupRound.FIRST.number(), mine, them, false));
        results.set(0, new FixtureResult(99, Outcome.HOME_WIN.classify(fixtures.getFirst()), List.of(), "A result", 1,
                new ScoreSummary(SideScore.NONE, SideScore.NONE)));
        career = career.withCompetition(career.competition().withFixtures(fixtures).withResults(results));
        List<NewsItem> news = new ArrayList<>();

        new ResultsNews().apply(career, new WeeklyStep.Week(founded.season(), 3, new Clubs(repository, career), null,
                List.of(), java.util.Map.of(), news, new ArrayList<>(), career, career));

        assertEquals(1, news.size(), news.toString());
        assertTrue(news.getFirst().text().matches(".*: A result\\. (The cup run goes on\\.|.* march on\\.)"),
                news.getFirst().text());
    }

    @Test
    void aRunInTellsOfWhatIsStillToBeWonAndLost() {
        // Nobody has a point and there's one match left, so these can still go up and can still go down
        Fixture last = fixture(22, us, them);

        Press.Preview preview = Press.preview(career(), names(), us).orElseThrow();

        assertTrue(preview.headline().contains("Survival") || preview.headline().contains("stay up"),
                preview.headline());
        assertTrue(preview.text().contains("not yet safe from the drop"), preview.text());
        assertTrue(Press.reaction(career(), names(), last, result(last, Outcome.HOME_WIN), us)
                .contains("fight to stay up"));
    }

    @Test
    void aDerbyIsMadeMuchOf() {
        var derby = repository.rivalries().stream().filter(r -> Rivalries.derby(r.strength())).findFirst()
                .orElseThrow();
        Fixture meeting = fixture(1, derby.clubId(), derby.otherClubId());

        String preview = Press.preview(career(), names(), derby.clubId()).orElseThrow().text();
        String won = Press.reaction(career(), names(), meeting, result(meeting, Outcome.HOME_WIN), derby.clubId());

        assertTrue(preview.contains("nobody will need reminding"), preview);
        assertTrue(won.contains("Bragging rights") || won.contains("savoured"), won);
    }

    @Test
    void beatingASideWellAboveIsAnUpset() {
        for (int week = 1; week <= 3; week++) {
            played(week, us, two.get(2), Outcome.AWAY_WIN);
            played(week, them, two.get(3), Outcome.HOME_WIN);
        }
        Fixture meeting = fixture(4, us, them);
        // Plenty left to play, so no fight takes up the reaction's room
        for (int week = 5; week < 5 + FixtureStakes.RUN_IN; week++) {
            fixture(week, us, them);
        }

        String reaction = Press.reaction(career(), names(), meeting, result(meeting, Outcome.HOME_WIN), us);

        assertTrue(reaction.contains("An upset"), reaction);
    }
}
