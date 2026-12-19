package org.merrihurst.subtletungsten.league.career;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.competition.PlayerMove;
import org.merrihurst.subtletungsten.model.league.Contract;

class PlayerMovesTest {

    private static final Career CAREER = Worlds.founded();
    private static final Clubs CLUBS = new Clubs(Worlds.CLUBS, CAREER);

    @Test
    void aSportWithoutAChampionshipOfPlayersMovesNoOne() {
        List<NewsItem> news = new ArrayList<>();
        assertSame(CAREER, PlayerMoves.climb(CAREER, CAREER.competition().members(CAREER.sport().pyramid()), CLUBS,
                news));
        assertTrue(news.isEmpty());
        CAREER.sport().pyramid().divisions().forEach(d -> assertTrue(Tables.players(CAREER, d).isEmpty()));
    }

    @Test
    void aMovedPlayerTakesTheirContractToTheirNewClub() {
        Contract contract = CAREER.market().contracts().getFirst();
        int to = CAREER.market().contracts().stream().mapToInt(Contract::clubId)
                .filter(club -> club != contract.clubId()).findFirst().orElseThrow();
        List<NewsItem> news = new ArrayList<>();
        Career moved = PlayerMoves.apply(CAREER, List.of(new PlayerMove(contract.playerId(), contract.clubId(), to)),
                CLUBS, news);
        Contract now = moved.market().contracts().stream().filter(c -> c.playerId() == contract.playerId())
                .findFirst().orElseThrow();
        assertEquals(new Contract(contract.playerId(), to, contract.annualWage(), contract.expirySeason(),
                contract.fullTime()), now);
        assertEquals(CAREER.market().contracts().size(), moved.market().contracts().size());
        assertEquals(1, news.size());
        assertTrue(news.getFirst().text().contains(CLUBS.club(to).name()), news.getFirst().text());
    }

    @Test
    void aPlayerCantBeMovedFromAClubTheyArentAt() {
        Contract contract = CAREER.market().contracts().getFirst();
        int elsewhere = contract.clubId() + 1;
        assertThrows(IllegalArgumentException.class, () -> PlayerMoves.apply(CAREER,
                List.of(new PlayerMove(contract.playerId(), elsewhere, contract.clubId())), CLUBS, new ArrayList<>()));
    }

    @Test
    void noMovesLeaveTheCareerAsItWas() {
        assertSame(CAREER, PlayerMoves.apply(CAREER, List.of(), CLUBS, new ArrayList<>()));
    }
}
