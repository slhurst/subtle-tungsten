package org.merrihurst.subtletungsten.league.cricket.records;

import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.moment.RecordBars;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.league.cricket.InningsScore;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.league.cricket.SideScore;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecordBookTest {

    private static final Fixture FIXTURE = new Fixture(1, 2030, 3, CricketFormats.T20, CountyPyramid.ONE, 0, 1, 2, false);

    private static InningsScore innings(int club, int runs, int score, int wickets, int conceded, int stand) {
        return new InningsScore(club, runs, 5, 120, false,
                List.of(new InningsScore.Batting(10 * club, "Batter " + club, score, 50, false)),
                List.of(new InningsScore.Bowling(10 * club + 1, "Bowler " + club, 24, conceded, wickets)),
                List.of(new InningsScore.Partnership(2, stand, 1, "A", 2, "B", false)));
    }

    private static FixtureResult result(Outcome outcome, String summary, InningsScore... innings) {
        return new FixtureResult(1, outcome.classify(FIXTURE), List.of(), summary, 1,
                new ScoreSummary(SideScore.NONE, SideScore.NONE, List.of(innings)));
    }

    private static RecordBook played(RecordBook book, int score, int wickets, int conceded) {
        return book.after(FIXTURE, result(Outcome.AWAY_WIN, "Two won by 5 wickets",
                innings(1, 170, score, wickets, conceded, 90), innings(2, 171, 20, 1, 30, 40)), 1, Category.MEN);
    }

    private static int value(RecordBook book, RecordKind kind, int ground, int wicket) {
        return book.find(kind, Category.MEN, CricketFormats.T20, ground, wicket).orElseThrow().value();
    }

    @Test
    void aMatchSetsEveryKindOfRecord() {
        RecordBook book = played(RecordBook.EMPTY, 90, 4, 20);

        assertEquals(90, value(book, RecordKind.HIGHEST_SCORE, 0, 0));
        assertEquals(4, value(book, RecordKind.BEST_FIGURES, 0, 0));
        assertEquals(90, value(book, RecordKind.PARTNERSHIP, 0, 2));
        assertEquals(171, value(book, RecordKind.HIGHEST_TOTAL, 0, 0));
        assertEquals(171, value(book, RecordKind.HIGHEST_CHASE, 1, 0));
        // The figures of the first innings' bowlers are the second side's
        assertEquals(2, book.find(RecordKind.BEST_FIGURES, Category.MEN, CricketFormats.T20, 0, 0).orElseThrow()
                .clubId());
    }

    @Test
    void onlyABetterPerformanceTakesARecord() {
        RecordBook book = played(RecordBook.EMPTY, 90, 4, 20);

        assertEquals(book, played(book, 90, 4, 20));
        assertEquals(19, played(book, 50, 4, 19).find(RecordKind.BEST_FIGURES, Category.MEN, CricketFormats.T20,
                0, 0).orElseThrow().against());
    }

    @Test
    void aBrokenRecordIsOnlyNewsOnceItIsWorthIt() {
        RecordBook book = played(RecordBook.EMPTY, 60, 3, 20);

        assertTrue(RecordBook.broken(RecordBook.EMPTY, book).isEmpty(), "the first of its kind breaks nothing");
        assertTrue(RecordBook.broken(book, played(book, 70, 4, 20)).isEmpty());
        assertEquals(List.of(RecordKind.HIGHEST_SCORE, RecordKind.BEST_FIGURES),
                RecordBook.broken(book, played(book, 100, 5, 20)).stream().map(RecordBook.Mark::kind).toList());
    }

    @Test
    void theBarsAreTheRecordsButNoLowerThanWhatIsWorthCelebrating() {
        RecordBars low = played(RecordBook.EMPTY, 40, 2, 20).bars(Category.MEN, CricketFormats.T20);
        assertEquals(RecordKind.HIGHEST_SCORE.floor(CricketFormats.T20) - 1, low.score());
        assertEquals(RecordKind.BEST_FIGURES.floor(CricketFormats.T20) - 1, low.wickets());

        RecordBars high = played(RecordBook.EMPTY, 120, 6, 12).bars(Category.MEN, CricketFormats.T20);
        assertEquals(120, high.score());
        assertEquals(6, high.wickets());
        assertEquals(12, high.runs());

        RecordBars none = RecordBook.EMPTY.bars(Category.MEN, CricketFormats.T20);
        assertEquals(0, none.score());
        assertEquals(0, none.wickets());
    }

    @Test
    void aTieSettledOtherwiseIsNoChase() {
        RecordBook book = RecordBook.EMPTY.after(FIXTURE, result(Outcome.AWAY_WIN, "Match tied: Two won",
                innings(1, 170, 20, 1, 20, 9), innings(2, 170, 20, 1, 30, 9)), 1, Category.MEN);

        assertTrue(book.marks().stream().noneMatch(m -> m.kind() == RecordKind.HIGHEST_CHASE));
    }

    @Test
    void namesOfThoseWhoHaveGoneAreRemembered() {
        assertEquals(Map.of(3, "Gone"), RecordBook.EMPTY.remembering(Map.of(3, "Gone")).former());
    }
}
