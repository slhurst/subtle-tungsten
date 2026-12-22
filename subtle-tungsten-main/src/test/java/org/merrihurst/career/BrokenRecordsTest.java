package org.merrihurst.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.records.Bests;
import org.merrihurst.subtletungsten.league.cricket.records.BrokenRecords;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BrokenRecordsTest {

    private final Career founded = Worlds.founded();
    private final int club = founded.userClub().orElseThrow();
    private final Division division = founded.competition().divisions().get(club);
    private final int other = founded.competition().divisions().keySet().stream().filter(id -> id != club)
            .findFirst().orElseThrow();
    private final LeaguePlayer batter = founded.market().players().getFirst();
    private final int season = founded.season();

    private Bests.Performance score(int value, int week, int by) {
        return new Bests.Performance(value, 0, 0, List.of(batter.id()), by, other == by ? club : other, season,
                week);
    }

    private Bests.Key clubKey(int side, Bests.Kind kind) {
        return Bests.Key.club(side, Category.MEN, CricketFormats.T20, kind);
    }

    private List<BrokenRecords.Broken> broken(Bests.Board... boards) {
        Career career = founded.withExtension(Bests.EXTENSION, new Bests(List.of(boards)));
        return BrokenRecords.of(career, new Clubs(Worlds.CLUBS, career));
    }

    private String name(int side) {
        return new Clubs(Worlds.CLUBS, founded).club(side).name();
    }

    @Test
    void aBestThatWentAboveAnEarlierOneIsABrokenRecord() {
        List<BrokenRecords.Broken> broken = broken(new Bests.Board(clubKey(club, Bests.Kind.SCORE),
                List.of(score(101, 3, club), score(90, 1, club))));

        assertEquals(List.of(new BrokenRecords.Broken(name(club) + "'s highest T20 score: " + batter.name()
                + ", 101 against " + name(other), season, 3)), broken);
        assertEquals(season * 100 + 3, broken.getFirst().stamp());
    }

    @Test
    void theFirstOfItsKindBreaksNothing() {
        assertEquals(List.of(), broken(new Bests.Board(clubKey(club, Bests.Kind.SCORE),
                List.of(score(101, 3, club), score(90, 3, club)))));
    }

    @Test
    void aRecordBelowTheFloorIsNotWorthTellingOf() {
        assertEquals(List.of(), broken(new Bests.Board(clubKey(club, Bests.Kind.SCORE),
                List.of(score(60, 3, club), score(50, 1, club)))));
    }

    @Test
    void anotherClubsRecordIsNotTheUsers() {
        assertEquals(List.of(), broken(new Bests.Board(clubKey(other, Bests.Kind.SCORE),
                List.of(score(101, 3, other), score(90, 1, other)))));
    }

    @Test
    void aRecordOfTheUsersDivisionOrTheCupIsTheirsWhoeverBrokeIt() {
        Bests.Performance figures = new Bests.Performance(6, 12, 0, List.of(batter.id()), other, club, season, 4);
        Bests.Performance earlier = new Bests.Performance(5, 20, 0, List.of(batter.id()), other, club, season, 2);

        List<BrokenRecords.Broken> broken = broken(
                new Bests.Board(Bests.Key.competition(division.name(), Category.MEN, CricketFormats.T20,
                        Bests.Kind.FIGURES), List.of(figures, earlier)),
                new Bests.Board(Bests.Key.competition(Bests.CUP, Category.MEN, CricketFormats.T20,
                        Bests.Kind.FIGURES), List.of(figures, earlier)),
                new Bests.Board(Bests.Key.competition("ELSEWHERE", Category.MEN, CricketFormats.T20,
                        Bests.Kind.FIGURES), List.of(figures, earlier)));

        assertEquals(2, broken.size());
        String told = "'s best T20 figures: " + batter.name() + ", 6 for 12 for " + name(other) + " against "
                + name(club);
        String divisionName = division.inSentence();
        assertEquals(Character.toUpperCase(divisionName.charAt(0)) + divisionName.substring(1) + told,
                broken.get(0).text());
        assertEquals("The " + founded.sport().structure().cupName(Category.MEN) + told, broken.get(1).text());
    }

    @Test
    void eachKindIsToldOfInItsOwnWords() {
        Bests.Performance stand = new Bests.Performance(120, 1, 3, List.of(batter.id(), -1), club, other, season,
                5);
        Bests.Performance total = new Bests.Performance(240, 10, 0, List.of(), club, other, season, 5);
        Bests.Performance matchFigures = new Bests.Performance(11, 90, 0, List.of(batter.id()), club, other, season,
                5);
        Bests.Performance old = new Bests.Performance(1, 0, 1, List.of(), club, other, season - 1, 9);

        List<String> told = broken(
                new Bests.Board(clubKey(club, Bests.Kind.PARTNERSHIP), List.of(stand, old)),
                new Bests.Board(clubKey(club, Bests.Kind.TOTAL), List.of(total, old)),
                new Bests.Board(Bests.Key.club(club, Category.MEN, CricketFormats.FOUR_DAY, Bests.Kind.MATCH_FIGURES),
                        List.of(matchFigures, old)),
                new Bests.Board(Bests.Key.competition(division.name(), Category.MEN, CricketFormats.T20,
                        Bests.Kind.TOTAL), List.of(total, old)))
                .stream().map(BrokenRecords.Broken::text).toList();

        assertEquals(List.of(
                name(club) + "'s highest T20 partnership: " + batter.name() + " and A former player, 120 unbroken"
                        + " for the 3rd wicket against " + name(other),
                name(club) + "'s highest T20 total: 240 all out against " + name(other),
                name(club) + "'s best four-day match figures: " + batter.name() + ", 11 for 90 against "
                        + name(other),
                told(division.inSentence()) + "'s highest T20 total: " + name(club) + "'s 240 all out against "
                        + name(other)), told);
    }

    private static String told(String words) {
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    @Test
    void recordsOfLongAgoAreLeftOut() {
        assertEquals(List.of(), broken(new Bests.Board(clubKey(club, Bests.Kind.SCORE),
                List.of(new Bests.Performance(101, 0, 0, List.of(batter.id()), club, other, season - 2, 3),
                        new Bests.Performance(90, 0, 0, List.of(batter.id()), club, other, season - 3, 3)))));
    }

    @Test
    void theWomensGameIsNotTheMensManagers() {
        assertEquals(List.of(), broken(new Bests.Board(Bests.Key.club(club, Category.WOMEN, CricketFormats.T20,
                Bests.Kind.SCORE), List.of(score(101, 3, club), score(90, 1, club)))));
    }
}
