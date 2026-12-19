package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.squad.Candidate;
import org.merrihurst.subtletungsten.league.cricket.CricketLine;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.league.squad.Selection;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the team sheet tells the user about each player they might pick.
 */
class SquadPickCandidacyTest {

    @Test
    void aCandidateShowsTheirDisciplinesAndFigures() {
        LeaguePlayer player = Worlds.founded().market().players().getFirst();
        PlayerCondition condition = new PlayerCondition(3, 0, 1, 0, 4);
        CricketLine figures = new CricketLine(5, 8, 6, 240, 400, 90, 120, 90, 3, 2, 1, 0);
        SquadPickController.Candidacy candidacy = SquadPickController.candidacy(
                new Candidate(player, condition, true), new Selection(List.of(0), List.of(0), 0), 0, 1, figures);
        assertEquals(Cricketer.player(player).battingAttributes().overallRating(), candidacy.batting());
        assertEquals(Cricketer.player(player).bowlingAttributes().overallRating(), candidacy.bowling());
        assertEquals(4, candidacy.appearances());
        assertEquals("240 at 40.00", candidacy.runs());
        assertEquals("3 at 30.00", candidacy.wickets());
        assertTrue(candidacy.styleInFull().startsWith(Cricketer.player(player).battingAttributes().hand().description() + ", "),
                candidacy.styleInFull());
        assertTrue(candidacy.style().matches("[LR]HB, [A-Z]{1,3}"), candidacy.style());
    }

    @Test
    void aBatterNeverOutAndABowlerWithoutAWicketHaveNoAverage() {
        LeaguePlayer player = Worlds.founded().market().players().getFirst();
        CricketLine figures = new CricketLine(2, 2, 0, 75, 100, 50, 60, 40, 0, 0, 0, 0);
        SquadPickController.Candidacy candidacy = SquadPickController.candidacy(
                new Candidate(player, new PlayerCondition(0, 0, 1, 0, 2), true),
                new Selection(List.of(0), List.of(0), 0), 0, 1, figures);
        assertEquals("75, never out", candidacy.runs());
        assertEquals("0", candidacy.wickets());
    }

    @Test
    void stylesAreInAScorebooksShorthand() {
        assertEquals("LHB, SLA", SquadPickController.style(Players.named("A").batting(50, BattingHand.LEFT)
                .bowling(50, BowlingArm.LEFT, BowlingStyle.FINGER_SPIN).build()));
        assertEquals("RHB, RFM", SquadPickController.style(Players.named("B").batting(50)
                .bowling(50, BowlingArm.RIGHT, BowlingStyle.FAST_MEDIUM).build()));
    }

    @Test
    void aCandidateWhoHasNotPlayedTheFormatHasNoFigures() {
        LeaguePlayer player = Worlds.founded().market().players().getFirst();
        SquadPickController.Candidacy candidacy = SquadPickController.candidacy(
                new Candidate(player, new PlayerCondition(0, 0, 1, 0, 0), true),
                new Selection(List.of(0), List.of(0), 0), 0, 1, CricketLine.NONE);
        assertEquals("-", candidacy.runs());
        assertEquals("-", candidacy.wickets());
    }
}
