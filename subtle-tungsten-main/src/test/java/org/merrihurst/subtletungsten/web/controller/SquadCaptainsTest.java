package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.SquadDesk;
import org.merrihurst.subtletungsten.league.career.UserMarket;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.league.cricket.CricketSport;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SquadCaptainsTest {

    private static final SquadDesk DESK = new SquadDesk(Worlds.CLUBS);

    @Test
    void theBestCaptainIsOfferedFirstAndNobodyIsChosenWithoutAnAppointment() {
        Career career = Worlds.founded();
        SquadDesk.SquadView view = DESK.squad(career);
        List<SquadController.CaptainChoice> choices = SquadController.captains(view, null);
        assertEquals(view.rows().size(), choices.size());
        assertTrue(choices.stream().noneMatch(SquadController.CaptainChoice::selected));
        List<LeaguePlayer> players = view.rows().stream().map(SquadDesk.Row::player).toList();
        int best = players.stream().mapToInt(p -> Team.captaincyScore(Cricketer.player(p))).max().orElseThrow();
        LeaguePlayer first = players.stream().filter(p -> p.id() == choices.getFirst().id()).findFirst().orElseThrow();
        assertEquals(best, Team.captaincyScore(Cricketer.player(first)));
    }

    @Test
    void aClubCaptainOutOnLoanIsStillOfferedAndChosen() {
        Career career = Worlds.founded();
        List<SquadDesk.Row> rows = DESK.squad(career).rows();
        int lent = rows.getLast().player().id();
        int other = career.market().contracts().stream().filter(c -> c.clubId() != 18).findFirst().orElseThrow()
                .clubId();
        Career appointed = DESK.appoint(career, lent);
        var loan = new UserMarket(Worlds.CLUBS, CricketSport.SPORT).lendOut(appointed, lent, other, 100, 0, 10, true);
        assertTrue(loan.done(), loan.message());
        SquadDesk.SquadView view = DESK.squad(loan.career());
        LeaguePlayer captain = DESK.clubCaptain(loan.career(), view).orElseThrow();
        List<SquadController.CaptainChoice> choices = SquadController.captains(view, captain);
        SquadController.CaptainChoice chosen = choices.stream().filter(SquadController.CaptainChoice::selected)
                .findFirst().orElseThrow();
        assertEquals(lent, chosen.id());
        assertTrue(chosen.label().contains("out on loan"), chosen.label());
        assertEquals(1, choices.stream().filter(c -> c.id() == lent).count());
    }
}
