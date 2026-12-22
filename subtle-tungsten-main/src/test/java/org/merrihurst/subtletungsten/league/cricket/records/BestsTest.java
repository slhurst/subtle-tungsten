package org.merrihurst.subtletungsten.league.cricket.records;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.career.versus.Outcome;
import org.merrihurst.subtletungsten.engine.moment.RecordBars;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFigures;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.InningsScore;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.merrihurst.subtletungsten.league.cricket.SideScore;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BestsTest {

    private static final int HOME = 1;
    private static final int AWAY = 2;
    private static final int AMATEURS = 3;

    private static Fixture fixture(long id, int week, int home, int away) {
        return new Fixture(id, 2030, week, CricketFormats.T20, CountyPyramid.ONE, 0, home, away, false);
    }

    private static InningsScore innings(int club, int total, int score, int wickets, int conceded, int stand) {
        return new InningsScore(club, total, 5, 120, false,
                List.of(new InningsScore.Batting(10 * club, "Batter", score, 50, false)),
                List.of(new InningsScore.Bowling(10 * club + 1, "Bowler", 24, conceded, wickets)),
                List.of(new InningsScore.Partnership(3, stand, 1, "A", 2, "B", true)));
    }

    private static Bests.Played played(Fixture fixture, List<PlayerPerformance> performances, InningsScore... innings) {
        return new Bests.Played(fixture, new FixtureResult(fixture.id(), Outcome.DRAW.classify(fixture),
                performances, "", 1, new ScoreSummary(SideScore.NONE, SideScore.NONE, List.of(innings))),
                Category.MEN);
    }

    private static Bests.Played match(long id, int score) {
        Fixture fixture = fixture(id, (int) id, HOME, AWAY);
        return played(fixture, List.of(), innings(HOME, 150, score, 3, 30, 60), innings(AWAY, 140, 20, 1, 40, 30));
    }

    private static Bests after(Bests bests, Bests.Played... played) {
        return bests.after(List.of(played), side -> side != AMATEURS);
    }

    private static List<Integer> values(Bests bests, Bests.Key key) {
        return bests.top(key).stream().map(Bests.Performance::value).toList();
    }

    @Test
    void aMatchGoesOnTheSeasonsTheSidesAndTheCompetitionsLists() {
        Bests bests = after(Bests.EMPTY, match(1, 70));

        assertEquals(List.of(70, 20), values(bests, Bests.Key.season(Category.MEN, CricketFormats.T20,
                Bests.Kind.SCORE)));
        assertEquals(List.of(70), values(bests, Bests.Key.club(HOME, Category.MEN, CricketFormats.T20,
                Bests.Kind.SCORE)));
        assertEquals(List.of(150), values(bests, Bests.Key.fixture(HOME, AWAY, Category.MEN, CricketFormats.T20,
                Bests.Kind.TOTAL)));
        assertEquals(List.of(150, 140), values(bests, Bests.Key.competition(CountyPyramid.ONE.name(), Category.MEN,
                CricketFormats.T20, Bests.Kind.TOTAL)));
        // The first innings' bowler bowled for the side that fielded
        assertEquals(AWAY, bests.top(Bests.Key.club(AWAY, Category.MEN, CricketFormats.T20, Bests.Kind.FIGURES))
                .getFirst().clubId());
        assertEquals(List.of(), bests.top(Bests.Key.season(Category.MEN, CricketFormats.T20, Bests.Kind.TOTAL)),
                "a season keeps no totals");
    }

    @Test
    void aListKeepsOnlyItsBestFewAndTheFirstOfEqualsStaysAbove() {
        Bests bests = Bests.EMPTY;
        for (int i = 1; i <= 8; i++) {
            bests = after(bests, match(i, 50 + i));
        }
        bests = after(bests, match(9, 58));
        Bests.Key club = Bests.Key.club(HOME, Category.MEN, CricketFormats.T20, Bests.Kind.SCORE);

        assertEquals(List.of(58, 58, 57, 56, 55), values(bests, club));
        assertEquals(8, bests.top(club).getFirst().week());
        assertEquals(1, bests.top(Bests.Key.fixture(HOME, AWAY, Category.MEN, CricketFormats.T20,
                Bests.Kind.SCORE)).size());
    }

    @Test
    void cheaperFiguresBetterEqualWickets() {
        Fixture fixture = fixture(1, 1, HOME, AWAY);
        Bests bests = after(Bests.EMPTY, played(fixture, List.of(), innings(HOME, 100, 10, 4, 30, 10),
                innings(AWAY, 100, 10, 4, 20, 10)));

        assertEquals(List.of(20, 30), bests.top(Bests.Key.season(Category.MEN, CricketFormats.T20,
                Bests.Kind.FIGURES)).stream().map(Bests.Performance::against).toList());
    }

    @Test
    void anAmateurSideKeepsNoListsOfItsOwn() {
        Fixture tie = new Fixture(1, 2030, 1, CricketFormats.ONE_DAY, null, 1, HOME, AMATEURS, false);
        Bests bests = after(Bests.EMPTY, played(tie, List.of(), innings(HOME, 200, 90, 2, 40, 80),
                innings(AMATEURS, 100, 30, 3, 50, 20)));

        assertTrue(bests.boards().stream().noneMatch(b -> b.key().club() == AMATEURS
                || b.key().opponent() == AMATEURS));
        assertEquals(List.of(200, 100), values(bests, Bests.Key.competition(Bests.CUP, Category.MEN,
                CricketFormats.ONE_DAY, Bests.Kind.TOTAL)));
    }

    @Test
    void onlyAFourDayMatchHasMatchFigures() {
        PlayerPerformance tenFor = new PlayerPerformance(21, AWAY,
                new CricketFigures(0, 0, 0, 0, 0, 120, 90, 10, 6, 0, 0, 40));
        Fixture fourDay = new Fixture(1, 2030, 1, CricketFormats.FOUR_DAY, CountyPyramid.ONE, 0, HOME, AWAY, false);

        Bests t20 = after(Bests.EMPTY, played(fixture(1, 1, HOME, AWAY), List.of(tenFor)));
        Bests fourDays = after(Bests.EMPTY, played(fourDay, List.of(tenFor)));

        assertTrue(t20.boards().isEmpty());
        Bests.Performance best = fourDays.top(Bests.Key.club(AWAY, Category.MEN, CricketFormats.FOUR_DAY,
                Bests.Kind.MATCH_FIGURES)).getFirst();
        assertEquals(List.of(10, 90, HOME), List.of(best.value(), best.against(), best.opponentId()));
    }

    @Test
    void aNewSeasonLetsGoOfTheSeasonsListsAlone() {
        Bests bests = after(Bests.EMPTY, match(1, 70));
        Bests next = bests.newSeason();

        assertTrue(next.boards().stream().noneMatch(b -> b.key().reach().seasonal()));
        assertEquals(List.of(70), values(next, Bests.Key.club(HOME, Category.MEN, CricketFormats.T20,
                Bests.Kind.SCORE)));
        assertSame(next, next.newSeason());
    }

    @Test
    void nothingPlayedChangesNothing() {
        Bests bests = after(Bests.EMPTY, match(1, 70));

        assertSame(bests, bests.after(List.of(), _ -> true));
        assertTrue(bests.top(Bests.Key.club(99, Category.MEN, CricketFormats.T20, Bests.Kind.SCORE)).isEmpty());
    }

    @Test
    void aClubsBarsAreItsBestsRaisedToWhatsWorthTellingOf() {
        Fixture fixture = fixture(1, 1, HOME, AWAY);
        Bests bests = after(Bests.EMPTY, played(fixture, List.of(), innings(HOME, 250, 120, 6, 18, 60),
                innings(AWAY, 140, 20, 1, 40, 30)));

        // The home side's batters made 120 and 250 with a stand of 60, and its bowler took 1 for 40
        assertEquals(new RecordBars(120, 4, 0, Collections.nCopies(10, 79), 250),
                bests.bars(Bests.Reach.CLUB, HOME, "", Category.MEN, CricketFormats.T20));
        // The away side's bowler took 6 for 18, which is past the floor
        assertEquals(new RecordBars(79, 6, 18, Collections.nCopies(10, 79), 199),
                bests.bars(Bests.Reach.CLUB, AWAY, "", Category.MEN, CricketFormats.T20));
        assertEquals(new RecordBars(120, 6, 18, Collections.nCopies(10, 79), 250),
                bests.bars(Bests.Reach.COMPETITION, 0, CountyPyramid.ONE.name(), Category.MEN, CricketFormats.T20));
        assertEquals(new RecordBars(0, 0, 0, Collections.nCopies(10, 0), 0),
                bests.bars(Bests.Reach.CLUB, AMATEURS, "", Category.MEN, CricketFormats.T20));
    }
}
