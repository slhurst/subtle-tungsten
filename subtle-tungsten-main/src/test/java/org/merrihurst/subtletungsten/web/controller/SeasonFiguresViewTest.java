package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.SeasonReview;
import org.merrihurst.subtletungsten.league.squad.CareerLine;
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
        assertTrue(view.runs().getFirst().mine());
        assertEquals("50.00", view.runs().getFirst().average());
        assertEquals(NAMES.club(18).name(), view.runs().getFirst().club());
        assertFalse(view.wickets().getFirst().mine());
        assertNull(view.wickets().getFirst().average());
        assertNull(view.catches().getFirst().club());
        assertFalse(CareerHistoryController.leaders(leaders, NAMES, OptionalInt.empty()).runs().getFirst().mine());
        assertEquals(CountyPyramid.TWO.label(), CareerHistoryController.leaders(new SeasonReview.Leaders(CountyPyramid.TWO,
                List.of(), List.of(), List.of()), NAMES, OptionalInt.empty()).competition());
    }

    @Test
    void aSeasonLineNamesEveryClubAndCountsTheOvers() {
        CareerLine line = new CareerLine(4, 6, 4, 200, 300, 90, 125, 80, 5, 3, 2, 0);
        CareerRecord record = new CareerRecord(List.of(
                new CareerRecord.Entry(2028, 18, CountyPyramid.ONE, CompetitionFormat.T20, line),
                new CareerRecord.Entry(2028, 3, CountyPyramid.TWO, CompetitionFormat.T20, line)));
        List<SquadController.SeasonFigures> seasons = SquadController.seasons(record, NAMES);
        assertEquals(1, seasons.size());
        SquadController.SeasonFigures season = seasons.getFirst();
        assertEquals(2028, season.season());
        assertEquals(NAMES.club(18).name() + ", " + NAMES.club(3).name(), season.clubs());
        assertEquals("t20", season.line().label());
        assertEquals(4, season.line().notOuts());
        assertEquals("41.4", season.line().overs());
        assertEquals(160, season.line().runsConceded());
    }
}
