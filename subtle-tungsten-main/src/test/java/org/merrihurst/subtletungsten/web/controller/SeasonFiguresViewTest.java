package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.Worlds;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.sport.StatBook;
import org.merrihurst.career.squad.CareerRecord;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.CricketLine;
import org.merrihurst.subtletungsten.league.cricket.CricketStatBook;
import org.merrihurst.subtletungsten.league.cricket.SeasonReview;
import org.merrihurst.subtletungsten.league.cricket.records.Splits;

import java.util.List;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.*;

class SeasonFiguresViewTest {

    private static final Career CAREER = Worlds.founded();
    private static final Clubs NAMES = new Clubs(Worlds.CLUBS, CAREER);

    @Test
    void aLeaderOfTheUsersClubIsMarkedAndAMissingAverageIsLeftOut() {
        SeasonReview.Leaders leaders = new SeasonReview.Leaders(null,
                List.of(new SeasonReview.Leader(1, "A Batter", 18, 10, 600, 50.0)),
                List.of(new SeasonReview.Leader(2, "A Bowler", 3, 10, 40, null)),
                List.of(new SeasonReview.Leader(3, "A Past Fielder", 0, 10, 12, null)));
        CareerHistoryController.LeadersView view = CareerHistoryController.leaders(leaders, NAMES, OptionalInt.of(18));
        assertEquals("Challenge Cup", view.competition());
        assertEquals(List.of("Runs", "Wickets", "Catches"),
                view.boards().stream().map(CareerHistoryController.BoardView::heading).toList());
        CareerHistoryController.LeaderView batter = view.boards().get(0).leaders().getFirst();
        assertTrue(batter.mine());
        assertEquals("50.00", batter.average());
        assertEquals(NAMES.club(18).name(), batter.club());
        assertFalse(view.boards().get(1).leaders().getFirst().mine());
        assertNull(view.boards().get(1).leaders().getFirst().average());
        assertNull(view.boards().get(2).leaders().getFirst().club());
        assertFalse(CareerHistoryController.leaders(leaders, NAMES, OptionalInt.empty()).boards().getFirst().leaders()
                .getFirst().mine());
        assertEquals(CountyPyramid.TWO.label(), CareerHistoryController.leaders(new SeasonReview.Leaders(CountyPyramid.TWO,
                List.of(), List.of(), List.of()), NAMES, OptionalInt.empty()).competition());
    }

    @Test
    void aSeasonLineNamesEveryClubAndCountsTheOvers() {
        CricketLine line = new CricketLine(4, 6, 4, 200, 300, 90, 125, 80, 5, 3, 2, 0);
        CareerRecord record = new CareerRecord(List.of(
                new CareerRecord.Entry(2028, 18, CountyPyramid.ONE, CricketFormats.T20, line),
                new CareerRecord.Entry(2028, 3, CountyPyramid.TWO, CricketFormats.T20, line)));
        List<SquadController.SeasonFigures> seasons = SquadController.seasons(CricketStatBook.INSTANCE, record, NAMES);
        assertEquals(1, seasons.size());
        SquadController.SeasonFigures season = seasons.getFirst();
        assertEquals(2028, season.season());
        assertEquals(NAMES.club(18).name() + ", " + NAMES.club(3).name(), season.clubs());
        assertEquals("t20", season.line().label());
        List<String> cells = season.line().cells().stream().map(StatBook.Cell::text).toList();
        List<String> headings = CricketStatBook.INSTANCE.figureColumns().stream().map(StatBook.Column::heading)
                .toList();
        assertEquals(headings.size(), cells.size());
        assertEquals("4", cells.get(headings.indexOf("NO")));
        assertEquals("41.4", cells.get(headings.indexOf("Overs")));
        assertEquals("160", cells.get(headings.lastIndexOf("Runs")), "the runs conceded");
    }

