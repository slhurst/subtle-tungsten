package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.cricket.OwnMatches;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.FixtureSetup;
import org.merrihurst.subtletungsten.league.cricket.FixtureSimulator;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.Popularity;
import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.persistence.CareerMapper;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class CareerEngineTest {

    private static final CareerEngine ENGINE = Worlds.ENGINE;
    private static final int KENT = 18;
    private static final int FIRST_SEASON = Worlds.founded().season();

    private static Advance carryOn(Career career) {
        return carryOn(ENGINE, career);
    }

    private static Advance carryOn(CareerEngine engine, Career career) {
        return engine.advance(career, UserEvents.NONE);
    }

    /**
     * Moves on, simulating the user's fixtures, until something other than one of them stops it.
     */
    private static Advance carryOnSimulating(Career start) {
        return carryOnSimulating(ENGINE, start);
    }

    private static Advance carryOnSimulating(CareerEngine engine, Career start) {
        Career career = start;
        while (true) {
            Advance advance = carryOn(engine, career);
            if (advance.decision() instanceof Decision.OwnFixture own) {
                career = engine.simulateOwn(advance.career(), own.fixture().id());
            } else {
                return advance;
            }
        }
    }

    /**
     * Has all of the user's fixtures this week simulated.
     */
    private static Career simulateWeek(Career career) {
        Career chosen = career;
        for (Fixture fixture : ENGINE.own(career)) {
            chosen = ENGINE.simulateOwn(chosen, fixture.id());
        }
        return chosen;
    }

    private static Career simulateRest(Career career, long except) {
        Career chosen = career;
        for (Fixture fixture : ENGINE.own(career)) {
            if (fixture.id() != except) {
                chosen = ENGINE.simulateOwn(chosen, fixture.id());
            }
        }
        return chosen;
    }

    private static String json(Career career) {
        return CareerMapper.encode(career).data();
    }

    @Test
    void aCareerStartsInItsOffSeasonWithAWorldReadyToPlay() {
        Career career = Worlds.founded();
        assertEquals(FIRST_SEASON, career.season());
        assertEquals(0, career.week());
        assertEquals(OptionalInt.of(KENT), career.userClub());
        assertEquals(70, career.competition().divisions().size());
        assertTrue(career.competition().fixtures().size() > 1_000, "the whole season is scheduled");
        assertEquals(List.of(), career.competition().results());
        assertTrue(career.competition().divisions().containsKey(KENT), "the user's club is in a division");
        assertFalse(career.world().amateurClubs().isEmpty());
        assertFalse(career.news().isEmpty());
        for (int club : career.competition().divisions().keySet()) {
            long players = career.market().contracts().stream().filter(c -> c.clubId() == club).count();
            assertTrue(players >= 18 && players <= 28, club + " has " + players);
            // The user's club has offers waiting for them instead (see UserFinance)
            assertTrue(club == KENT ? !career.money().commerce().offersFor(club).isEmpty()
                    : !career.money().sponsorships().get(club).isEmpty(), club + " has a sponsor");
            assertTrue(career.money().ticketPrices().get(club).price(CricketFormats.FOUR_DAY) > 0);
            assertTrue(career.management().targetsFor(club).isPresent());
        }
        Set<Integer> ids = new HashSet<>();
        career.market().players().forEach(p -> assertTrue(ids.add(p.id())));
        career.world().amateurRosters().forEach(r -> r.players().forEach(p -> assertTrue(ids.add(p.id()))));
        career.women().players().forEach(p -> assertTrue(ids.add(p.id())));
        assertEquals(ids.size(), career.squads().conditions().size(), "everyone has a condition");
    }

    @Test
    void anUnknownManagerStartsInTheNationalLeague() {
        Career career = ENGINE.found("Nobody", OptionalInt.empty(), 5);
        Division division = career.competition().divisions().get(career.userClub().orElseThrow());
        assertFalse(division.professional(), division.label());
        assertEquals("Nobody", career.userName());
        assertEquals(org.merrihurst.subtletungsten.league.board.Reputation.UNKNOWN,
                career.management().user().reputation());
    }

    @Test
    void theSameSeedFoundsTheSameCareer() {
        assertEquals(json(Worlds.founded()), json(ENGINE.found("Sam", OptionalInt.of(KENT), 42)));
        assertNotEquals(json(Worlds.founded()), json(ENGINE.found("Sam", OptionalInt.of(KENT), 43)));
    }

    @Test
    void continueStopsAtTheFirstOwnFixtureAndWaitsForAChoice() {
        Advance first = carryOn(Worlds.founded());
        Decision.OwnFixture own = assertInstanceOf(Decision.OwnFixture.class, first.decision());
        assertTrue(own.blocking());
        assertEquals(1, first.career().week());
        assertTrue(own.fixture().involves(KENT));
        // Nothing moves until the user chooses
        Advance again = carryOn(first.career());
        assertEquals(first.decision(), again.decision());
        assertEquals(first.career(), again.career());
        assertEquals(Optional.of(first.decision()), ENGINE.pending(first.career(), UserEvents.NONE));
    }

    @Test
    void simulatingAFixtureLetsTheWorldMoveOn() {
        Advance first = carryOn(Worlds.founded());
        long id = ((Decision.OwnFixture) first.decision()).fixture().id();
        Career chosen = simulateWeek(first.career());
        Advance next = carryOn(chosen);
        assertFalse(next.played().isEmpty());
        assertTrue(next.career().week() > 1);
        assertTrue(next.career().competition().results().stream().anyMatch(r -> r.fixtureId() == id));
        // The figures go to the store's history, not into the career
        assertTrue(next.played().stream().allMatch(p -> !p.result().performances().isEmpty()));
        assertTrue(next.career().competition().results().stream().allMatch(r -> r.performances().isEmpty()));
        assertTrue(next.career().own().stream().noneMatch(o -> o.fixtureId() == id));
        assertTrue(next.career().squads().records().size() > 100, "careers' statistics are kept");
        assertTrue(next.career().squads().conditions().values().stream().anyMatch(c -> c.appearances() > 0));
        Career afterPlay = next.career();
        ClubFinances kent = afterPlay.money().finances().get(KENT);
        assertNotEquals(Worlds.founded().money().finances().get(KENT).balance(), kent.balance(), "money moved");
    }

    @Test
    void aFixtureOfAnotherWeekCantBeChosen() {
        Career career = Worlds.founded();
        assertThrows(IllegalArgumentException.class, () -> ENGINE.simulateOwn(career, 1));
        Career week1 = carryOn(career).career();
        long other = week1.competition().fixtures().stream().filter(f -> f.week() == 1 && !f.involves(KENT))
                .findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class, () -> ENGINE.simulateOwn(week1, other));
        assertThrows(IllegalArgumentException.class, () -> Worlds.own(ENGINE).prepare(week1, other));
    }

    @Test
    void theWorldIsTheSameWhetherOrNotItWasSavedBetweenWeeks() {
        // A freshly founded career has no cricket in it yet, so the quick engine, which plays to the first stop in a
        // fraction of the time, moves it on as faithfully as the real one.
        assertSameAfterSaving(Worlds.QUICK, Worlds.founded(), (e, c) -> carryOnSimulating(e, c).career(), "from founding");
        // Real cricket leaves behind what quick fixtures don't (tiredness, injuries, records). Two weeks of it leave
        // some to save; after one, nobody is still tired. Each week of real cricket is played twice from there, so
        // only one: a part the save loses shows up when that week reads it, or in the comparison if it's only carried.
        Career played = weeksOn(ENGINE, Worlds.founded(), 2);
        assertTrue(played.squads().conditions().values().stream().anyMatch(condition -> condition.load() > 0),
                "the start has tiredness to save");
        assertTrue(played.squads().records().values().stream().anyMatch(record -> !record.entries().isEmpty()),
                "the start has records to save");
        assertSameAfterSaving(ENGINE, played, (e, c) -> weeksOn(e, c, 1), "after real cricket");
    }

    private interface MoveOn {
        Career from(CareerEngine engine, Career career);
    }

    /**
     * Moves on, simulating the user's fixtures and passing every other stop, until the week has turned {@code weeks} times.
     */
    private static Career weeksOn(CareerEngine engine, Career start, int weeks) {
        Career career = start;
        int steps = 0;
        for (int turned = 0; turned < weeks; ) {
            // A week has a handful of stops at most, so many more means Continue has stopped moving it on: fail, not hang.
            assertTrue(++steps <= 20 * weeks, "Continue moves the week on");
            int week = career.week();
            Advance advance = carryOn(engine, career);
            career = advance.decision() instanceof Decision.OwnFixture own
                    ? engine.simulateOwn(advance.career(), own.fixture().id())
                    : advance.career();
            if (career.week() != week) {
                turned++;
            }
        }
        return career;
    }

    private static void assertSameAfterSaving(CareerEngine engine, Career start, MoveOn moveOn, String when) {
        Career straight = moveOn.from(engine, start);
        Career saved = moveOn.from(engine, CareerMapper.decode(CareerMapper.encode(start)));
        assertEquals(straight.world(), saved.world(), when);
        assertEquals(straight.market(), saved.market(), when);
        assertEquals(straight.squads(), saved.squads(), when);
        assertEquals(straight.competition(), saved.competition(), when);
        assertEquals(straight.money(), saved.money(), when);
        assertEquals(straight.management(), saved.management(), when);
        assertEquals(straight.news(), saved.news(), when);
        assertEquals(straight.own(), saved.own(), when);
        assertEquals(straight, saved, when);
    }

    @Test
    void aMatchTheUserPlaysFeedsItsResultBack() {
        Career career = carryOn(Worlds.founded()).career();
        Fixture fixture = ENGINE.own(career).getFirst();
        OwnMatches.OwnMatch prepared = Worlds.own(ENGINE).prepare(career, fixture.id());
        assertEquals(KENT, prepared.playerTeam().id());
        assertEquals(11, prepared.playerTeam().players().size());
        Career linked = ENGINE.linked(career, prepared.link(), 7);
        Decision waiting = carryOn(linked).decision();
        assertEquals(new Decision.AwaitingMatch(fixture, 7), waiting);
        assertEquals(linked, carryOn(linked).career());
        FixtureSimulator simulator = new FixtureSimulator(new RainForecast());
        Match match = simulator.simulate(Worlds.own(ENGINE).setup(linked, fixture, linked.own().getFirst())).match();
        Career rest = simulateRest(linked, fixture.id());
        Advance advance = ENGINE.advance(rest, Worlds.own(ENGINE).seen(id -> id == 7 ? Optional.of(match) : Optional.empty()));
        assertTrue(advance.career().week() > 1);
        FixtureResult result = advance.career().competition().results().stream()
                .filter(r -> r.fixtureId() == fixture.id()).findFirst().orElseThrow();
        assertNotNull(result.classification());
        assertEquals(simulator.resultOf(Worlds.own(ENGINE).setup(rest, fixture, rest.own().stream()
                .filter(o -> o.fixtureId() == fixture.id()).findFirst().orElseThrow()), match).classification(), result.classification());
    }

    @Test
    void aFixturesConditionsAreKnownBeforeTheSideIsPickedAndAreTheOnesItIsPlayedIn() {
        Career career = carryOn(Worlds.founded()).career();
        Fixture fixture = ENGINE.own(career).getFirst();
        OwnMatches.Conditions conditions = Worlds.own(ENGINE).conditionsOf(career, fixture);

        OwnMatches.OwnMatch prepared = Worlds.own(ENGINE).prepare(career, fixture.id());
        assertEquals(prepared.type(), conditions.type());
        assertEquals(prepared.weather(), conditions.weather(), "as played by the user");
        assertEquals(prepared.surface(), conditions.surface());
        Career linked = ENGINE.linked(career, prepared.link(), 7);
        Match simulated = new FixtureSimulator(new RainForecast())
                .simulate(Worlds.own(ENGINE).setup(linked, fixture, linked.own().getFirst())).match();
        assertEquals(simulated.surface(), conditions.surface(), "as simulated");
        assertEquals(simulated.weather().skies(), conditions.weather().skies());
    }

    @Test
    void aUsersMatchIsPlayedWithTheFixturesTirednessAndInjuryChances() {
        Career career = carryOn(Worlds.founded()).career();
        Fixture fixture = ENGINE.own(career).getFirst();
        OwnMatches.OwnMatch prepared = Worlds.own(ENGINE).prepare(career, fixture.id());

        Set<String> playing = new HashSet<>();
        prepared.playerTeam().players().forEach(p -> playing.add(p.name()));
        prepared.opposition().players().forEach(p -> playing.add(p.name()));
        assertEquals(playing, prepared.fitness().overRisk().keySet(), "anyone may be hurt bowling, as when simulated");
        assertTrue(playing.containsAll(prepared.fitness().carried().keySet()));
    }

    @Test
    void someoneHurtInAMatchTheUserPlaysIsOutAfterwards() {
        Career career = carryOn(Worlds.founded()).career();
        Fixture fixture = ENGINE.own(career).getFirst();
        Career linked = simulateRest(ENGINE.linked(career, Worlds.own(ENGINE).prepare(career, fixture.id()).link(), 7), fixture.id());
        FixtureSetup setup = Worlds.own(ENGINE).setup(linked, fixture, linked.own().stream()
                .filter(o -> o.fixtureId() == fixture.id()).findFirst().orElseThrow());
        LeaguePlayer hurt = (setup.home().clubId() == KENT ? setup.home() : setup.away()).xi().get(5);
        FixtureSimulator simulator = new FixtureSimulator(new RainForecast());
        Match unhurt = simulator.simulate(setup).match();
        Match hurtInIt = simulator.simulate(setup).match();
        hurtInIt.getLatestInnings().injure(Cricketer.player(hurt));
        int day = org.merrihurst.subtletungsten.league.cricket.SeasonDays.start(fixture);

        Career after = ENGINE.advance(linked, Worlds.own(ENGINE).seen(_ -> Optional.of(hurtInIt))).career();
        Career otherwise = ENGINE.advance(linked, Worlds.own(ENGINE).seen(_ -> Optional.of(unhurt))).career();

        assertFalse(after.squads().conditions().get(hurt.id()).fitOn(day + 1), "out for a spell");
        assertTrue(otherwise.squads().conditions().get(hurt.id()).fitOn(day + 1));
    }

    @Test
    void aMatchThatIsntOverKeepsTheWorldWaiting() {
        Career career = carryOn(Worlds.founded()).career();
        Fixture fixture = ENGINE.own(career).getFirst();
        Career linked = ENGINE.linked(career, Worlds.own(ENGINE).prepare(career, fixture.id()).link(), 7);
        Match unfinished = new Match(7, com.google.common.collect.ImmutableList.of(),
                Worlds.own(ENGINE).prepare(career, fixture.id()).playerTeam(), Worlds.own(ENGINE).prepare(career, fixture.id()).opposition(),
                org.merrihurst.subtletungsten.model.MatchType.TWENTY_OVER);
        Advance advance = ENGINE.advance(linked, Worlds.own(ENGINE).seen(_ -> Optional.of(unfinished)));
        assertInstanceOf(Decision.AwaitingMatch.class, advance.decision());
        // The user can give it up
        Career simulated = ENGINE.simulateOwn(linked, fixture.id());
        assertTrue(simulated.own().getFirst().isSimulated());
        assertEquals(1, simulated.own().size());
    }

    @Test
    void aSeasonEndsWithTheMovementOfClubsAndAFreshSeason() {
        // A bid for a player in the same week is told first, as it ranks the same
        assertTrue(Worlds.stopsInFirstSeason().stream().anyMatch(stop -> stop.week() == 13
                        && (stop.decision() instanceof Decision.WindowClosing
                        || stop.decision() instanceof Decision.BidReceived)),
                "the mid-season window's last week is stopped at");
        Career next = Worlds.afterFirstSeason();
        assertEquals(FIRST_SEASON + 1, next.season());
        assertEquals(0, next.week());
        Honour honour = next.competition().honours().getLast();
        assertEquals(FIRST_SEASON, honour.season());
        assertEquals(6, honour.champions().size());
        assertFalse(honour.moves().isEmpty(), "the biggest grounds meet the grading above, so the first season moves clubs");
        assertTrue(honour.cupWinner() > 0);
        assertEquals(List.of(), next.competition().results());
        assertTrue(next.competition().fixtures().size() > 1_000);
        assertTrue(next.competition().fixtures().stream().allMatch(f -> f.season() == next.season()));
        Map<Division, Long> sizes = next.competition().divisions().values().stream()
                .collect(Collectors.groupingBy(d -> d, Collectors.counting()));
        assertEquals(12, sizes.get(CountyPyramid.ONE));
        assertEquals(12, sizes.get(CountyPyramid.FOUR));
        assertEquals(22, sizes.get(CountyPyramid.NATIONAL_NORTH) + sizes.get(CountyPyramid.NATIONAL_SOUTH));
        for (int club : next.competition().divisions().keySet()) {
            long players = next.market().contracts().stream().filter(c -> c.clubId() == club).count();
            assertTrue(players >= 18 && players <= 28, club + " has " + players);
        }
        Set<Integer> contracted = next.market().contracts().stream().map(Contract::playerId)
                .collect(Collectors.toSet());
        assertTrue(contracted.stream().allMatch(id -> next.market().players().stream().anyMatch(p -> p.id() == id)));
        Set<Integer> ids = new HashSet<>();
        next.market().players().forEach(p -> assertTrue(ids.add(p.id()), "player ids stay unique"));
        assertTrue(next.market().players().stream().mapToInt(LeaguePlayer::age).max().orElse(0) <= 42);
        assertEquals(next.season(), next.market().season());
        assertTrue(next.news().stream().anyMatch(n -> n.text().contains("champions")));
        // Each club's money moved over the year without its ledger swelling the save
        assertTrue(next.money().finances().values().stream().allMatch(f -> f.ledger().entries().size() < 2_000));
        // And it carries on into the next season
        Advance on = carryOn(Worlds.QUICK, next);
        assertInstanceOf(Decision.OwnFixture.class, on.decision());
        assertEquals(1, on.career().week());
    }

    @Test
    void aManagerOutOfWorkCanFindAnotherJob() {
        Career career = Worlds.QUICK.resign(Worlds.founded());
        assertTrue(career.userClub().isEmpty());
        Advance advance = carryOn(Worlds.QUICK, career);
        assertFalse(advance.decision().blocking());
        career = advance.career();
        assertTrue(career.week() > 1, "nothing of the user's holds the world up");
        for (int calls = 0; calls < 30 && career.management().vacancies().isEmpty(); calls++) {
            career = carryOn(Worlds.QUICK, career).career();
        }
        assertFalse(career.management().vacancies().isEmpty(), "a job came up");
        int vacancy = career.management().vacancies().getFirst().clubId();
        career = Worlds.QUICK.apply(career, vacancy);
        int offered = career.management().offers().getFirst().clubId();
        career = Worlds.QUICK.accept(career, offered);
        assertEquals(OptionalInt.of(offered), career.userClub());
        assertTrue(career.news().stream().anyMatch(n -> n.text().contains("appointed")));
    }

    @Test
    void theWindowClosingIsntShadowedByABid() {
        Decision closing = new Decision.WindowClosing(13);
        Decision bid = new Decision.BidReceived(1, 2, 100_000);
        Decision expiring = new Decision.ContractsExpiring(3);
        assertEquals(closing, CareerEngine.first(List.of(bid, closing)));
        assertEquals(expiring, CareerEngine.first(List.of(bid, expiring)));
        assertEquals(closing, CareerEngine.first(List.of(bid, expiring, closing)));
    }

    @Test
    void anUnemployedUsersWorldRunsOnWithoutThem() {
        Career career = Worlds.QUICK.resign(Worlds.founded());
        Advance advance = carryOn(Worlds.QUICK, career);
        assertTrue(advance.career().week() > 1);
        assertTrue(advance.career().userClub().isEmpty());
        assertFalse(advance.played().isEmpty());
    }

    @Test
    void aWashedOutCupTieTheUserPlaysGoesToTheReserveDay() {
        Career career = carryOn(Worlds.founded()).career();
        while (ENGINE.own(career).stream().noneMatch(Fixture::isCup)) {
            for (Fixture fixture : ENGINE.own(career)) {
                career = ENGINE.simulateOwn(career, fixture.id());
            }
            career = carryOn(career).career();
        }
        Fixture tie = ENGINE.own(career).stream().filter(Fixture::isCup).findFirst().orElseThrow();
        OwnMatches.OwnMatch prepared = Worlds.own(ENGINE).prepare(career, tie.id());
        Career linked = ENGINE.linked(career, prepared.link(), 7);
        Match washedOut = new Match(7, com.google.common.collect.ImmutableList.of(), prepared.playerTeam(),
                prepared.opposition(), prepared.type(), null, MatchWeather.NEUTRAL.withStoppages(
                List.of(new Stoppage(Stoppage.Cause.RAIN, 0, prepared.type().getMaxOvers()))));

        Career waiting = ENGINE.withReserveDays(linked, Worlds.own(ENGINE).seen(_ -> Optional.of(washedOut)));

        OwnFixture own = waiting.own().stream().filter(o -> o.fixtureId() == tie.id()).findFirst().orElseThrow();
        assertTrue(own.awaitsReserveDay());
        assertTrue(ENGINE.isReserveDay(waiting, tie.id()));
        assertSame(waiting, ENGINE.withReserveDays(waiting, Worlds.own(ENGINE).seen(_ -> Optional.of(washedOut))));
        OwnMatches.OwnMatch again = Worlds.own(ENGINE).prepare(waiting, tie.id());
        assertEquals(Worlds.own(ENGINE).conditionsOf(waiting, tie).weather(), again.weather());
        OwnFixture replay = ENGINE.linked(waiting, again.link(), 8).own().stream()
                .filter(o -> o.fixtureId() == tie.id()).findFirst().orElseThrow();
        assertEquals(0, replay.washedOutDays());
    }

    @Test
    void foundingGivesEachClubTheFollowingItsStarsBring() {
        Career founded = Worlds.founded();
        Map<Integer, Popularity> ordinary = new HashMap<>();
        founded.money().popularity().keySet().forEach(id -> ordinary.put(id, Popularity.ORDINARY));
        int outside = 99_999;
        ordinary.put(outside, Popularity.ORDINARY);
        Career career = founded.withMoney(founded.money().withPopularity(ordinary));
        Career settled = CareerEngine.withStarsFollowing(career);
        MarketBook book = MarketBook.open(career.market(), 0);
        for (var club : book.clubs()) {
            int stars = WeeklyBoards.stars(book, club.clubId(), club.division());
            assertEquals(Popularity.ORDINARY.established(stars), settled.money().popularity().get(club.clubId()));
        }
        assertEquals(Popularity.ORDINARY, settled.money().popularity().get(outside), "a club the market doesn't hold is left alone");
    }
}
