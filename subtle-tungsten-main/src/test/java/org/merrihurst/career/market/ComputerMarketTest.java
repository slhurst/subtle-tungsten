package org.merrihurst.career.market;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Contract;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketSport;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.cricket.Role;
import org.merrihurst.subtletungsten.persistence.AthleteCodec;
import org.merrihurst.subtletungsten.persistence.Divisions;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComputerMarketTest {

    private static void assertLegal(MarketState state, Set<Integer> except) {
        MarketBook book = MarketBook.open(state, CricketSport.SQUADS, 0);
        for (MarketClub club : state.clubs()) {
            if (except.contains(club.clubId())) {
                continue;
            }
            List<LeaguePlayer> own = book.ownPlayers(club.clubId());
            String who = "club " + club.clubId() + " with " + own.size();
            assertTrue(own.size() >= CricketSport.SQUADS.minimum(), who);
            assertTrue(book.roster(club.clubId()).size() <= CricketSport.SQUADS.maximum(), who);
            assertTrue(own.stream().anyMatch(p -> Cricketer.player(p).wicketkeeper()), who);
            assertTrue(own.stream().filter(p -> !p.overseas()).count() >= CricketSport.SQUADS.homeMinimum(), who);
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
                    MarketRound round = ComputerMarket.trade(state, CricketSport.SQUADS, week, Set.of(), random);
                    state = round.state();
                    round.deals().forEach(d -> seen.add(d.type()));
                    assertLegal(state, Set.of());
                }
                SeasonEnd end = ComputerMarket.endSeason(state, CricketSport.SQUADS, Set.of());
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
        assertEquals(ComputerMarket.trade(state, CricketSport.SQUADS, 0, Set.of(1), new Random(3)),
                ComputerMarket.trade(state, CricketSport.SQUADS, 0, Set.of(1), new Random(3)));
    }

    @Test
    void theUsersClubIsLeftAloneButBidFor() {
        MarketState state = MarketWorld.pyramid(2).state();
        List<Contract> mine = state.contracts().stream().filter(c -> c.clubId() == 7).toList();
        List<Bid> approaches = new ArrayList<>();
        for (int seed = 0; seed < 40; seed++) {
            MarketRound round = ComputerMarket.trade(state, CricketSport.SQUADS, 0, Set.of(7), new Random(seed));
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
            opening += ComputerMarket.trade(state, CricketSport.SQUADS, 12, Set.of(7), new Random(seed)).approaches().size();
            assertTrue(ComputerMarket.trade(state, CricketSport.SQUADS, 13, Set.of(7), new Random(seed)).approaches().isEmpty(),
                    "they'd come too late to answer");
        }
        assertTrue(opening > 0);
    }

    @Test
    void aShutWindowDoesNoBusiness() {
        MarketRound round = ComputerMarket.trade(MarketWorld.pyramid(1).state(), CricketSport.SQUADS, 5, Set.of(), new Random(1));
        assertTrue(round.deals().isEmpty());
    }

    @Test
    void aClubOverItsBudgetSellsOrReleases() {
        MarketWorld world = MarketWorld.pyramid(4);
        world.clubs.set(0, new MarketClub(1, CountyPyramid.ONE, 1, 0, false));
        // Spare players above the full-time minimum, so that there's someone to let go
        MarketRound round = ComputerMarket.trade(world.state(), CricketSport.SQUADS, 0, Set.of(), new Random(1));
        assertTrue(round.deals().stream().anyMatch(d -> d.fromClubId() == 1 && d.type() != DealType.LOAN));
        assertLegal(round.state(), Set.of());
    }

    @Test
    void aClubOverItsBudgetReleasesOnlyThoseWhoseSeveranceItCanAfford() {
        MarketWorld poor = new MarketWorld().club(1, CountyPyramid.ONE).squad(1, 76);
        poor.clubs.set(0, new MarketClub(1, CountyPyramid.ONE, 1, 0, false));
        MarketRound kept = ComputerMarket.trade(poor.state(), CricketSport.SQUADS, 0, Set.of(), new Random(1));
        assertTrue(kept.deals().stream().noneMatch(d -> d.type() == DealType.RELEASE));

        MarketWorld rich = new MarketWorld().club(1, CountyPyramid.ONE).squad(1, 76);
        rich.clubs.set(0, new MarketClub(1, CountyPyramid.ONE, 1, 100_000_000, false));
        MarketRound released = ComputerMarket.trade(rich.state(), CricketSport.SQUADS, 0, Set.of(), new Random(1));
        List<Deal> releases = released.deals().stream().filter(d -> d.type() == DealType.RELEASE).toList();
        assertFalse(releases.isEmpty());
        assertTrue(releases.stream().allMatch(d -> d.fee() > 0));
        long paid = releases.stream().mapToLong(Deal::fee).sum();
        assertEquals(100_000_000 - paid, released.state().clubs().getFirst().cash());
    }

    @Test
    void administrationForcesSalesEvenWithTheWindowShut() {
        MarketBook book = MarketWorld.pyramid(5).open(6);
        ComputerMarket.forcedSale(book, 1, 3, Set.of(2));
        assertEquals(19, book.ownPlayers(1).size());
        assertTrue(book.deals().stream().allMatch(d -> d.type() == DealType.TRANSFER || d.type() == DealType.RELEASE));
        assertTrue(book.deals().stream().noneMatch(d -> d.toClubId() == 2));
        ComputerMarket.forcedSale(book, 1, 30, Set.of());
        assertEquals(CricketSport.SQUADS.minimum(), book.ownPlayers(1).size());
        assertTrue(book.deals().stream().filter(d -> d.type() == DealType.RELEASE).allMatch(d -> d.fee() == 0),
                "a club in administration pays no severance");
    }

    @Test
    void aClubWithNobodyToSignIsReportedShort() {
        MarketWorld world = new MarketWorld().club(1, CountyPyramid.ONE).club(2, CountyPyramid.TWO).squad(2, 68);
        world.freeAgent(Role.KEEPER, 90, 25);
        SeasonEnd end = ComputerMarket.endSeason(world.state(), CricketSport.SQUADS, Set.of());
        assertEquals(List.of(1), end.shortClubs());
    }

    @Test
    void aUserWhoLetsContractsRunOutCanFillTheRoster() {
        MarketWorld world = MarketWorld.pyramid(6);
        world.contracts.replaceAll(c -> c.clubId() == 1
                ? new Contract(c.playerId(), 1, c.annualWage(), world.season, true) : c);
        SeasonEnd end = ComputerMarket.endSeason(world.state(), CricketSport.SQUADS, Set.of(1));
        MarketBook book = MarketBook.open(end.state(), CricketSport.SQUADS, 0);
        assertTrue(book.ownPlayers(1).isEmpty());
        assertTrue(ComputerMarket.fillRoster(book, 1));
        assertLegal(book.state(), Set.of());
    }

    /**
     * Stopgaps of the floor's ability, made with ids from 10,000, which records the floor each was asked for.
     */
    private static Stopgaps madeAtTheFloor(List<Double> floors) {
        int[] ids = {10_000};
        return (_, keeper, floor) -> {
            floors.add(floor);
            return Optional.of(MarketWorld.player(ids[0]++, keeper ? Role.KEEPER : Role.BATTER,
                    (int) Math.round(floor), 28, false));
        };
    }

    @Test
    void aClubLeftWithOnlyWeakFreeAgentsSignsStopgapsAtItsLevel() {
        MarketWorld world = MarketWorld.pyramid(6);
        world.contracts.replaceAll(c -> c.clubId() == 1
                ? new Contract(c.playerId(), 1, c.annualWage(), world.season, true) : c);
        SeasonEnd end = ComputerMarket.endSeason(world.state(), CricketSport.SQUADS, Set.of(1));
        MarketBook book = MarketBook.open(end.state(), CricketSport.SQUADS, 0);
        // Only those far below the club's level are left
        double floor = book.typicalAbility(book.club(1).division()) - ComputerMarket.STOPGAP_MARGIN;
        MarketState weak = book.state();
        MarketState left = new MarketState(weak.season(), weak.players().stream()
                .filter(p -> book.contract(p.id()).isPresent() || PlayerValuation.ability(p) < floor - 10)
                .toList(), weak.clubs(), weak.contracts(), weak.loans());
        MarketBook short1 = MarketBook.open(left, CricketSport.SQUADS, 0);
        List<Double> floors = new ArrayList<>();
        assertTrue(ComputerMarket.fillRoster(short1, 1, madeAtTheFloor(floors)));
        assertLegal(short1.state(), Set.of());
        assertEquals(CricketSport.SQUADS.minimum(), short1.ownPlayers(1).size());
        assertTrue(short1.ownPlayers(1).stream().allMatch(p -> p.id() >= 10_000));
        assertTrue(floors.stream().allMatch(f -> f == floor));
        assertTrue(short1.deals().stream().allMatch(d -> d.type() == DealType.FREE_SIGNING && d.toClubId() == 1));
    }

    @Test
    void aClubTakesAFreeAgentAtItsLevelBeforeAStopgap() {
        MarketWorld world = new MarketWorld().club(1, CountyPyramid.ONE).club(2, CountyPyramid.ONE).squad(2, 75);
        world.freeAgent(Role.KEEPER, 74, 27);
        for (int i = 0; i < CricketSport.SQUADS.minimum() - 1; i++) {
            world.freeAgent(Role.BATTER, 73, 27);
        }
        MarketBook book = MarketBook.open(world.state(), CricketSport.SQUADS, 0);
        List<Double> floors = new ArrayList<>();
        assertTrue(ComputerMarket.fillRoster(book, 1, madeAtTheFloor(floors)));
        assertTrue(floors.isEmpty());
    }

    @Test
    void withoutStopgapsAClubSignsWhoeverIsLeft() {
        MarketWorld world = new MarketWorld().club(1, CountyPyramid.ONE).club(2, CountyPyramid.ONE).squad(2, 75);
        world.freeAgent(Role.KEEPER, 30, 27);
        for (int i = 0; i < CricketSport.SQUADS.minimum() - 1; i++) {
            world.freeAgent(Role.BATTER, 30, 27);
        }
        MarketBook book = MarketBook.open(world.state(), CricketSport.SQUADS, 0);
        assertTrue(ComputerMarket.fillRoster(book, 1, Stopgaps.NONE));
        assertEquals(CricketSport.SQUADS.minimum(), book.ownPlayers(1).size());
    }

    @Test
    void aStopgapNoBetterThanTheBestFreeAgentIsPassedOver() {
        MarketWorld world = new MarketWorld().club(1, CountyPyramid.ONE).club(2, CountyPyramid.ONE).squad(2, 75);
        world.freeAgent(Role.KEEPER, 60, 27);
        for (int i = 0; i < CricketSport.SQUADS.minimum() - 1; i++) {
            world.freeAgent(Role.BATTER, 60, 27);
        }
        MarketBook book = MarketBook.open(world.state(), CricketSport.SQUADS, 0);
        int[] ids = {10_000};
        // Made well below the floor
        Stopgaps poor = (_, keeper, floor) -> Optional.of(MarketWorld.player(ids[0]++,
                keeper ? Role.KEEPER : Role.BATTER, (int) floor - 20, 28, false));
        assertTrue(ComputerMarket.fillRoster(book, 1, poor));
        assertTrue(book.ownPlayers(1).stream().allMatch(p -> p.id() < 10_000));
    }

    @Test
    void aClubMakesUpItsNumbersFromItsAcademyFirst() {
        MarketWorld world = new MarketWorld().club(1, CountyPyramid.ONE).club(2, CountyPyramid.ONE).squad(2, 75);
        for (int i = 0; i < CricketSport.SQUADS.minimum(); i++) {
            world.freeAgent(Role.BATTER, 74, 27);
        }
        MarketBook book = MarketBook.open(world.state(), CricketSport.SQUADS, 0);
        List<LeaguePlayer> academy = new ArrayList<>();
        academy.add(MarketWorld.player(20_000, Role.KEEPER, 40, 18, false));
        academy.add(MarketWorld.player(20_001, Role.BATTER, 45, 19, false));
        List<Double> floors = new ArrayList<>();
        Stopgaps stopgaps = new Stopgaps() {
            @Override
            public Optional<LeaguePlayer> find(int clubId, boolean keeper, double floor) {
                return madeAtTheFloor(floors).find(clubId, keeper, floor);
            }

            @Override
            public Optional<LeaguePlayer> academy(int clubId, boolean keeper) {
                return academy.isEmpty() ? Optional.empty() : Optional.of(academy.removeFirst());
            }
        };
        assertTrue(ComputerMarket.fillRoster(book, 1, stopgaps));
        List<Deal> promotions = book.deals().stream().filter(d -> d.type() == DealType.PROMOTION).toList();
        assertEquals(List.of(20_000, 20_001), promotions.stream().map(Deal::playerId).toList());
        Contract contract = book.contract(20_000).orElseThrow();
        assertEquals(book.season() + MarketRules.YOUTH_CONTRACT_SEASONS - 1, contract.expirySeason());
        assertEquals(PlayerValuation.youthWage(CountyPyramid.ONE), contract.annualWage());
        assertTrue(contract.fullTime());
        // The rest came from the free agents, who were at the club's level
        assertTrue(floors.isEmpty());
        assertEquals(CricketSport.SQUADS.minimum(), book.ownPlayers(1).size());
    }

    @Test
    void aYoungsterCannotBePromotedIntoAFullRosterOrTwice() {
        MarketWorld world = new MarketWorld().club(1, CountyPyramid.ONE).squad(1, 75);
        for (int i = 0; i < CricketSport.SQUADS.maximum() - 20; i++) {
            world.signed(1, Role.BATTER, 60, 25);
        }
        LeaguePlayer free = world.freeAgent(Role.BATTER, 60, 27);
        MarketBook book = MarketBook.open(world.state(), CricketSport.SQUADS, 0);
        assertThrows(IllegalStateException.class,
                () -> book.promote(MarketWorld.player(20_000, Role.BATTER, 40, 18, false), 1));
        assertThrows(IllegalArgumentException.class, () -> book.promote(free, 1));
    }

    @Test
    void aStopgapCannotBeSomeoneAlreadyInTheMarket() {
        MarketWorld world = new MarketWorld().club(1, CountyPyramid.ONE).squad(1, 75);
        LeaguePlayer free = world.freeAgent(Role.BATTER, 60, 27);
        MarketBook book = MarketBook.open(world.state(), CricketSport.SQUADS, 0);
        assertThrows(IllegalArgumentException.class, () -> book.signStopgap(free, 1));
    }

    /**
     * A club with a role for everyone and nobody under contract elsewhere to buy, and some free agents better than all
     * of its players.
     */
    private static MarketWorld fullSquadWithStarsFree(int stars) {
        MarketWorld world = new MarketWorld().club(1, CountyPyramid.ONE).squad(1, 75);
        for (int i = 0; i < stars; i++) {
            world.freeAgent(Role.BATTER, 90, 26);
        }
        return world;
    }

    /**
     * A buyer short of its target roster, and an embargoed seller (so that it buys nothing back) with a star whose
     * asking price is the dearest fee on offer. Every buyer's player is paid the given wage.
     */
    private static MarketWorld starForSale(long buyerWage, long buyerCash) {
        MarketWorld world = new MarketWorld().club(1, CountyPyramid.ONE).club(2, CountyPyramid.ONE).squad(1, 75).squad(2, 75);
        world.signed(2, Role.BATTER, 85, 25);
        world.clubs.set(0, new MarketClub(1, CountyPyramid.ONE, 1_000_000_000, buyerCash, false));
        world.clubs.set(1, new MarketClub(2, CountyPyramid.ONE, 1_000_000_000, 0, true));
        world.contracts.replaceAll(c -> c.clubId() == 1
                ? new Contract(c.playerId(), 1, buyerWage, c.expirySeason(), c.fullTime()) : c);
        return world;
    }

    /** The star is the last player {@link #starForSale} adds. */
    private static int star(MarketWorld world) {
        return world.players.getLast().id();
    }

    private static boolean starBought(MarketWorld world) {
        MarketRound round = ComputerMarket.trade(world.state(), CricketSport.SQUADS, 0, Set.of(), new Random(1));
        return round.deals().stream().anyMatch(d -> d.playerId() == star(world) && d.type() == DealType.TRANSFER);
    }

    @Test
    void aFeeIsHeldToAShareOfTheBuyersWageBill() {
        long cash = 100_000_000;
        MarketWorld poor = starForSale(400_000, cash);
        MarketBook book = poor.open(0);
        long asking = book.askingPrice(star(poor), 1);
        int best = poor.players.stream().mapToInt(p -> PlayerValuation.ability(p)).max().orElseThrow();
        assertEquals(best, PlayerValuation.ability(book.player(star(poor))), "the star is tried first");
        assertTrue(asking > book.wageBill(1) / 8 && asking <= cash * 3 / 4, "only the wage bill stands in the way");
        assertFalse(starBought(poor));
        // With a wage bill over eight times the fee, the same club pays the same asking price
        int squad = book.ownPlayers(1).size();
        assertTrue(starBought(starForSale(asking * 8 / squad + 100, cash)));
    }

    @Test
    void aFeeLeavesAQuarterOfTheBuyersCashInTheBank() {
        long wage = 4_000_000;
        MarketWorld world = starForSale(wage, 100_000_000);
        MarketBook book = world.open(0);
        long asking = book.baseAskingPrice(star(world));
        assertTrue(asking <= book.wageBill(1) / 8, "the wage bill doesn't stand in the way");
        assertFalse(starBought(starForSale(wage, asking)), "it could pay, but it would empty the bank");
        assertTrue(starBought(starForSale(wage, asking * 4 / 3 + 100)));
    }

    private static List<Deal> freeSignings(MarketRound round) {
        return round.deals().stream().filter(d -> d.type() == DealType.FREE_SIGNING).toList();
    }

    @Test
    void freeAgentsTheClubDoesNotNeedAreLeftForTheUserBeforeTheSeason() {
        MarketRound round = ComputerMarket.trade(fullSquadWithStarsFree(3).state(), CricketSport.SQUADS, 0, Set.of(), new Random(1));
        assertEquals(List.of(), freeSignings(round));
    }

    @Test
    void midSeasonAClubSignsOneFreeAgentBetterThanItsWeakestRegular() {
        MarketRound round = ComputerMarket.trade(fullSquadWithStarsFree(3).state(), CricketSport.SQUADS, 12, Set.of(), new Random(1));
        assertEquals(1, freeSignings(round).size(), "one a round, however many it could afford");
        assertEquals(2, MarketBook.open(round.state(), CricketSport.SQUADS, 12).freeAgents().size());
    }

    @Test
    void midSeasonAFreeAgentNoBetterThanTheRegularsIsLeftByAClubWithEnoughPlayers() {
        MarketWorld world = new MarketWorld().club(1, CountyPyramid.ONE).squad(1, 75);
        world.signed(1, Role.BATTER, 75, 25);
        world.signed(1, Role.PACE, 75, 25);
        world.freeAgent(Role.BATTER, 72, 26);
        assertEquals(List.of(), freeSignings(ComputerMarket.trade(world.state(), CricketSport.SQUADS, 12, Set.of(), new Random(1))));
    }

    @Test
    void midSeasonAClubShortOfPlayersMakesUpItsNumbersFromTheFreeAgents() {
        MarketWorld world = new MarketWorld().club(1, CountyPyramid.ONE).squad(1, 75);
        world.freeAgent(Role.BATTER, 72, 26);
        assertEquals(1, freeSignings(ComputerMarket.trade(world.state(), CricketSport.SQUADS, 12, Set.of(), new Random(1))).size());
        assertEquals(List.of(), freeSignings(ComputerMarket.trade(world.state(), CricketSport.SQUADS, 0, Set.of(), new Random(1))),
                "but not before the user has had a look");
    }

    @Test
    void aClubShortOfARoleSignsAFreeAgentForItBeforeTheSeason() {
        MarketWorld world = fullSquadWithStarsFree(3);
        // Down to one keeper, which leaves a gap the board would want filled at once
        int keeper = world.contracts.getFirst().playerId();
        world.contracts.removeFirst();
        world.players.removeIf(p -> p.id() == keeper);
        LeaguePlayer gloves = world.freeAgent(Role.KEEPER, 74, 27);
        List<Deal> signed = freeSignings(ComputerMarket.trade(world.state(), CricketSport.SQUADS, 0, Set.of(), new Random(1)));
        assertEquals(List.of(gloves.id()), signed.stream().map(Deal::playerId).toList());
    }

    @Test
    void wantingAFreeAgentDependsOnNeedTheWindowAndQuality() {
        LeaguePlayer good = MarketWorld.player(1, Role.BATTER, 80, 25, false);
        int ability = PlayerValuation.ability(good);
        assertTrue(ComputerMarket.wantsFreeAgent(good, true, false, 90, 0));
        assertFalse(ComputerMarket.wantsFreeAgent(good, false, true, 70, 0), "before the user has looked");
        assertTrue(ComputerMarket.wantsFreeAgent(good, false, false, 70, 12));
        assertFalse(ComputerMarket.wantsFreeAgent(good, false, false, ability, 13));
        assertTrue(ComputerMarket.wantsFreeAgent(good, false, true, ability, 13), "to make up the numbers");
        assertFalse(ComputerMarket.wantsFreeAgent(good, false, true, 70, 5), "with the window shut");
        assertTrue(ComputerMarket.wantsFreeAgent(good, true, false, 90, 5));
    }

    @Test
    void theStateSurvivesJson() {
        MarketState state = ComputerMarket.trade(MarketWorld.pyramid(1).state(), CricketSport.SQUADS, 0, Set.of(), new Random(1)).state();
        JsonMapper mapper = JsonMapper.builder().addModule(Divisions.module(CountyPyramid.PYRAMID)).addModule(AthleteCodec.cricket()).build();
        assertEquals(state, mapper.readValue(mapper.writeValueAsString(state), MarketState.class));
    }

    @Test
    void aRichClubPaysAboveWhatPlayersAskAndAPoorOneDoesNot() {
        MarketWorld world = new MarketWorld().club(1, CountyPyramid.ONE).squad(1, 76).club(2, CountyPyramid.ONE).squad(2, 76);
        long going = PlayerValuation.averageWage(CountyPyramid.ONE) * 20;
        world.clubs.set(0, new MarketClub(1, CountyPyramid.ONE, going * 10, 0, false));
        world.clubs.set(1, new MarketClub(2, CountyPyramid.ONE, going / 2, 0, false));
        MarketBook book = world.open(0);
        assertEquals(ComputerMarket.MOST_PREMIUM, ComputerMarket.premium(book, 1));
        assertEquals(1, ComputerMarket.premium(book, 2));
        LeaguePlayer free = world.freeAgent(Role.BATTER, 76, 26);
        book = world.open(0);
        long asked = book.demand(free.id(), 1).annualWage();
        assertTrue(ComputerMarket.offer(book, free.id(), 1, ComputerMarket.premium(book, 1)).annualWage() > asked);
        assertEquals(asked, ComputerMarket.offer(book, free.id(), 2, ComputerMarket.premium(book, 2)).annualWage());
    }

    @Test
    void aPremiumIsOnTheGoingRateSoItDoesNotGrowWithEachMove() {
        MarketWorld world = new MarketWorld().club(1, CountyPyramid.ONE).club(2, CountyPyramid.ONE);
        LeaguePlayer star = world.signed(1, Role.BATTER, 76, 26);
        MarketBook book = world.open(0);
        long going = book.goingRate(star.id(), 2).annualWage();
        // Paid half as much again as he'd ask, which the next club must at least match
        world.contracts.set(0, new Contract(star.id(), 1, going * 3 / 2, world.season + 1, true));
        book = world.open(0);
        assertEquals(going * 3 / 2, book.demand(star.id(), 2).annualWage());
        assertEquals(going * 3 / 2, ComputerMarket.offer(book, star.id(), 2, 1.25).annualWage());
        assertEquals(PlayerValuation.roundToHundred(going * 1.75),
                ComputerMarket.offer(book, star.id(), 2, 1.75).annualWage());
    }

    @Test
    void theRicherTheClubTheSmallerAnUpgradeItSignsFor() {
        assertEquals(ComputerMarket.PLAIN_UPGRADE, ComputerMarket.upgradeMargin(1));
        assertEquals(ComputerMarket.RICHEST_UPGRADE, ComputerMarket.upgradeMargin(ComputerMarket.UPGRADE_PREMIUM));
        assertEquals(ComputerMarket.RICHEST_UPGRADE, ComputerMarket.upgradeMargin(ComputerMarket.MOST_PREMIUM));
        assertTrue(ComputerMarket.upgradeMargin(1.4) < ComputerMarket.PLAIN_UPGRADE);
    }

    /**
     * A club with a full squad of about 76 in Division One, so short of nobody, whose budget is so many times what the
     * squad would ask.
     */
    private static MarketWorld squadWithBudget(double times) {
        MarketWorld world = new MarketWorld().club(1, CountyPyramid.ONE).squad(1, 76);
        world.signed(1, Role.BATTER, 74, 25);
        world.signed(1, Role.PACE, 74, 25);
        MarketBook book = world.open(0);
        long going = world.contracts.stream().mapToLong(c -> book.goingRate(c.playerId(), 1).annualWage()).sum();
        // Enough to pay a fee, but not so much that players ask the club more for it (Wealth)
        long cash = Math.round(PlayerValuation.averageWage(CountyPyramid.ONE) * CricketSport.SQUADS.target()
                * Wealth.FREE_SEASONS);
        world.clubs.set(0, new MarketClub(1, CountyPyramid.ONE, (long) (going * times), cash, false));
        return world;
    }

    @Test
    void aPremiumIsWhatTakesTheSquadsWagesToTheirShareOfTheBudget() {
        MarketWorld world = squadWithBudget(1.2 / ComputerMarket.SPENDING_SHARE);
        assertEquals(1.2, ComputerMarket.premium(world.open(0), 1), 0.01);
    }

    @Test
    void aRichClubRenewsAtItsPremium() {
        long[] bills = new long[2];
        double[] budgets = {1.2, 100};
        for (int i = 0; i < 2; i++) {
            MarketWorld world = squadWithBudget(budgets[i]);
            world.contracts.replaceAll(c -> new Contract(c.playerId(), 1, c.annualWage(), world.season, true));
            SeasonEnd end = ComputerMarket.endSeason(world.state(), CricketSport.SQUADS, Set.of());
            assertTrue(end.deals().stream().anyMatch(d -> d.type() == DealType.RENEWAL));
            bills[i] = MarketBook.open(end.state(), CricketSport.SQUADS, 0).wageBill(1);
        }
        assertTrue(bills[1] > (ComputerMarket.MOST_PREMIUM - 0.05) * bills[0], bills[1] + " against " + bills[0]);
    }

    @Test
    void aRichClubSignsForASmallerUpgradeThanAPlainOne() {
        for (double times : new double[]{1.2, 100}) {
            MarketWorld world = squadWithBudget(times).club(2, CountyPyramid.ONE).squad(2, 72);
            world.signed(2, Role.BATTER, 80, 31);
            MarketRound round = ComputerMarket.trade(world.state(), CricketSport.SQUADS, 0, Set.of(), new Random(1));
            boolean signed = round.deals().stream().anyMatch(d -> d.toClubId() == 1 && d.type() == DealType.TRANSFER);
            assertEquals(times > 1.2, signed, "budget " + times + " times the squad's asking");
        }
    }
}
