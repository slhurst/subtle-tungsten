package org.merrihurst.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.finance.Popularity;
import org.merrihurst.career.market.MarketBook;
import org.merrihurst.career.market.MarketState;
import org.merrihurst.career.market.PlayerValuation;
import org.merrihurst.career.market.Stopgaps;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.world.PlayerGenerator;
import org.merrihurst.career.world.YoungPlayers;
import org.merrihurst.subtletungsten.league.cricket.CricketAthletes;
import org.merrihurst.subtletungsten.league.cricket.CricketSport;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class NewcomersTest {

    private static final YoungPlayers PLAYERS = new YoungPlayers(new PlayerGenerator(CricketAthletes.INSTANCE));
    private static final int KENT = 18;

    private static double meanAbility(double floor, Popularity popularity) {
        Random random = new Random(1);
        double total = 0;
        for (int i = 0; i < 400; i++) {
            total += Newcomers.ability(floor, popularity, random);
        }
        return total / 400;
    }

    @Test
    void aBetterSupportedClubGetsBetterStopgaps() {
        assertEquals(60, meanAbility(60, Popularity.ORDINARY), 0.5);
        assertEquals(65, meanAbility(60, new Popularity(100)), 0.5);
        assertEquals(55, meanAbility(60, new Popularity(0)), 0.5);
    }

    @Test
    void stopgapsAreNewToTheCareer() {
        Career career = Worlds.founded();
        Stopgaps stopgaps = new Newcomers(career, Worlds.CLUBS, PLAYERS).stopgaps(3, 0);
        Set<String> names = new HashSet<>();
        career.market().players().forEach(p -> names.add(p.name()));
        int next = PlayerIds.nextMan(career);
        LeaguePlayer keeper = stopgaps.find(KENT, true, 60).orElseThrow();
        LeaguePlayer other = stopgaps.find(KENT, false, 60).orElseThrow();
        assertEquals(next, keeper.id());
        assertEquals(next + 1, other.id());
        assertTrue(Cricketer.player(keeper).wicketkeeper());
        assertFalse(names.contains(keeper.name()));
        assertFalse(names.contains(other.name()));
        assertNotEquals(keeper.name(), other.name());
    }

    @Test
    void aUserWhoLetsEveryoneGoIsGivenPlayersAtTheirClubsLevel() {
        Career founded = Worlds.founded();
        MarketState market = founded.market();
        // Nobody under contract anywhere is free, and the free agents are the club cricketers the rest have left
        MarketBook before = MarketBook.open(market, CricketSport.SQUADS, 1);
        double floor = before.typicalAbility(before.club(KENT).division()) - 8;
        MarketState empty = new MarketState(market.season(), market.players().stream()
                .filter(p -> before.contract(p.id()).map(c -> c.clubId() != KENT).orElse(
                        PlayerValuation.ability(p) < floor - 15))
                .toList(), market.clubs(), market.contracts().stream().filter(c -> c.clubId() != KENT).toList(),
                market.loans());
        // With nobody in its academy either, so that it's down to the market
        Career career = founded.withMarket(empty).withSquads(founded.squads().withAcademy(
                founded.squads().academy().with(KENT, List.of())));
        List<NewsItem> news = new ArrayList<>();
        Career after = WeeklyMarket.business(career, 1, new Newcomers(career, Worlds.CLUBS, PLAYERS), news,
                new ArrayList<>());
        MarketBook book = MarketBook.open(after.market(), CricketSport.SQUADS, 1);
        List<LeaguePlayer> squad = book.ownPlayers(KENT);
        assertEquals(18, squad.size());
        assertTrue(squad.stream().anyMatch(p -> Cricketer.player(p).wicketkeeper()));
        double mean = squad.stream().mapToInt(p -> PlayerValuation.ability(p)).average().orElseThrow();
        assertTrue(mean > floor - 4, "a mean ability of " + mean + " against a floor of " + floor);
        assertTrue(news.stream().filter(n -> n.text().endsWith("has signed as a free agent"))
                .noneMatch(n -> n.text().startsWith("A player")), news.toString());
    }

    @Test
    void theSameCareerAndWeekMakeTheSameStopgap() {
        Career career = Worlds.founded();
        LeaguePlayer first = new Newcomers(career, Worlds.CLUBS, PLAYERS).stopgaps(3, 0).find(KENT, false, 60)
                .orElseThrow();
        LeaguePlayer again = new Newcomers(career, Worlds.CLUBS, PLAYERS).stopgaps(3, 0).find(KENT, false, 60)
                .orElseThrow();
        LeaguePlayer otherRound = new Newcomers(career, Worlds.CLUBS, PLAYERS).stopgaps(3, 1).find(KENT, false, 60)
                .orElseThrow();
        assertEquals(first, again);
        assertNotEquals(first.name(), otherRound.name());
    }

    @Test
    void aStopgapsAbilityStaysOnTheScale() {
        Random random = new Random(3);
        assertEquals(99, Newcomers.ability(200, new Popularity(100), random));
        assertEquals(1, Newcomers.ability(-50, new Popularity(0), random));
    }

    @Test
    void aClubShortOfPlayersBringsUpItsAcademyBeforeSigningAnyone() {
        Career founded = Worlds.founded();
        MarketState market = founded.market();
        // Two short of a roster, its keepers kept
        MarketBook before = MarketBook.open(market, CricketSport.SQUADS, 1);
        List<LeaguePlayer> others = before.ownPlayers(KENT).stream().filter(p -> !Cricketer.player(p).wicketkeeper())
                .toList();
        Set<Integer> gone = new HashSet<>(others.stream().limit(before.ownPlayers(KENT).size() - 16)
                .map(LeaguePlayer::id).toList());
        Career career = founded.withMarket(new MarketState(market.season(), market.players().stream()
                .filter(p -> !gone.contains(p.id())).toList(), market.clubs(),
                market.contracts().stream().filter(c -> !gone.contains(c.playerId())).toList(), market.loans()));
        List<LeaguePlayer> academy = career.squads().academy().of(KENT);
        List<NewsItem> news = new ArrayList<>();
        Career after = WeeklyMarket.business(career, 1, new Newcomers(career, Worlds.CLUBS, PLAYERS), news,
                new ArrayList<>());
        assertEquals(academy.size() - 2, after.squads().academy().of(KENT).size());
        assertEquals(18, MarketBook.open(after.market(), CricketSport.SQUADS, 1).ownPlayers(KENT).size());
        assertEquals(2, news.stream().filter(n -> n.text().endsWith("has come up from your academy")).count(),
                news.toString());
    }
}
