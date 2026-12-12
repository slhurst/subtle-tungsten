package org.merrihurst.subtletungsten.league.market;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComputerMarketTest {

    private static void assertLegal(MarketState state, Set<Integer> except) {
        MarketBook book = MarketBook.open(state, 0);
        for (MarketClub club : state.clubs()) {
            if (except.contains(club.clubId())) {
                continue;
            }
            List<LeaguePlayer> own = book.ownPlayers(club.clubId());
            String who = "club " + club.clubId() + " with " + own.size();
            assertTrue(own.size() >= MarketRules.MIN_ROSTER, who);
            assertTrue(book.roster(club.clubId()).size() <= MarketRules.MAX_ROSTER, who);
            assertTrue(own.stream().anyMatch(p -> p.player().wicketkeeper()), who);
            assertTrue(own.stream().filter(p -> !p.overseas()).count() >= MarketRules.MIN_HOME_PLAYERS, who);
        }
    }

    @Test
    void rostersStayLegalOverManySeasons() {
        for (long seed = 1; seed <= 3; seed++) {
            MarketState state = MarketWorld.pyramid(seed).state();
            Random random = new Random(seed);
            List<DealType> seen = new ArrayList<>();
            for (int season = 0; season < 6; season++) {
                for (int week : new int[]{0, 0, 0, 5, 12, 13}) {
                    MarketRound round = ComputerMarket.trade(state, week, Set.of(), random);
                    state = round.state();
                    round.deals().forEach(d -> seen.add(d.type()));
                    assertLegal(state, Set.of());
                }
                SeasonEnd end = ComputerMarket.endSeason(state, Set.of());
                state = end.state();
                assertTrue(end.shortClubs().isEmpty());
                assertTrue(state.loans().isEmpty());
                assertLegal(state, Set.of());
                int now = state.season();
                assertTrue(state.contracts().stream().allMatch(c -> c.expirySeason() >= now));
            }
            assertTrue(seen.contains(DealType.TRANSFER), seen.toString());
            assertTrue(seen.contains(DealType.LOAN));
            assertTrue(seen.contains(DealType.FREE_SIGNING));
        }
    }

    @Test
    void theSameGeneratorGivesTheSameBusiness() {
        MarketState state = MarketWorld.pyramid(7).state();
        assertEquals(ComputerMarket.trade(state, 0, Set.of(1), new Random(3)),
                ComputerMarket.trade(state, 0, Set.of(1), new Random(3)));
    }

    @Test
    void theUsersClubIsLeftAloneButBidFor() {
        MarketState state = MarketWorld.pyramid(2).state();
        List<Contract> mine = state.contracts().stream().filter(c -> c.clubId() == 7).toList();
        List<Bid> approaches = new ArrayList<>();
        for (int seed = 0; seed < 40; seed++) {
            MarketRound round = ComputerMarket.trade(state, 0, Set.of(7), new Random(seed));
            assertEquals(mine, round.state().contracts().stream().filter(c -> c.clubId() == 7).toList());
            approaches.addAll(round.approaches());
        }
        assertFalse(approaches.isEmpty());
        assertTrue(approaches.stream().allMatch(b -> b.buyerClubId() != 7));
    }

    @Test
    void noBidsAreMadeForTheUsersPlayersInAWindowsLastWeek() {
        MarketState state = MarketWorld.pyramid(2).state();
        int opening = 0;
        for (int seed = 0; seed < 40; seed++) {
            opening += ComputerMarket.trade(state, 12, Set.of(7), new Random(seed)).approaches().size();
            assertTrue(ComputerMarket.trade(state, 13, Set.of(7), new Random(seed)).approaches().isEmpty(),
                    "they'd come too late to answer");
        }
        assertTrue(opening > 0);
    }

    @Test
    void aShutWindowDoesNoBusiness() {
        MarketRound round = ComputerMarket.trade(MarketWorld.pyramid(1).state(), 5, Set.of(), new Random(1));
        assertTrue(round.deals().isEmpty());
    }

    @Test
    void aClubOverItsBudgetSellsOrReleases() {
        MarketWorld world = MarketWorld.pyramid(4);
        world.clubs.set(0, new MarketClub(1, Division.ONE, 1, 0, false));
        // Spare players above the full-time minimum, so that there's someone to let go
        MarketRound round = ComputerMarket.trade(world.state(), 0, Set.of(), new Random(1));
        assertTrue(round.deals().stream().anyMatch(d -> d.fromClubId() == 1 && d.type() != DealType.LOAN));
        assertLegal(round.state(), Set.of());
    }

    @Test
    void administrationForcesSalesEvenWithTheWindowShut() {
        MarketBook book = MarketWorld.pyramid(5).open(6);
        ComputerMarket.forcedSale(book, 1, 3, Set.of(2));
        assertEquals(19, book.ownPlayers(1).size());
        assertTrue(book.deals().stream().allMatch(d -> d.type() == DealType.TRANSFER || d.type() == DealType.RELEASE));
        assertTrue(book.deals().stream().noneMatch(d -> d.toClubId() == 2));
        ComputerMarket.forcedSale(book, 1, 30, Set.of());
        assertEquals(MarketRules.MIN_ROSTER, book.ownPlayers(1).size());
    }

    @Test
    void aClubWithNobodyToSignIsReportedShort() {
        MarketWorld world = new MarketWorld().club(1, Division.ONE).club(2, Division.TWO).squad(2, 68);
        world.freeAgent(Role.KEEPER, 90, 25);
        SeasonEnd end = ComputerMarket.endSeason(world.state(), Set.of());
        assertEquals(List.of(1), end.shortClubs());
    }

    @Test
    void aUserWhoLetsContractsRunOutCanFillTheRoster() {
        MarketWorld world = MarketWorld.pyramid(6);
        world.contracts.replaceAll(c -> c.clubId() == 1
                ? new Contract(c.playerId(), 1, c.annualWage(), world.season, true) : c);
        SeasonEnd end = ComputerMarket.endSeason(world.state(), Set.of(1));
        MarketBook book = MarketBook.open(end.state(), 0);
        assertTrue(book.ownPlayers(1).isEmpty());
        assertTrue(ComputerMarket.fillRoster(book, 1));
        assertLegal(book.state(), Set.of());
    }

    @Test
    void theStateSurvivesJson() {
        MarketState state = ComputerMarket.trade(MarketWorld.pyramid(1).state(), 0, Set.of(), new Random(1)).state();
        JsonMapper mapper = JsonMapper.builder().build();
        assertEquals(state, mapper.readValue(mapper.writeValueAsString(state), MarketState.class));
    }
}