    @Test
    void theCareerFiguresAreAddedUpByFormatWithEachCompetitionBeneath() {
        CricketLine line = new CricketLine(4, 6, 4, 200, 300, 90, 125, 80, 5, 3, 2, 0);
        CareerRecord record = new CareerRecord(List.of(
                new CareerRecord.Entry(2028, 18, CountyPyramid.ONE, CricketFormats.T20, line),
                new CareerRecord.Entry(2028, 18, CountyPyramid.ONE, CricketFormats.FOUR_DAY, line),
                new CareerRecord.Entry(2029, 18, null, CricketFormats.T20, line),
                new CareerRecord.Entry(2029, 18, CountyPyramid.ONE, CricketFormats.T20, line)));

        List<SquadController.Figures> formats = SquadController.figures(CricketStatBook.INSTANCE, record);
        assertEquals(List.of("four day", "t20"), formats.stream().map(SquadController.Figures::label).toList());
        assertEquals(List.of(4, 12), formats.stream().map(SquadController.Figures::matches).toList());

        List<SquadController.Figures> competitions = SquadController.competitions(CricketStatBook.INSTANCE, record);
        assertEquals(List.of(CountyPyramid.ONE.label() + ", four day", CountyPyramid.ONE.label() + ", t20",
                        "Challenge Cup, t20"),
                competitions.stream().map(SquadController.Figures::label).toList());
        assertEquals(List.of(4, 8, 4), competitions.stream().map(SquadController.Figures::matches).toList());
    }

    @Test
    void competitionsAreLeftOutWhereTheyWouldOnlyRepeatTheFormats() {
        CricketLine line = new CricketLine(4, 6, 4, 200, 300, 90, 125, 80, 5, 3, 2, 0);
        CareerRecord record = new CareerRecord(List.of(
                new CareerRecord.Entry(2028, 18, CountyPyramid.ONE, CricketFormats.T20, line),
                new CareerRecord.Entry(2029, 18, CountyPyramid.ONE, CricketFormats.T20, line)));
        assertEquals(List.of(), SquadController.competitions(CricketStatBook.INSTANCE, record));
        assertEquals(8, SquadController.figures(CricketStatBook.INSTANCE, record).getFirst().matches());
    }

    @Test
    void aLineOfSplitsLeavesOutWhatItHasNoneOf() {
        PlayerSplits.Row bowled = PlayerSplits.row("2nd", new Splits.Line(CricketFormats.FOUR_DAY,
                Splits.Kind.INNINGS, 2, 0, 0, 0, 0, 0, 62, 31, 2));
        assertEquals(List.of("-", "-", "-", "-", "-", "-"), List.of(bowled.batted(), bowled.notOut(), bowled.runs(),
                bowled.highScore(), bowled.average(), bowled.strikeRate()));
        assertEquals(List.of("10.2", "31", "2", "15.50", "3.00"), List.of(bowled.overs(), bowled.conceded(),
                bowled.wickets(), bowled.bowlingAverage(), bowled.economy()));
        PlayerSplits.Row batted = PlayerSplits.row("1", new Splits.Line(CricketFormats.FOUR_DAY,
                Splits.Kind.POSITION, 1, 3, 2, 120, 200, 80, 0, 0, 0));
        assertEquals(List.of("3", "1", "120", "80", "60.00", "60.00"), List.of(batted.batted(), batted.notOut(),
                batted.runs(), batted.highScore(), batted.average(), batted.strikeRate()));
        assertEquals("-", batted.overs());
    }

    @Test
    void aPlayerWithoutSplitsHasNoFormatsOfThem() {
        assertEquals(List.of(), PlayerSplits.of(CAREER, 1).splitFormats());
        Career split = CAREER.withExtension(Splits.EXTENSION, new Splits(java.util.Map.of(1, List.of(
                new Splits.Line(CricketFormats.T20, Splits.Kind.PITCH, 3, 1, 1, 20, 12, 20, 0, 0, 0),
                new Splits.Line(CricketFormats.FOUR_DAY, Splits.Kind.INNINGS, 1, 1, 1, 20, 12, 20, 0, 0, 0)))));
        List<PlayerSplits.Format> formats = PlayerSplits.of(split, 1).splitFormats();
        assertEquals(List.of("four day", "t20"), formats.stream().map(PlayerSplits.Format::label).toList());
        assertTrue(formats.getFirst().open());
        assertFalse(formats.get(1).open());
        assertEquals("1st", formats.getFirst().innings().getFirst().label());
        assertEquals("Road", formats.get(1).pitches().getFirst().label());
    }
}
