package org.merrihurst.subtletungsten.league.career;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.competition.PlayerChampionship;
import org.merrihurst.subtletungsten.league.competition.PlayerMove;
import org.merrihurst.subtletungsten.league.competition.PointsRule;
import org.merrihurst.subtletungsten.league.competition.Standings;
import org.merrihurst.subtletungsten.league.market.MarketState;
import org.merrihurst.subtletungsten.league.market.PlayerLoan;
import org.merrihurst.subtletungsten.league.sport.Sport;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.Classification;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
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

    @Test
    void aPlayerCantMoveToTheClubTheyreAt() {
        assertThrows(IllegalArgumentException.class, () -> new PlayerMove(1, 2, 2));
    }

    @Test
    void aPlayerOutOnLoanCantBeMoved() {
        Contract contract = CAREER.market().contracts().getFirst();
        int to = contract.clubId() == 1 ? 2 : 1;
        MarketState market = CAREER.market();
        Career loaned = CAREER.withMarket(new MarketState(market.season(), market.players(), market.clubs(),
                market.contracts(), List.of(new PlayerLoan(contract.playerId(), contract.clubId(), to, 1, 10, 50, 0,
                true))));
        assertThrows(IllegalArgumentException.class, () -> PlayerMoves.apply(loaned,
                List.of(new PlayerMove(contract.playerId(), contract.clubId(), to)), CLUBS, new ArrayList<>()));
    }

    @Test
    void aKeptChampionshipIsWorkedOutFromTheDivisionsResultsItClassifies() {
        Division division = CAREER.sport().pyramid().of(Category.MEN).getFirst();
        List<Fixture> league = CAREER.competition().fixtures().stream()
                .filter(f -> !f.isCup() && division.equals(f.division())).limit(3).toList();
        // The first two classify their players, the third doesn't count, so it pays no one
        List<FixtureResult> results = List.of(result(league.get(0)), result(league.get(1)), result(league.get(2)));
        PlayerChampionship championship = new PlayerChampionship() {
            @Override
            public Optional<Classification> classify(FixtureResult result) {
                return result.fixtureId() == league.get(2).id() ? Optional.empty()
                        : Optional.of(result.fixtureId() == league.get(0).id() ? Classification.finished(7, 8)
                        : Classification.finished(7, 9, 8));
            }

            @Override
            public PointsRule points() {
                return (event, finish, entrant) -> finish.won(entrant) ? 10 : 1;
            }
        };
        Career kept = CAREER.withSport(with(CAREER.sport(), championship))
                .withCompetition(CAREER.competition().withResults(results));
        Standings standings = Tables.players(kept, division).orElseThrow();
        // Twenty for the two wins, then two for the two placings, then one
        assertEquals(List.of(7, 8, 9), standings.order());
    }

    private static FixtureResult result(Fixture fixture) {
        return new FixtureResult(fixture.id(), Classification.finished(fixture.entrants().stream()
                .mapToInt(Integer::intValue).toArray()), List.of(), "played", 1, new FixtureResult.Detail() {
        });
    }

    private static Sport with(Sport sport, PlayerChampionship championship) {
        return new Sport(sport.name(), sport.pyramid(), sport.formats(), sport.structure(), sport.table(),
                sport.points(), championship, sport.players(), sport.conditioning(), sport.lineUp(), sport.athletes(),
                sport.statBook(), sport.glossary(), sport.extensions(), sport.weeklySteps(), sport.honours(),
                sport.hooks());
    }
}
