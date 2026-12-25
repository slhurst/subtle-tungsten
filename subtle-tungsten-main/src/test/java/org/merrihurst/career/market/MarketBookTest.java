package org.merrihurst.career.market;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Contract;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketSport;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.cricket.Role;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarketBookTest {

    /** Clubs 1 (County Championship), 2 (Division Three) and 3 (National League), each with twenty players. */
    private static MarketWorld world() {
        return new MarketWorld().club(1, CountyPyramid.ONE).club(2, CountyPyramid.FOUR).club(3, CountyPyramid.NATIONAL_NORTH)
                .squad(1, 76).squad(2, 56).squad(3, 46);
    }

    private static final int FIRST_AT_TWO = 21;

    @Test
    void windowsAreThePreSeasonAndMidSeason() {
        assertEquals(TransferWindow.PRE_SEASON, TransferWindow.at(0).orElseThrow());
        assertEquals(TransferWindow.MID_SEASON, TransferWindow.at(12).orElseThrow());
        assertTrue(TransferWindow.at(5).isEmpty());
        assertTrue(TransferWindow.at(14).isEmpty());
    }

    @Test
    void youthAndTimeLeftAndABigSellerRaiseTheValue() {
        LeaguePlayer young = MarketWorld.player(1, Role.BATTER, 70, 20, false);
        LeaguePlayer old = MarketWorld.player(2, Role.BATTER, 70, 34, false);
        long value = PlayerValuation.value(young, CountyPyramid.TWO, 68, 2);
        assertTrue(value > PlayerValuation.value(old, CountyPyramid.TWO, 68, 2));
        assertTrue(value > PlayerValuation.value(young, CountyPyramid.TWO, 68, 0));
        assertTrue(value > PlayerValuation.value(young, CountyPyramid.FOUR, 68, 2));
        assertTrue(PlayerValuation.wage(old, CountyPyramid.ONE, 76) > PlayerValuation.wage(old, CountyPyramid.NATIONAL_SOUTH, 46));
    }

    @Test
    void aSellerAcceptsCountersOrRejectsByTheFee() {
        MarketBook book = world().open(0);
        long asking = book.baseAskingPrice(FIRST_AT_TWO);
        assertEquals(Verdict.ACCEPT, book.respondToBid(new Bid(1, FIRST_AT_TWO, asking)).verdict());
        BidResponse counter = book.respondToBid(new Bid(1, FIRST_AT_TWO, asking * 8 / 10));
        assertEquals(Verdict.COUNTER, counter.verdict());
        assertEquals(asking, counter.fee());
        assertEquals(Verdict.REJECT, book.respondToBid(new Bid(1, FIRST_AT_TWO, asking / 2)).verdict());
    }

    @Test
    void aTransferMovesThePlayerAndTheFee() {
        MarketBook book = world().open(0);
        long fee = book.baseAskingPrice(FIRST_AT_TWO);
        long cash = book.club(1).cash();
        long sellerCash = book.club(2).cash();
        Deal deal = book.transfer(new Bid(1, FIRST_AT_TWO, fee), book.demand(FIRST_AT_TWO, 1));
        assertEquals(DealType.TRANSFER, deal.type());
        assertEquals(2, deal.fromClubId());
        assertEquals(1, book.contract(FIRST_AT_TWO).orElseThrow().clubId());
        assertEquals(cash - fee, book.club(1).cash());
        assertEquals(sellerCash + fee, book.club(2).cash());
        assertEquals(List.of(deal), book.deals());
    }

    @Test
    void biddingIsRefusedOutsideTheRules() {
        MarketWorld world = world();
        LeaguePlayer free = world.freeAgent(Role.PACE, 50, 25);
        MarketBook open = world.open(0);
        assertTrue(world.open(5).transferBlock(new Bid(1, FIRST_AT_TWO, 1)).isPresent());
        assertTrue(open.transferBlock(new Bid(2, FIRST_AT_TWO, 1)).isPresent());
        assertTrue(open.transferBlock(new Bid(1, free.id(), 1)).isPresent());
        assertTrue(open.transferBlock(new Bid(1, FIRST_AT_TWO, -1)).isPresent());
        assertTrue(open.transferBlock(new Bid(1, FIRST_AT_TWO, Long.MAX_VALUE)).isPresent());
        world.clubs.set(0, new MarketClub(1, CountyPyramid.ONE, 100_000_000, 100_000_000, true));
        assertTrue(world.open(0).transferBlock(new Bid(1, FIRST_AT_TWO, 1)).isPresent());
        assertEquals(0, open.value(free.id()));
        assertEquals(0, open.baseAskingPrice(free.id()));
        assertThrows(IllegalArgumentException.class, () -> open.player(999));
        assertThrows(IllegalArgumentException.class, () -> open.club(999));
    }

    @Test
    void aStarWontDropToTheNationalLeagueOrGoPartTime() {
        MarketBook book = world().open(0);
        assertEquals("They won't go part-time", book.unwilling(FIRST_AT_TWO, 3).orElseThrow());
        assertEquals("They won't drop a division", book.unwilling(1, 2).orElseThrow());
        assertTrue(book.unwilling(FIRST_AT_TWO, 1).isEmpty());
        TermsResponse response = book.respondToTerms(1, 2, book.demand(1, 2));
        assertEquals(Verdict.REJECT, response.verdict());
        MarketWorld world = world();
        LeaguePlayer star = world.freeAgent(Role.BATTER, 80, 25);
        assertTrue(world.open(0).unwilling(star.id(), 2).isPresent());
        assertTrue(world.open(0).unwilling(star.id(), 1).isEmpty());
    }

    @Test
    void aPlayerHagglesOverTheWage() {
        MarketBook book = world().open(0);
        PersonalTerms asked = book.demand(FIRST_AT_TWO, 1);
        assertEquals(Verdict.ACCEPT, book.respondToTerms(FIRST_AT_TWO, 1, asked).verdict());
        PersonalTerms low = new PersonalTerms(asked.annualWage() * 8 / 10, 2, true);
        assertEquals(Verdict.COUNTER, book.respondToTerms(FIRST_AT_TWO, 1, low).verdict());
        assertEquals(Verdict.REJECT, book.respondToTerms(FIRST_AT_TWO, 1, new PersonalTerms(1, 2, true)).verdict());
        assertEquals(Verdict.REJECT,
                book.respondToTerms(FIRST_AT_TWO, 1, new PersonalTerms(asked.annualWage(), 6, true)).verdict());
        assertEquals(Verdict.REJECT,
                book.respondToTerms(FIRST_AT_TWO, 1, new PersonalTerms(asked.annualWage(), 2, false)).verdict());
        assertThrows(IllegalStateException.class, () -> book.transfer(new Bid(1, FIRST_AT_TWO, 1000), low));
    }

    @Test
    void freeAgentsSignInAnyWeekWithinTheWageBudget() {
        MarketWorld world = world();
        LeaguePlayer free = world.freeAgent(Role.PACE, 55, 25);
        MarketBook book = world.open(5);
        PersonalTerms terms = book.demand(free.id(), 2);
        Deal deal = book.signFreeAgent(free.id(), 2, terms);
        assertEquals(0, deal.fee());
        assertEquals(world.season + terms.seasons() - 1, book.contract(free.id()).orElseThrow().expirySeason());
        assertThrows(IllegalStateException.class, () -> book.signFreeAgent(free.id(), 2, terms));
        world.clubs.set(1, new MarketClub(2, CountyPyramid.FOUR, 0, 0, false));
        assertThrows(IllegalStateException.class, () -> world.open(5).signFreeAgent(free.id(), 2, terms));
    }

    @Test
    void renewalsExtendAndExpiryFrees() {
        MarketBook book = world().open(MarketRules.SEASON_WEEKS);
        book.renew(FIRST_AT_TWO, book.demand(FIRST_AT_TWO, 2));
        assertEquals(2003, book.contract(FIRST_AT_TWO).orElseThrow().expirySeason());
        assertTrue(book.expireContracts().isEmpty());
        MarketState next = book.nextSeason();
        assertEquals(2001, next.season());
        MarketBook following = MarketBook.open(next, CricketSport.SQUADS, MarketRules.SEASON_WEEKS);
        assertEquals(59, following.expireContracts().size());
        assertEquals(1, following.ownPlayers(2).size());
        assertThrows(IllegalStateException.class, () -> following.release(1));
    }

    @Test
    void aClubOverItsWageBudgetMayRenewForLessButNotForMore() {
        MarketWorld world = world();
        world.clubs.set(1, new MarketClub(2, CountyPyramid.FOUR, 0, 0, false));
        // Paid well over the going rate, so that he'd take a cut
        Contract dear = world.contracts.get(FIRST_AT_TWO - 1);
        world.contracts.set(FIRST_AT_TWO - 1, new Contract(FIRST_AT_TWO, 2, dear.annualWage() * 3,
                dear.expirySeason(), dear.fullTime()));
        MarketBook book = world.open(0);
        PersonalTerms asked = book.demand(FIRST_AT_TWO, 2);
        long current = book.contract(FIRST_AT_TWO).orElseThrow().annualWage();
        PersonalTerms more = new PersonalTerms(current * 2, asked.seasons(), asked.fullTime());
        assertThrows(IllegalStateException.class, () -> book.renew(FIRST_AT_TWO, more));
        long less = book.leastWage(FIRST_AT_TWO, 2, asked.seasons());
        assertTrue(less < current);
        book.renew(FIRST_AT_TWO, new PersonalTerms(less, asked.seasons(), asked.fullTime()));
        assertEquals(less, book.contract(FIRST_AT_TWO).orElseThrow().annualWage());
    }

    @Test
    void aClubCannotReleaseBelowTheMinimumOrItsLastKeeper() {
        MarketBook book = world().open(0);
        book.release(3);
        book.release(4);
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> book.release(5));
        assertTrue(refused.getMessage().contains("at least " + CricketSport.SQUADS.minimum() + " players"));
        MarketWorld world = world();
        world.signed(1, Role.BATTER, 70, 25);
        world.signed(1, Role.BATTER, 70, 25);
        MarketBook bigger = world.open(0);
        bigger.release(1);
        assertFalse(bigger.canSpare(1, 2));
    }

    @Test
    void severanceIsHalfTheWagesStillToCome() {
        long wage = PlayerValuation.averageWage(CountyPyramid.ONE);
        // In the off-season the whole of this year and next are still to come
        assertEquals(wage, world().open(0).severance(3));
        // By week 13 twelve weeks' wages have gone out
        assertEquals((wage - wage * 12 / 52 + wage) / 2, world().open(13).severance(3));
        // In a contract's last season only the rest of that year is owed
        MarketWorld last = world();
        last.season = 2001;
        assertEquals((wage - wage * 23 / 52) / 2, MarketBook.open(last.state(), CricketSport.SQUADS, 24).severance(3));
    }

    @Test
    void aReleasePaysTheSeverance() {
        MarketBook book = world().open(0);
        long cash = book.club(1).cash();
        long severance = book.severance(3);
        Deal deal = book.release(3);
        assertEquals(new Deal(DealType.RELEASE, 3, 1, 0, severance, 0), deal);
        assertEquals(cash - severance, book.club(1).cash());
    }

    @Test
    void aClubThatCannotAffordTheSeveranceCannotRelease() {
        MarketWorld world = world();
        world.clubs.set(0, new MarketClub(1, CountyPyramid.ONE, 100_000_000, 1, false));
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> world.open(0).release(3));
        assertTrue(refused.getMessage().contains("severance"), refused.getMessage());
        MarketBook book = world.open(0);
        Deal unpaid = book.releaseUnpaid(3);
        assertEquals(0, unpaid.fee());
        assertEquals(1, book.club(1).cash());
    }

    @Test
    void aClubKeepsEnoughHomePlayers() {
        MarketWorld world = new MarketWorld().club(1, CountyPyramid.ONE);
        for (int i = 1; i <= 20; i++) {
            world.players.add(MarketWorld.player(i, i == 1 ? Role.KEEPER : Role.BATTER, 70, 25, i > 9));
            world.contracts.add(new Contract(i, 1, 1000, 2000, true));
        }
        assertFalse(world.open(0).canSpare(1, 2));
        assertTrue(world.open(0).canSpare(1, 10));
    }

    @Test
    void aLoanedPlayerBelongsToTheBorrowerExceptAgainstTheirParent() {
        MarketWorld world = world();
        LeaguePlayer youngster = world.signed(2, Role.PACE, 40, 19);
        MarketBook book = world.open(0);
        long parentWages = book.wageBill(2);
        long borrowerWages = book.wageBill(3);
        PlayerLoan loan = new PlayerLoan(youngster.id(), 2, 3, 0, 24, 25, 500, true);
        assertEquals(Verdict.ACCEPT, book.respondToLoan(loan).verdict());
        book.loan(loan);
        assertEquals(21, book.roster(3).size());
        assertEquals(20, book.roster(2).size());
        assertEquals(parentWages - 10_000, book.wageBill(2));
        assertEquals(borrowerWages + 10_000, book.wageBill(3));
        assertTrue(book.eligible(3, 1).contains(youngster));
        assertFalse(book.eligible(3, 2).contains(youngster));
        assertTrue(book.transferBlock(new Bid(1, youngster.id(), 1)).isPresent());
        assertThrows(IllegalStateException.class, () -> book.release(youngster.id()));
        assertThrows(IllegalStateException.class, () -> book.recall(youngster.id()));

        MarketBook later = MarketBook.open(book.state(), CricketSport.SQUADS, 6);
        later.recall(youngster.id());
        assertEquals(20, later.roster(3).size());

        MarketBook over = MarketBook.open(new MarketState(2000, world.players, world.clubs, world.contracts,
                List.of(new PlayerLoan(youngster.id(), 2, 3, 0, 8, 25, 0, false))), CricketSport.SQUADS, 9);
        assertTrue(over.loanOf(youngster.id()).isEmpty());
        assertThrows(IllegalStateException.class, () -> over.recall(youngster.id()));
    }

    @Test
    void whatABookRemembersOfItsClubsFollowsEveryDeal() {
        MarketWorld world = world();
        LeaguePlayer free = world.freeAgent(Role.PACE, 55, 25);
        LeaguePlayer lent = world.signed(2, Role.PACE, 40, 19);
        LeaguePlayer youngster = world.signed(2, Role.BATTER, 40, 19);
        MarketBook book = MarketBook.open(new MarketState(world.season, world.players, world.clubs, world.contracts,
                List.of(new PlayerLoan(lent.id(), 2, 3, 0, 24, 25, 0, true))), CricketSport.SQUADS, 12);
        assertSameAsOpenedAfresh(book);

        book.transfer(new Bid(1, FIRST_AT_TWO, book.baseAskingPrice(FIRST_AT_TWO)), book.demand(FIRST_AT_TWO, 1));
        assertSameAsOpenedAfresh(book);
        book.signFreeAgent(free.id(), 2, book.demand(free.id(), 2));
        assertSameAsOpenedAfresh(book);
        book.release(3);
        assertSameAsOpenedAfresh(book);
        book.recall(lent.id());
        assertSameAsOpenedAfresh(book);
        book.loan(new PlayerLoan(youngster.id(), 2, 3, 12, 24, 25, 500, true));
        assertSameAsOpenedAfresh(book);
        book.expireContracts();
        assertSameAsOpenedAfresh(book);
    }

    @Test
    void aClubAsksMoreForItsBestAndLessForThoseItHardlyUses() {
        MarketWorld world = world();
        LeaguePlayer star = world.signed(1, Role.BATTER, 95, 25);
        LeaguePlayer fringe = world.signed(1, Role.BATTER, 30, 25);
        MarketBook book = world.open(0);

        assertEquals(PlayerValuation.roundToHundred(book.value(star.id()) * 1.5), book.baseAskingPrice(star.id()));
        assertEquals(PlayerValuation.roundToHundred(book.value(fringe.id()) * 0.85), book.baseAskingPrice(fringe.id()));
        assertEquals(0, book.baseAskingPrice(world.freeAgent(Role.PACE, 50, 25).id()));
    }

    /**
     * What a book that has been asked before says of each club, against one that has never been asked. Prices aren't
     * compared, because a book values players against the divisions as they stood when it was opened.
     */
    private static void assertSameAsOpenedAfresh(MarketBook book) {
        MarketBook afresh = MarketBook.open(book.state(), CricketSport.SQUADS, 12);
        for (int clubId = 1; clubId <= 3; clubId++) {
            assertEquals(afresh.ownPlayers(clubId), book.ownPlayers(clubId), "own players of " + clubId);
            assertEquals(afresh.roster(clubId), book.roster(clubId), "roster of " + clubId);
            assertEquals(afresh.wageBill(clubId), book.wageBill(clubId), "wage bill of " + clubId);
            assertEquals(afresh.hasRoom(clubId), book.hasRoom(clubId), "room at " + clubId);
            for (LeaguePlayer player : afresh.ownPlayers(clubId)) {
                assertEquals(afresh.canSpare(clubId, player.id()), book.canSpare(clubId, player.id()),
                        "sparing " + player.id());
            }
        }
    }

    @Test
    void loansAreRefusedOutsideTheRules() {
        MarketWorld world = world();
        List<LeaguePlayer> young = java.util.stream.IntStream.range(0, 6)
                .mapToObj(_ -> world.signed(2, Role.PACE, 40, 19)).toList();
        MarketBook book = world.open(0);
        int id = young.getFirst().id();
        assertTrue(book.loanBlock(new PlayerLoan(id, 1, 3, 0, 24, 0, 0, true)).isPresent());
        assertTrue(book.loanBlock(new PlayerLoan(id, 2, 3, 2, 24, 0, 0, true)).isPresent());
        assertTrue(book.loanBlock(new PlayerLoan(id, 2, 3, 0, 24, 0, Long.MAX_VALUE, true)).isPresent());
        assertTrue(world.open(5).loanBlock(new PlayerLoan(id, 2, 3, 5, 24, 0, 0, true)).isPresent());
        // Someone established won't be lent two divisions down
        assertTrue(book.loanBlock(new PlayerLoan(FIRST_AT_TWO, 2, 3, 0, 24, 0, 0, true)).isPresent());
        // Nor will a parent lend one of its best
        assertEquals(Verdict.REJECT,
                book.respondToLoan(new PlayerLoan(1, 1, 2, 0, 24, 0, 0, true)).verdict());
        assertEquals(Verdict.REJECT, book.respondToLoan(new PlayerLoan(id, 1, 2, 0, 24, 0, 0, true)).verdict());
        young.stream().limit(MarketRules.MAX_LOANS_IN)
                .forEach(p -> book.loan(new PlayerLoan(p.id(), 2, 3, 0, 24, 0, 0, true)));
        assertTrue(book.loanBlock(new PlayerLoan(young.get(4).id(), 2, 3, 0, 24, 0, 0, true)).isPresent());
        assertTrue(book.loanBlock(new PlayerLoan(id, 2, 3, 0, 24, 0, 0, true)).isPresent());
        assertThrows(IllegalArgumentException.class, () -> new PlayerLoan(1, 2, 2, 0, 24, 0, 0, true));
        assertThrows(IllegalArgumentException.class, () -> new PlayerLoan(1, 2, 3, 0, 24, 101, 0, true));
        assertThrows(IllegalArgumentException.class, () -> new PlayerLoan(1, 2, 3, 9, 8, 0, 0, true));
    }

    @Test
    void aPromotedClubIsShortOfFullTimeContracts() {
        MarketWorld world = new MarketWorld().club(1, CountyPyramid.FOUR).squad(1, 56);
        world.contracts.replaceAll(c -> new Contract(c.playerId(), 1, 8000, c.expirySeason(), false));
        MarketBook book = world.open(0);
        assertEquals(CricketSport.SQUADS.fullTimeMinimum(), book.fullTimeShortfall(1));
        ComputerMarket.professionalise(book, 1);
        assertEquals(0, book.fullTimeShortfall(1));
        assertEquals(0, new MarketWorld().club(2, CountyPyramid.NATIONAL_SOUTH).open(0).fullTimeShortfall(2));
    }

    @Test
    void rolesComeFromWhatAPlayerDoesBest() {
        assertEquals(Role.SPIN, Role.of(Cricketer.player(MarketWorld.player(1, Role.SPIN, 60, 25, false))));
        assertEquals(Role.BATTER, Role.of(Cricketer.player(MarketWorld.player(1, Role.BATTER, 60, 25, false))));
        assertEquals(Role.KEEPER, Role.of(Cricketer.player(MarketWorld.player(1, Role.KEEPER, 60, 25, false))));
    }

    @Test
    void aPlayerWillTakeALittleLessThanHeAsks() {
        MarketBook book = world().open(0);
        PersonalTerms asked = book.demand(FIRST_AT_TWO, 1);
        long least = book.leastWage(FIRST_AT_TWO, 1, asked.seasons());
        assertTrue(least < asked.annualWage() && least >= asked.annualWage() * 85 / 100, "" + least);
        assertEquals(Verdict.ACCEPT, book.respondToTerms(FIRST_AT_TWO, 1,
                new PersonalTerms(least, asked.seasons(), true)).verdict());
        TermsResponse counter = book.respondToTerms(FIRST_AT_TWO, 1,
                new PersonalTerms(least - 100, asked.seasons(), true));
        assertEquals(Verdict.COUNTER, counter.verdict());
        assertTrue(counter.terms().annualWage() >= least && counter.terms().annualWage() <= asked.annualWage());
    }

    @Test
    void theOldWantALongContractAndTheYoungDontWantToBeTiedDown() {
        MarketWorld world = world();
        LeaguePlayer veteran = world.freeAgent(Role.BATTER, 60, 32);
        LeaguePlayer youngster = world.freeAgent(Role.BATTER, 60, 21);
        MarketBook book = world.open(0);
        int preferred = book.demand(veteran.id(), 1).seasons();
        assertTrue(book.leastWage(veteran.id(), 1, preferred + 1) < book.leastWage(veteran.id(), 1, preferred - 1));
        preferred = book.demand(youngster.id(), 1).seasons();
        assertTrue(book.leastWage(youngster.id(), 1, preferred + 2) > book.leastWage(youngster.id(), 1, preferred));
        assertEquals(book.leastWage(youngster.id(), 1, preferred - 1),
                book.leastWage(youngster.id(), 1, preferred));
    }

    @Test
    void theBestDontAllAskTheSame() {
        List<Long> wages = java.util.stream.IntStream.range(1, 40).mapToObj(id -> PlayerValuation.wage(
                MarketWorld.player(id, Role.BATTER, 98, 27, false), CountyPyramid.ONE, 75)).toList();
        assertTrue(wages.stream().distinct().count() > 30, wages.toString());
        long most = PlayerValuation.averageWage(CountyPyramid.ONE) * 16 * 115 / 100;
        assertTrue(wages.stream().allMatch(w -> w > PlayerValuation.averageWage(CountyPyramid.ONE) * 2 && w < most),
                wages.toString());
        long before = 0;
        for (int ability = 60; ability <= 90; ability += 5) {
            long wage = PlayerValuation.wage(MarketWorld.player(1, Role.BATTER, ability, 27, false), CountyPyramid.ONE, 75);
            assertTrue(wage > before, "a better player asks more, at any level");
            before = wage;
        }
    }

    @Test
    void wagesRiseSteeplyOnlyForTheBest() {
        // A player's own idea of his worth is the same at any ability, so ratios of one player's wages show the curve
        java.util.function.IntToDoubleFunction wage = ability -> PlayerValuation.wage(
                MarketWorld.player(1, Role.BATTER, ability, 27, false), CountyPyramid.ONE, 70);
        // Ten points double an ordinary player's wage, as they always did...
        assertEquals(2, wage.applyAsDouble(70) / wage.applyAsDouble(60), 0.02);
        // ...but past that each point adds more, so that ten points at the top far more than double one
        assertTrue(wage.applyAsDouble(90) / wage.applyAsDouble(80) > 3.5);
        double previous = 0;
        for (int ability = 60; ability <= 90; ability++) {
            assertTrue(wage.applyAsDouble(ability) > previous, "a better player asks more, at any level");
            previous = wage.applyAsDouble(ability);
        }
    }

    @Test
    void aLowerDivisionsBestAsksNoMoreThanTheDivisionAbovePays() {
        MarketWorld world = new MarketWorld().club(1, CountyPyramid.ONE).club(2, CountyPyramid.TWO).club(3, CountyPyramid.THREE);
        LeaguePlayer ordinary = world.signed(3, Role.BATTER, 50, 27);
        LeaguePlayer star = world.freeAgent(Role.BATTER, 75, 27);
        MarketBook book = world.open(0);
        long first = book.goingRate(star.id(), 1).annualWage();
        long second = book.goingRate(star.id(), 2).annualWage();
        // Far above his division's typical player, the curve alone would have him ask more of it than of the top
        assertTrue(PlayerValuation.wage(star, CountyPyramid.THREE, book.typicalAbility(CountyPyramid.THREE)) > first);
        assertTrue(book.goingRate(star.id(), 3).annualWage() <= second);
        assertTrue(second <= first);
        // A player not good enough for the division above asks what his own division's going rate says
        assertEquals(PlayerValuation.wage(ordinary, CountyPyramid.THREE, book.typicalAbility(CountyPyramid.THREE)),
                book.goingRate(ordinary.id(), 3).annualWage());
    }

    @Test
    void aPlayerAsksAtLeastWhatHesPaidToMoveWithinHisDivisionButNotToDropOne() {
        MarketWorld world = new MarketWorld().club(1, CountyPyramid.ONE).club(2, CountyPyramid.ONE).club(3, CountyPyramid.TWO);
        LeaguePlayer player = world.signed(1, Role.BATTER, 70, 26);
        long going = world.open(0).goingRate(player.id(), 2).annualWage();
        world.contracts.set(0, new Contract(player.id(), 1, going * 2, world.season + 1, true));
        MarketBook book = world.open(0);
        assertEquals(going * 2, book.demand(player.id(), 2).annualWage());
        assertEquals(going, book.demand(player.id(), 1).annualWage(), "staying, he asks the going rate");
        assertEquals(book.goingRate(player.id(), 3), book.demand(player.id(), 3));
    }
}
