package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketAthletes;
import org.merrihurst.subtletungsten.league.cricket.CricketSport;
import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.merrihurst.subtletungsten.league.market.MarketState;
import org.merrihurst.subtletungsten.league.market.PlayerValuation;
import org.merrihurst.subtletungsten.league.squad.Academy;
import org.merrihurst.subtletungsten.league.world.PlayerGenerator;
import org.merrihurst.subtletungsten.league.world.YoungPlayers;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AcademiesTest {

    private static final YoungPlayers PLAYERS = new YoungPlayers(new PlayerGenerator(CricketAthletes.INSTANCE));
    private static final int KENT = 18;

    private static LeaguePlayer aged(LeaguePlayer player, int id, int age, int potential) {
        return new LeaguePlayer(id, player.athlete(), age, player.nationality(), player.overseas(), potential);
    }

    @Test
    void aNewCareersClubsEachHaveAnAcademyOfYoungstersNewToIt() {
        Career career = Worlds.founded();
        Academy academy = career.squads().academy();
        Set<Integer> marketIds = new HashSet<>();
        Set<String> names = new HashSet<>();
        career.market().players().forEach(p -> {
            marketIds.add(p.id());
            names.add(p.name());
        });
        for (int clubId : career.competition().divisions().keySet()) {
            assertTrue(academy.founded(clubId), "club " + clubId);
            assertFalse(academy.of(clubId).isEmpty(), "club " + clubId);
        }
        Set<Integer> ids = new HashSet<>();
        academy.players().forEach(p -> {
            assertTrue(p.age() >= 16 && p.age() < Academy.LEAVING_AGE, "aged " + p.age());
            assertTrue(ids.add(p.id()));
            assertFalse(marketIds.contains(p.id()));
            assertTrue(names.add(p.name()), p.name());
            assertFalse(p.overseas());
        });
        assertTrue(PlayerIds.nextMan(career) > ids.stream().mapToInt(Integer::intValue).max().orElseThrow());
    }

    @Test
    void aCareerSavedBeforeAcademiesGetsThemInItsWinter() {
        Career founded = Worlds.founded();
        Career old = founded.withSquads(founded.squads().withAcademy(Academy.NONE));
        Career wintered = Academies.winter(old, old.competition().divisions(), Worlds.CLUBS, PLAYERS, Worlds.MODEL);
        assertTrue(wintered.squads().academy().founded(KENT));
        assertFalse(wintered.squads().academy().of(KENT).isEmpty());
    }

    @Test
    void aWinterGrowsTheYoungstersAndTakesAnIntake() {
        Career founded = Worlds.founded();
        Academy before = founded.squads().academy();
        Career wintered = Academies.winter(founded, founded.competition().divisions(), Worlds.CLUBS, PLAYERS, Worlds.MODEL);
        Academy after = wintered.squads().academy();
        for (LeaguePlayer player : before.of(KENT)) {
            assertEquals(player.age() + 1, after.player(player.id()).orElseThrow().age());
        }
        List<LeaguePlayer> intake = after.of(KENT).stream()
                .filter(p -> before.player(p.id()).isEmpty()).toList();
        assertFalse(intake.isEmpty());
        assertTrue(intake.stream().allMatch(p -> p.age() <= 17));
    }

    @Test
    void moreBackingMeansMoreGrowth() {
        var standard = org.merrihurst.subtletungsten.league.finance.StaffBudget.standard(
                org.merrihurst.subtletungsten.league.cricket.CountyPyramid.TWO);
        assertEquals(1, Academies.backing(standard, standard), 1e-9);
        var rich = new org.merrihurst.subtletungsten.league.finance.StaffBudget(standard.coaching(), 0,
                standard.youth() * 2, 0);
        assertEquals(5.0 / 3, Academies.backing(rich, standard), 1e-9);
    }

    @Test
    void leaversArePromotedIfWorthKeepingAndTheRestLetGo() {
        Career founded = Worlds.founded();
        int computer = founded.competition().divisions().keySet().stream().filter(id -> id != KENT).sorted()
                .findFirst().orElseThrow();
        LeaguePlayer model = founded.squads().academy().of(computer).getFirst();
        int next = PlayerIds.nextMan(founded);
        LeaguePlayer promising = aged(model, next, Academy.LEAVING_AGE, 99);
        LeaguePlayer hopeless = aged(model, next + 1, Academy.LEAVING_AGE, 30);
        LeaguePlayer young = aged(model, next + 2, 17, 30);
        LeaguePlayer yours = aged(model, next + 3, Academy.LEAVING_AGE, 99);
        // Room for the promising one at the computer's club
        MarketBook book = MarketBook.open(founded.market(), 0);
        Set<Integer> dropped = new HashSet<>(book.ownPlayers(computer).stream().skip(20).map(LeaguePlayer::id)
                .toList());
        MarketState market = founded.market();
        Career career = founded.withMarket(new MarketState(market.season(), market.players(), market.clubs(),
                        market.contracts().stream().filter(c -> !dropped.contains(c.playerId())).toList(),
                        market.loans()))
                .withSquads(founded.squads().withAcademy(founded.squads().academy()
                        .with(computer, List.of(promising, hopeless, young)).with(KENT, List.of(yours))));
        List<NewsItem> news = new ArrayList<>();
        Career after = Academies.leave(career, news);
        Contract contract = after.market().contracts().stream().filter(c -> c.playerId() == promising.id())
                .findFirst().orElseThrow();
        assertEquals(computer, contract.clubId());
        assertTrue(after.squads().academy().homeGrown(promising.id(), computer));
        assertFalse(after.squads().academy().homeGrown(hopeless.id(), computer));
        Set<Integer> free = new HashSet<>();
        after.market().players().forEach(p -> free.add(p.id()));
        after.market().contracts().forEach(c -> free.remove(c.playerId()));
        assertTrue(free.contains(hopeless.id()));
        assertTrue(free.contains(yours.id()));
        assertEquals(List.of(young), after.squads().academy().of(computer));
        assertEquals(List.of(), after.squads().academy().of(KENT));
        assertTrue(news.stream().anyMatch(n -> n.text().equals(yours.name()
                + " has left your academy without a contract")), news.toString());
    }

    @Test
    void aComputerClubPromotesAYoungsterGoodEnoughForItsSide() {
        Career founded = Worlds.founded();
        int computer = founded.competition().divisions().keySet().stream().filter(id -> id != KENT).sorted()
                .findFirst().orElseThrow();
        MarketBook book = MarketBook.open(founded.market(), 0);
        LeaguePlayer best = book.ownPlayers(computer).stream()
                .max(java.util.Comparator.comparingInt(p -> PlayerValuation.ability(p))).orElseThrow();
        LeaguePlayer prodigy = aged(best, PlayerIds.nextMan(founded), 18, 99);
        Set<Integer> dropped = new HashSet<>(book.ownPlayers(computer).stream().skip(20).map(LeaguePlayer::id)
                .toList());
        MarketState market = founded.market();
        Career career = founded.withMarket(new MarketState(market.season(), market.players().stream()
                        .filter(p -> p.id() != best.id()).toList(), market.clubs(),
                        market.contracts().stream().filter(c -> !dropped.contains(c.playerId())
                                && c.playerId() != best.id()).toList(), market.loans()))
                .withSquads(founded.squads().withAcademy(founded.squads().academy()
                        .with(computer, List.of(prodigy))));
        Career after = Academies.leave(career, new ArrayList<>());
        assertTrue(after.market().contracts().stream()
                .anyMatch(c -> c.playerId() == prodigy.id() && c.clubId() == computer));
        assertEquals(List.of(), after.squads().academy().of(computer));
    }

    @Test
    void theUserPromotesOnlyIntoARosterWithRoom() {
        Career founded = Worlds.founded();
        UserMarket market = new UserMarket(Worlds.CLUBS, CricketSport.SPORT);
        LeaguePlayer youngster = founded.squads().academy().of(KENT).getFirst();
        UserMarket.Outcome promoted = market.promote(founded, youngster.id());
        assertTrue(promoted.done(), promoted.message());
        assertEquals(youngster.name() + " has come up from your academy", promoted.message());
        assertTrue(promoted.career().market().contracts().stream()
                .anyMatch(c -> c.playerId() == youngster.id() && c.clubId() == KENT));
        assertTrue(promoted.career().squads().academy().player(youngster.id()).isEmpty());
        assertTrue(promoted.career().squads().academy().homeGrown(youngster.id(), KENT));

        // A roster made full with youngsters from elsewhere
        MarketState state = founded.market();
        List<LeaguePlayer> players = new ArrayList<>(state.players());
        List<Contract> contracts = new ArrayList<>(state.contracts());
        int have = (int) contracts.stream().filter(c -> c.clubId() == KENT).count();
        int id = PlayerIds.nextMan(founded) + 100;
        for (int i = have; i < org.merrihurst.subtletungsten.league.market.MarketRules.MAX_ROSTER; i++, id++) {
            players.add(aged(youngster, id, 25, 60));
            contracts.add(new Contract(id, KENT, 10_000, state.season() + 1, true));
        }
        Career full = founded.withMarket(new MarketState(state.season(), players, state.clubs(), contracts,
                state.loans()));
        UserMarket.Outcome refused = market.promote(full, youngster.id());
        assertFalse(refused.done());
        assertEquals("The roster is full", refused.message());
    }

    @Test
    void aYoungsterLetGoIsAFreeAgentAndTheNewsSaysSo() {
        Career founded = Worlds.founded();
        UserMarket market = new UserMarket(Worlds.CLUBS, CricketSport.SPORT);
        LeaguePlayer youngster = founded.squads().academy().of(KENT).getFirst();
        UserMarket.Outcome gone = market.letGo(founded, youngster.id());
        assertTrue(gone.done());
        Career after = gone.career();
        assertEquals(1, after.market().players().stream().filter(p -> p.id() == youngster.id()).count());
        assertTrue(after.market().contracts().stream().noneMatch(c -> c.playerId() == youngster.id()));
        assertTrue(after.squads().academy().player(youngster.id()).isEmpty());
        assertFalse(after.squads().academy().homeGrown(youngster.id(), KENT));
        assertEquals(youngster.name() + " has left your academy", after.news().getFirst().text());
        assertFalse(market.letGo(after, youngster.id()).done());
    }
}
