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
import org.merrihurst.career.event.PlayedFixture;
import org.merrihurst.career.market.PlayerValuation;
import org.merrihurst.career.model.Contract;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.LeaguePlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.function.Predicate;
import java.util.stream.Collectors;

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

    // Missing a match through nobody's choice

    /**
     * The user's side with day jobs, on the same wage so that nobody has anything but selection to mind, stopped in the
     * first week with one fixture of their own that will do.
     */
    private Career partTimers(Predicate<Career> willDo) {
        Career now = career.withMarket(career.market().withContracts(career.market().contracts().stream()
                .map(c -> c.clubId() == me ? new Contract(c.playerId(), me, 20_000, c.expirySeason(), false) : c)
                .toList()));
        for (int stops = 0; stops < 40; stops++) {
            now = Worlds.QUICK.advance(now, UserEvents.NONE).career();
            List<Fixture> own = Worlds.QUICK.own(now);
            Career content = now.withSquads(now.squads().withDressingRoom(DressingRoom.EMPTY));
            if (own.size() == 1 && willDo.test(content)) {
                return content;
            }
            for (Fixture fixture : own) {
                now = Worlds.QUICK.simulateOwn(now, fixture.id());
            }
        }
        throw new AssertionError("no week will do");
    }

    /** As a renewal leaves the contracts, with the player's new one after everyone else's. */
    private static Career renewed(Career of, int id) {
        List<Contract> contracts = new ArrayList<>(of.market().contracts());
        Contract contract = contracts.stream().filter(c -> c.playerId() == id).findFirst().orElseThrow();
        contracts.remove(contract);
        contracts.add(contract);
        return of.withMarket(of.market().withContracts(contracts));
    }

    private static Set<Integer> ready(Career of, Fixture fixture) {
        int day = of.sport().structure().startDay(fixture);
        return new SquadDesk(Worlds.CLUBS).candidates(of, fixture).stream()
                .filter(c -> c.available() && c.condition().restedTo(day).fitOn(day))
                .map(c -> c.player().id()).collect(Collectors.toSet());
    }

    /** Those who'd mind being left out: as many of the best as travel with a side. */
    private List<Integer> hopefuls(Career of) {
        Map<Integer, LeaguePlayer> players = of.market().players().stream()
                .collect(Collectors.toMap(LeaguePlayer::id, p -> p));
        return of.market().contracts().stream().filter(c -> c.clubId() == me).map(c -> players.get(c.playerId()))
                .sorted(Comparator.comparingInt((LeaguePlayer p) -> PlayerValuation.ability(p)).reversed()
                        .thenComparingInt(LeaguePlayer::id))
                .limit(CricketSport.SQUADS.hopefuls()).map(LeaguePlayer::id).toList();
    }

    /** The user's fixture as a match they've played with the side picked as it was made. */
    private Career played(Career of, Fixture fixture) {
        Career linked = Worlds.QUICK.linked(of, Worlds.own(Worlds.QUICK).prepare(of, fixture.id()).link(), 7);
        PlayedFixture result = new QuickFixtures()
                .play(Worlds.own(Worlds.QUICK).setup(linked, fixture, linked.own().getFirst()));
        return linked.withOwn(linked.own().stream().map(o -> o.withResult(result.result())).toList());
    }

    private static double moodAfterTheWeek(Career of, int id) {
        return Worlds.QUICK.advance(of, UserEvents.NONE).career().squads().dressingRoom().mood(id).value();
    }

    /** One of the best, at work for the user's fixture. */
    private Optional<Integer> atWork(Career before) {
        Set<Integer> ready = ready(before, Worlds.QUICK.own(before).getFirst());
        return hopefuls(before).stream().filter(id -> !ready.contains(id)).findFirst();
    }

    /** As the contracts are once everybody else has renewed. */
    private Career othersRenewed(Career of, int but) {
        Career now = of;
        for (int id : squad()) {
            now = id == but ? now : renewed(now, id);
        }
        return now;
    }

    @Test
    void businessAfterAMatchDoesntHaveThoseAtWorkForItMindMissingIt() {
        Career before = partTimers(c -> atWork(c).isPresent());
        Fixture fixture = Worlds.QUICK.own(before).getFirst();
        int worker = atWork(before).orElseThrow();
        assertEquals(0, moodAfterTheWeek(othersRenewed(played(before, fixture), worker), worker), 1e-9);
    }

    @Test
    void norDoesBusinessAfterItIsHandedOverToBeSimulated() {
        Career before = partTimers(c -> atWork(c).isPresent());
        Fixture fixture = Worlds.QUICK.own(before).getFirst();
        int worker = atWork(before).orElseThrow();
        Career after = othersRenewed(Worlds.QUICK.simulateOwn(before, fixture.id()), worker);
        assertEquals(0, moodAfterTheWeek(after, worker), 1e-9);
    }

    @Test
    void aPlayerAtWorkForAMatchWhoTurnsProfessionalSinceDoesntMindMissingIt() {
        Career before = partTimers(c -> atWork(c).isPresent());
        Fixture fixture = Worlds.QUICK.own(before).getFirst();
        int worker = atWork(before).orElseThrow();
        Career played = played(before, fixture);
        Career professional = played.withMarket(played.market().withContracts(played.market().contracts().stream()
                .map(c -> c.playerId() == worker
                        ? new Contract(worker, me, c.annualWage(), c.expirySeason(), true) : c).toList()));
        assertTrue(ready(professional, fixture).contains(worker), "they'd be free now");
        assertEquals(0, moodAfterTheWeek(professional, worker), 1e-9);
    }

    @Test
    void aPlayerWhoJoinsAfterTheMatchDoesntMindMissingIt() {
        Career whole = partTimers(_ -> true);
        Fixture fixture = Worlds.QUICK.own(whole).getFirst();
        int star = hopefuls(whole).stream().filter(ready(whole, fixture)::contains).findFirst().orElseThrow();
        Career without = whole.withMarket(whole.market().withContracts(whole.market().contracts().stream()
                .filter(c -> c.playerId() != star).toList()));
        Career joined = played(without, fixture).withMarket(whole.market());
        assertEquals(0, moodAfterTheWeek(joined, star), 1e-9);
    }

    @Test
    void aPlayerFreeAndFitStillMindsBeingLeftOut() {
        Career before = partTimers(_ -> true);
        Fixture fixture = Worlds.QUICK.own(before).getFirst();
        int dropped = hopefuls(before).stream().filter(ready(before, fixture)::contains).findFirst().orElseThrow();
        Career after = played(before, fixture);
        Career without = after.withOwn(after.own().stream().map(o -> o.withResult(new FixtureResult(fixture.id(),
                o.result().classification(), o.result().performances().stream()
                .filter(p -> p.playerId() != dropped).toList(), o.result().summary(), o.result().daysPlayed(),
                o.result().detail()))).toList());
        assertTrue(moodAfterTheWeek(without, dropped) < 0);
    }

    @Test
    void overASeasonsSelectionsNobodyAtWorkOrInjuredIsBlamedForIt() {
        Career now = partTimers(_ -> true);
        int missed = 0;
        for (int stops = 0; stops < 12 && now.season() == career.season(); stops++) {
            List<Fixture> own = Worlds.QUICK.own(now);
            Set<Integer> everReady = new HashSet<>();
            for (Fixture fixture : own) {
                everReady.addAll(ready(now, fixture));
                now = Worlds.QUICK.simulateOwn(now, fixture.id());
            }
            now = now.withSquads(now.squads().withDressingRoom(DressingRoom.EMPTY));
            List<Integer> couldnt = own.isEmpty() ? List.of()
                    : hopefuls(now).stream().filter(id -> !everReady.contains(id)).toList();
            now = Worlds.QUICK.advance(now, UserEvents.NONE).career();
            for (int id : couldnt) {
                missed++;
                assertTrue(now.squads().dressingRoom().mood(id).value() >= 0, "week " + now.week() + ": " + id);
            }
        }
        assertTrue(missed > 0, "somebody was at work");
    }
}
