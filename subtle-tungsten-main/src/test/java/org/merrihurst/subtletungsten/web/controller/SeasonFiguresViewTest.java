package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.CricketStatBook;
import org.merrihurst.subtletungsten.league.cricket.SeasonReview;
import org.merrihurst.subtletungsten.league.sport.StatBook;
import org.merrihurst.subtletungsten.league.cricket.CricketLine;
import org.merrihurst.subtletungsten.league.squad.CareerRecord;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;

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
}
