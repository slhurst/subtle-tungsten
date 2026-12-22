package org.merrihurst.career;

import org.merrihurst.career.choices.ComputerChoices;
import org.merrihurst.subtletungsten.league.cricket.Matchmaking;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CricketLineUp;
import org.merrihurst.subtletungsten.league.cricket.CricketSport;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.career.market.ComputerMarket;
import org.merrihurst.career.market.PersonalTerms;
import org.merrihurst.career.squad.DressingRoom;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.career.model.LeaguePlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.*;

class DressingRoomsTest {

    private final Career career = Worlds.founded();
    private final int me = career.userClub().orElseThrow();

    private static DressingRoom unhappy(List<Integer> ids, boolean wantsAway) {
        Map<Integer, DressingRoom.Mood> moods = new HashMap<>();
        ids.forEach(id -> moods.put(id, new DressingRoom.Mood(-0.9, wantsAway, DressingRoom.Grievance.LEFT_OUT)));
        return new DressingRoom(moods, null);
    }

    private List<Integer> squad() {
        return career.market().contracts().stream().filter(c -> c.clubId() == me).map(c -> c.playerId()).toList();
    }

    @Test
    void anUnhappySidePlaysWorseAndNobodyElseIsTouched() {
        var fixture = new SquadDesk(Worlds.CLUBS).nextFixture(career).orElseThrow();
        Career sulking = career.withSquads(career.squads().withDressingRoom(unhappy(squad(), false)));
        var usual = matchmaking(career).setup(fixture, career.squads().conditions());
        var worse = matchmaking(sulking).setup(fixture, sulking.squads().conditions());
        boolean home = Sides.home(fixture) == me;
        List<LeaguePlayer> mine = (home ? usual.home() : usual.away()).xi();
        List<LeaguePlayer> mineWorse = (home ? worse.home() : worse.away()).xi();
        for (int i = 0; i < mine.size(); i++) {
            assertTrue(Cricketer.player(mineWorse.get(i)).form() <= Cricketer.player(mine.get(i)).form());
        }
        assertTrue(mineWorse.stream().mapToInt(p -> Cricketer.player(p).form()).sum()
                < mine.stream().mapToInt(p -> Cricketer.player(p).form()).sum());
        assertEquals((home ? usual.away() : usual.home()).xi(), (home ? worse.away() : worse.home()).xi());
    }

    private Matchmaking matchmaking(Career of) {
        return new Matchmaking(of, new Clubs(Worlds.CLUBS, of),
                org.merrihurst.career.market.MarketBook.open(Treasury.sync(of), CricketSport.SQUADS, of.week()),
                _ -> new ComputerChoices(Worlds.CLUBS, CricketLineUp.INSTANCE));
    }

    @Test
    void aPlayerWhoWantsToLeaveWontRenew() {
        int id = squad().getFirst();
        Career unsettled = career.withSquads(career.squads().withDressingRoom(unhappy(List.of(id), true)));
        var market = new UserMarket(Worlds.CLUBS, CricketSport.SPORT);
        var outcome = market.renew(unsettled, id, new PersonalTerms(10_000_000, 2, true));
        assertFalse(outcome.done());
        assertTrue(outcome.message().contains("want to leave"), outcome.message());
    }

    @Test
    void aRenewalIsRememberedAsASigningForItsSeason() {
        var market = new UserMarket(Worlds.CLUBS, CricketSport.SPORT);
        int id = squad().stream().filter(p -> market.renew(career, p, market.demand(career, p)).done())
                .findFirst().orElseThrow();
        Career renewed = market.renew(career, id, market.demand(career, id)).career();
        DressingRoom.Signing signing = renewed.squads().dressingRoom().signings().get(id);
        assertNotNull(signing);
        assertEquals(career.season(), signing.season());
        assertEquals(Set.of(id), renewed.squads().dressingRoom().signings().keySet(), "and nobody else's");
        var released = market.release(career, id);
        assertTrue(released.career().squads().dressingRoom().signings().isEmpty(), "a release signs nobody");
        // At the season's end new terms start with the next season, as the contract does
        Career ended = career.at(career.season(), org.merrihurst.career.market.MarketRules.SEASON_WEEKS);
        var late = market.renew(ended, id, market.demand(ended, id));
        assertTrue(late.done(), late.message());
        assertEquals(career.season() + 1, late.career().squads().dressingRoom().signings().get(id).season());
        assertTrue(late.career().market().contracts().stream().anyMatch(c -> c.playerId() == id
                && c.expirySeason() == career.season() + market.demand(ended, id).seasons()));
    }

    @Test
    void thoseWhoWantToLeaveAreBidFor() {
        var state = Treasury.sync(career);
        Set<Integer> all = Set.copyOf(squad());
        var bids = ComputerMarket.suitors(state, CricketSport.SQUADS, 12, Set.of(me), all, new SplittableRandom(1));
        assertFalse(bids.isEmpty());
        assertTrue(bids.stream().allMatch(b -> all.contains(b.playerId()) && b.buyerClubId() != me));
        assertEquals(List.of(), ComputerMarket.suitors(state, CricketSport.SQUADS, 12, Set.of(me), Set.of(), new SplittableRandom(1)));
    }

    @Test
    void theNewsTellsOfAPlayerAskingToLeave() {
        int id = squad().getFirst();
        Career unhappy = career.withSquads(career.squads().withDressingRoom(unhappy(List.of(id), false)));
        List<NewsItem> news = new ArrayList<>();
        Career after = DressingRooms.afterWeek(unhappy, news);
        assertTrue(after.squads().dressingRoom().wantsAway(id));
        assertEquals(1, news.size());
        assertTrue(news.getFirst().text().contains("asked to leave"), news.getFirst().text());
    }

    @Test
    void aSeasonOfResultsIsFeltOnlyInTheUsersSide() {
        Career next = Worlds.afterFirstSeason();
        Set<Integer> ids = next.squads().dressingRoom().moods().keySet();
        Set<Integer> everSquad = new java.util.HashSet<>(squad());
        next.market().contracts().stream().filter(c -> next.userClub().isPresent()
                && c.clubId() == next.userClub().getAsInt()).forEach(c -> everSquad.add(c.playerId()));
        assertTrue(everSquad.containsAll(ids), () -> ids.toString());
        assertFalse(ids.isEmpty());
    }

    @Test
    void aCaptainWhoLeavesTheClubIsForgotten() {
        int id = squad().getFirst();
        Career appointed = new SquadDesk(Worlds.CLUBS).appoint(career, id);
        assertEquals(id, appointed.squads().dressingRoom().captain());
        assertSame(appointed, DressingRooms.forgetLeavers(appointed, appointed), "while they're still at the club");

        var released = new UserMarket(Worlds.CLUBS, CricketSport.SPORT).release(appointed, id);
        assertTrue(released.done(), released.message());
        Career gone = DressingRooms.forgetLeavers(released.career(), released.career());
        assertNull(gone.squads().desk().clubCaptain(), "the appointment goes with them");
        assertNull(gone.squads().dressingRoom().captain(), "and so does having been named");
        // A week's turn forgets them too, for those who leave in the week's business
        Career week = DressingRooms.afterWeek(released.career(), new ArrayList<>());
        assertNull(week.squads().desk().clubCaptain());
        assertNull(week.squads().dressingRoom().captain());
    }
}
