package org.merrihurst.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.board.SeasonTargets;
import org.merrihurst.career.finance.LedgerCategory;
import org.merrihurst.career.market.Bid;
import org.merrihurst.career.market.MarketBook;
import org.merrihurst.career.market.PersonalTerms;
import org.merrihurst.career.market.PlayerLoan;
import org.merrihurst.career.market.TransferWindow;
import org.merrihurst.career.market.Verdict;
import org.merrihurst.career.model.Contract;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketSport;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.cricket.Role;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.*;

class UserMarketTest {

    private static final UserMarket MARKET = new UserMarket(Worlds.CLUBS, CricketSport.SPORT);
    private static final int KENT = 18;

    private final Career career = withWageRoom(Worlds.founded());

    /**
     * Clubs start at or over their board's wage budget, so nobody could add to their wage bill, which isn't what these
     * tests are about.
     */
    private static Career withWageRoom(Career founded) {
        List<org.merrihurst.career.board.SeasonTargets> targets = founded.management().targets().stream()
                .map(t -> new org.merrihurst.career.board.SeasonTargets(
                        t.clubId(), t.targetFinish(), t.cupRound(), 100_000_000)).toList();
        return founded.withManagement(
                org.merrihurst.career.board.JobMarket.withTargets(founded.management(), targets));
    }

    private Contract contractOf(Career c, int playerId) {
        return c.market().contracts().stream().filter(k -> k.playerId() == playerId).findFirst().orElseThrow();
    }

    private static LeaguePlayer player(Career c, int id) {
        return c.market().players().stream().filter(p -> p.id() == id).findFirst().orElseThrow();
    }

    /**
     * A player of one of the computer's clubs in the division, whom the user's club can have.
     */
    private UserMarket.Listing target(Division division) {
        MarketBook book = MarketBook.open(Treasury.sync(career), CricketSport.SQUADS, career.week());
        return MARKET.search(career, new UserMarket.Search("", null, 0, false), 1_000).stream()
                .filter(l -> l.contract() != null && l.barred().isEmpty()
                        && career.competition().divisions().get(l.clubId()) == division
                        && book.transferBlock(new Bid(KENT, l.player().id(), l.asking())).isEmpty())
                .min(Comparator.comparingLong(UserMarket.Listing::asking)).orElseThrow();
    }

    @Test
    void theWindowIsOpenInThePreSeason() {
        assertEquals(Optional.of(TransferWindow.PRE_SEASON), UserMarket.window(career));
        assertTrue(UserMarket.window(career.at(career.season(), 5)).isEmpty());
        assertEquals(Optional.of(TransferWindow.MID_SEASON), UserMarket.window(career.at(career.season(), 12)));
    }

    @Test
    void aSearchFindsPlayersByNameRoleAndAge() {
        List<UserMarket.Listing> all = MARKET.search(career, new UserMarket.Search(null, null, 0, false));
        assertEquals(UserMarket.MOST_LISTED, all.size());
        assertTrue(all.stream().noneMatch(l -> l.contract() != null && l.contract().clubId() == KENT),
                "your own players aren't for sale");
        assertTrue(all.get(0).ability() >= all.get(1).ability(), "the best first");
        String name = all.get(5).player().name();
        assertTrue(MARKET.search(career, new UserMarket.Search(name.substring(1, 5).toUpperCase(), null, 0, false))
                .stream().anyMatch(l -> l.player().name().equals(name)));
        assertTrue(MARKET.search(career, new UserMarket.Search(null, "KEEPER", 25, false)).stream()
                .allMatch(l -> l.role().equals(Role.KEEPER.part()) && l.player().age() <= 25));
        List<UserMarket.Listing> free = MARKET.search(career, new UserMarket.Search(null, null, 0, true));
        assertTrue(free.stream().allMatch(l -> l.contract() == null && l.club() == null && l.asking() == 0));
        assertEquals(KENT, MARKET.means(career) == null ? 0 : KENT);
    }

    @Test
    void aSearchFindsPlayersByTheirAbilitiesInTheOrderAsked() {
        List<UserMarket.Listing> batters = MARKET.search(career, new UserMarket.Search(null, null, 0, false,
                minimums(70, 0, 0),
                "BATTING", null));
        assertFalse(batters.isEmpty());
        assertTrue(batters.stream().allMatch(l -> Cricketer.player(l.player()).battingAttributes().overallRating() >= 70));
        for (int i = 1; i < batters.size(); i++) {
            assertTrue(Cricketer.player(batters.get(i - 1).player()).battingAttributes().overallRating()
                    >= Cricketer.player(batters.get(i).player()).battingAttributes().overallRating(), "the best batter first");
        }
        assertTrue(MARKET.search(career, new UserMarket.Search(null, null, 0, false,
                minimums(0, 60, 0), null, null)).stream()
                .allMatch(l -> Cricketer.player(l.player()).bowlingAttributes().overallRating() >= 60));
        List<UserMarket.Listing> keepers = MARKET.search(career, new UserMarket.Search(null, null, 0, false,
                minimums(0, 0, 1),
                "KEEPING", null));
        assertFalse(keepers.isEmpty());
        assertTrue(keepers.stream().allMatch(l -> Cricketer.player(l.player()).wicketkeeper()),
                "only a keeper's keeping counts");
        List<UserMarket.Listing> young = MARKET.search(career, new UserMarket.Search(null, null, 0, false,
                minimums(0, 0, 0),
                "AGE", null));
        assertTrue(young.getFirst().player().age() <= young.getLast().player().age(), "the youngest first");
        List<UserMarket.Listing> promising = MARKET.search(career, new UserMarket.Search(null, null, 0, false,
                minimums(0, 0, 0), "POTENTIAL", null));
        assertTrue(promising.getFirst().player().potential() >= promising.getLast().player().potential());
        assertEquals("ABILITY", new UserMarket.Search(null, null, 0, false,
                minimums(0, 0, 0), null, null).order());
    }

    @Test
    void aSearchCanBePutInOrderOfTheFinerRatings() {
        for (String order : List.of("COMPOSURE", "STAMINA",
                "DEATH", "CLOSE_CATCHING", "THROWING")) {
            assertTrue(MARKET.finer(order));
            List<UserMarket.Listing> found = MARKET.search(career, new UserMarket.Search(null, null, 0, false,
                minimums(0, 0, 0),
                    order, null));
            assertFalse(found.isEmpty());
            for (int i = 1; i < found.size(); i++) {
                assertTrue(MARKET.rank(order, found.get(i - 1).player()) >= MARKET.rank(order, found.get(i).player()),
                        order + ", the best first");
            }
        }
        Player player = Players.named("Specialist").batting(60).bowling(60).composure(75).stamina(40).death(80).build()
                .withFielding(new FieldingAttributes(60, 0, 60, 85, 30));
        LeaguePlayer specialist = new LeaguePlayer(1, new Cricketer(player), 25, "England", false, 70);
        assertEquals(75, MARKET.rank("COMPOSURE", specialist));
        assertEquals(40, MARKET.rank("STAMINA", specialist));
        assertEquals(80, MARKET.rank("DEATH", specialist));
        assertEquals(85, MARKET.rank("CLOSE_CATCHING", specialist));
        assertEquals(30, MARKET.rank("THROWING", specialist));
        assertFalse(MARKET.finer("BATTING"));
        assertFalse(MARKET.search(career, new UserMarket.Search(null, null, 0, false, Map.of(), "NO_SUCH_RATING", null))
                .isEmpty(), "a search in an order the sport no longer has falls back to ability");
        assertEquals(-1, MARKET.rank("KEEPING", specialist), "a rating that means nothing for them puts them last");
    }

    @Test
    void aSearchCanBeLimitedByTheWageAPlayerAsks() {
        List<UserMarket.Listing> all = MARKET.search(career, new UserMarket.Search(null, null, 0, false), 1_000);
        long most = all.stream().mapToLong(UserMarket.Listing::wage).sorted().skip(all.size() / 2).findFirst()
                .orElseThrow();
        List<UserMarket.Listing> affordable = MARKET.search(career, new UserMarket.Search(null, null, 0, false,
                minimums(0, 0, 0), null, null, most));
        assertFalse(affordable.isEmpty());
        assertTrue(affordable.stream().allMatch(l -> l.wage() <= most));
        assertTrue(affordable.stream().anyMatch(l -> l.wage() == most) || affordable.size() == UserMarket.MOST_LISTED,
                "a wage at the limit is within it");
        assertTrue(MARKET.search(career, new UserMarket.Search(null, null, 0, false,
                minimums(0, 0, 0), null, null, 1))
                .isEmpty());
    }

    @Test
    void aSearchFindsPlayersByTheSportsTraits() {
        List<UserMarket.Listing> spinners = MARKET.search(career, new UserMarket.Search(null, null, 0, false,
                Map.of(), null, null, 0, Map.of("BOWLS", "SPIN")), 1_000);
        assertFalse(spinners.isEmpty());
        assertTrue(spinners.stream().allMatch(l -> Cricketer.player(l.player()).bowlingAttributes().style().isSpin()));
        assertTrue(spinners.stream().map(l -> Role.of(Cricketer.player(l.player())))
                .noneMatch(r -> r == Role.BATTER || r == Role.KEEPER), "a batter who'd rarely bowl isn't a spinner");
        List<UserMarket.Listing> leftHanded = MARKET.search(career, new UserMarket.Search(null, null, 0, false,
                Map.of(), null, null, 0, Map.of("BOWLS", "SPIN", "BATS", "LEFT")), 1_000);
        assertTrue(leftHanded.size() < spinners.size() && spinners.containsAll(leftHanded),
                "a search asking two traits finds those of both");
        assertEquals(MARKET.search(career, new UserMarket.Search(null, null, 0, false), 1_000).size(),
                MARKET.search(career, new UserMarket.Search(null, null, 0, false, Map.of(), null, null, 0,
                        Map.of("NO_SUCH_TRAIT", "ANY")), 1_000).size(),
                "a trait the sport no longer has, kept in an old saved search, asks nothing");
        assertEquals(spinners.size(), MARKET.search(career, new UserMarket.Search(null, null, 0, false, Map.of(),
                        null, null, 0, Map.of("BOWLS", "SPIN", "BATS", "NO_SUCH_KIND")), 1_000).size(),
                "nor does a kind the trait no longer offers");
        List<UserMarket.Listing> attacking = MARKET.search(career, new UserMarket.Search(null, null, 0, false,
                Map.of(), null, null, 0, Map.of("BATTING", "ATTACKING")), 1_000);
        assertFalse(attacking.isEmpty());
        assertTrue(attacking.stream().map(l -> Cricketer.player(l.player()).battingAttributes())
                .allMatch(b -> b.aggressiveAbility() - b.defensiveAbility() >= 5));
    }

    @Test
    void aSearchFindsPlayersByHowInterestedTheScoutsThinkThemInJoining() {
        List<UserMarket.Listing> keen = MARKET.search(career, new UserMarket.Search(null, null, 0, false,
                minimums(0, 0, 0),
                null, Scouting.Interest.KEEN), 1_000);
        assertFalse(keen.isEmpty());
        assertTrue(keen.stream().allMatch(l -> l.interest() == Scouting.Interest.KEEN));
        List<UserMarket.Listing> listening = MARKET.search(career, new UserMarket.Search(null, null, 0, false,
                minimums(0, 0, 0), null, Scouting.Interest.MIGHT_LISTEN), 1_000);
        assertTrue(listening.stream().noneMatch(l -> l.interest() == Scouting.Interest.UNLIKELY));
        assertTrue(listening.size() >= keen.size());
        assertTrue(MARKET.search(career, new UserMarket.Search(null, null, 0, false,
                minimums(0, 0, 0), null,
                Scouting.Interest.UNLIKELY), 1_000).size() >= listening.size(), "unlikely or keener is anyone");
    }

    @Test
    void aLowBidIsRejectedAndAnAdequateOneAccepted() {
        UserMarket.Listing wanted = target(CountyPyramid.THREE);
        PersonalTerms terms = MARKET.demand(career, wanted.player().id());
        UserMarket.Outcome low = MARKET.offer(career, wanted.player().id(), wanted.asking() / 2, terms);
        assertFalse(low.done());
        assertEquals(Verdict.REJECT, low.verdict());
        assertSame(career, low.career());

        UserMarket.Outcome offered = MARKET.offer(career, wanted.player().id(), wanted.asking(), terms);
        assertTrue(offered.done(), offered.message());
        Career bought = offered.career();
        assertEquals(KENT, contractOf(bought, wanted.player().id()).clubId());
        assertEquals(terms.annualWage(), contractOf(bought, wanted.player().id()).annualWage());
        assertTrue(bought.news().getFirst().text().contains("has joined you"), bought.news().getFirst().text());
        assertEquals(java.util.Set.of(wanted.player().id()), bought.squads().dressingRoom().signings().keySet(),
                "the dressing room remembers the wage they agreed to");
        long before = career.money().finances().get(KENT).balance();
        assertEquals(before - wanted.asking(), bought.money().finances().get(KENT).balance());
        assertTrue(bought.money().finances().get(KENT).ledger().entries().stream()
                .anyMatch(e -> e.category() == LedgerCategory.TRANSFER_FEE_OUT));
        assertTrue(bought.money().finances().get(wanted.clubId()).ledger().entries().stream()
                .anyMatch(e -> e.category() == LedgerCategory.TRANSFER_FEE_IN));
    }

    @Test
    void aCounterOfferNamesWhatTheyWant() {
        UserMarket.Listing wanted = target(CountyPyramid.THREE);
        PersonalTerms terms = MARKET.demand(career, wanted.player().id());
        long bid = Math.round(wanted.asking() * 0.8 / 100) * 100;
        UserMarket.Outcome countered = MARKET.offer(career, wanted.player().id(), bid, terms);
        assertFalse(countered.done());
        assertEquals(Verdict.COUNTER, countered.verdict());
        assertEquals(wanted.asking(), countered.counterFee());
        assertTrue(MARKET.offer(career, wanted.player().id(), countered.counterFee(), terms).done());
    }

    @Test
    void aPlayerWantsHisWage() {
        UserMarket.Listing wanted = target(CountyPyramid.THREE);
        PersonalTerms asked = MARKET.demand(career, wanted.player().id());
        UserMarket.Outcome low = MARKET.offer(career, wanted.player().id(), wanted.asking(),
                new PersonalTerms(asked.annualWage() * 4 / 5, asked.seasons(), asked.fullTime()));
        assertEquals(Verdict.COUNTER, low.verdict());
        assertTrue(low.counterTerms().annualWage() <= asked.annualWage());
        assertTrue(low.counterTerms().annualWage() > asked.annualWage() * 4 / 5);
        assertNull(low.counterFee());
        assertTrue(MARKET.offer(low.career(), wanted.player().id(), wanted.asking(), low.counterTerms()).done(),
                "what they come back with, they'll sign");
        UserMarket.Outcome insulting = MARKET.offer(career, wanted.player().id(), wanted.asking(),
                new PersonalTerms(asked.annualWage() / 3, asked.seasons(), asked.fullTime()));
        assertEquals(Verdict.REJECT, insulting.verdict());
        assertFalse(MARKET.offer(career, wanted.player().id(), wanted.asking(),
                new PersonalTerms(asked.annualWage(), 9, asked.fullTime())).done(), "nine seasons is too long");
    }

    @Test
    void nobodyIsBoughtWhenTheWindowIsShut() {
        Career shut = career.at(career.season(), 5);
        UserMarket.Listing wanted = target(CountyPyramid.THREE);
        UserMarket.Outcome offered = MARKET.offer(shut, wanted.player().id(), wanted.asking() * 2,
                MARKET.demand(shut, wanted.player().id()));
        assertFalse(offered.done());
        assertTrue(offered.message().contains("window"), offered.message());
    }

    @Test
    void aFreeAgentCanBeSignedAtAnyTime() {
        Career midweek = career.at(career.season(), 5);
        UserMarket.Listing free = MARKET.search(midweek, new UserMarket.Search(null, null, 0, true)).stream()
                .filter(l -> l.barred().isEmpty()).findFirst().orElseThrow();
        PersonalTerms terms = MARKET.demand(midweek, free.player().id());
        UserMarket.Outcome signed = MARKET.offer(midweek, free.player().id(), 0, terms);
        assertTrue(signed.done(), signed.message());
        assertEquals(KENT, contractOf(signed.career(), free.player().id()).clubId());
        assertTrue(signed.career().news().getFirst().text().contains("free agent"));
        assertEquals(midweek.season(), signed.career().squads().dressingRoom().signings()
                .get(free.player().id()).season(), "the dressing room remembers the wage they agreed to");
    }

    @Test
    void aPlayerCanBeRenewedAndReleased() {
        List<Contract> own = career.market().contracts().stream().filter(c -> c.clubId() == KENT).toList();
        int id = own.getFirst().playerId();
        PersonalTerms asked = MARKET.demand(career, id);
        UserMarket.Outcome renewed = MARKET.renew(career, id, asked);
        assertTrue(renewed.done(), renewed.message());
        Contract contract = contractOf(renewed.career(), id);
        assertEquals(asked.annualWage(), contract.annualWage());
        assertEquals(career.season() + asked.seasons() - 1, contract.expirySeason());
        assertTrue(renewed.career().news().getFirst().text().contains("new contract"));
        assertFalse(MARKET.renew(career, id, new PersonalTerms(1, 1, asked.fullTime())).done());
        assertFalse(MARKET.renew(career, target(CountyPyramid.THREE).player().id(), asked).done(), "not yours");

        long severance = MARKET.severance(career, id);
        assertTrue(severance > 0);
        UserMarket.Outcome released = MARKET.release(career, id);
        assertTrue(released.done(), released.message());
        assertTrue(released.career().market().contracts().stream().noneMatch(c -> c.playerId() == id));
        assertTrue(released.career().news().getFirst().text().contains("released, with"),
                released.career().news().getFirst().text());
        long before = career.money().finances().get(KENT).balance();
        assertEquals(before - severance, released.career().money().finances().get(KENT).balance());
        assertTrue(released.career().money().finances().get(KENT).ledger().entries().stream()
                .anyMatch(e -> e.category() == LedgerCategory.SEVERANCE && e.amount() == -severance));
        assertFalse(MARKET.release(career, target(CountyPyramid.THREE).player().id()).done());
        assertThrows(IllegalArgumentException.class,
                () -> MARKET.severance(career, target(CountyPyramid.THREE).player().id()));
    }

    @Test
    void aRosterCannotBeReleasedBelowTheMinimum() {
        Career current = career;
        int released = 0;
        while (released < 20) {
            int id = current.market().contracts().stream().filter(c -> c.clubId() == KENT).findFirst().orElseThrow()
                    .playerId();
            UserMarket.Outcome outcome = MARKET.release(current, id);
            if (!outcome.done()) {
                assertTrue(outcome.message().contains("spare"), outcome.message());
                return;
            }
            current = outcome.career();
            released++;
        }
        fail("the club released twenty players");
    }

    @Test
    void aPlayerCanBeBorrowedAndRecalledByHisClub() {
        // A club lends those it doesn't need: the youngsters at the bottom of the big squads
        List<UserMarket.Listing> candidates = MARKET.search(career, new UserMarket.Search("", null, 23, false), 1_000)
                .reversed();
        UserMarket.Outcome asked = null;
        for (UserMarket.Listing candidate : candidates) {
            if (candidate.contract() == null) {
                continue;
            }
            UserMarket.Outcome tried = MARKET.borrow(career, candidate.player().id(), 100, 0, 24, true);
            if (tried.done()) {
                asked = tried;
                break;
            }
            assertFalse(tried.message().isBlank());
        }
        assertNotNull(asked, "somebody lends a youngster");
        assertEquals(1, MARKET.loans(asked.career()).size());
        assertTrue(asked.career().news().getFirst().text().contains("on loan"));
        assertFalse(MARKET.borrow(career, career.market().contracts().stream().filter(c -> c.clubId() == KENT)
                .findFirst().orElseThrow().playerId(), 100, 0, 24, true).done(), "he's yours");
    }

    @Test
    void aPlayerCanBeLentOutAndRecalled() {
        int me = KENT;
        // Lend the youngest, who is least needed, to a club that has room and the money
        int youngster = career.market().contracts().stream().filter(c -> c.clubId() == me)
                .map(c -> player(career, c.playerId())).min(Comparator.comparingInt(LeaguePlayer::age)
                        .thenComparingInt(LeaguePlayer::id)).orElseThrow().id();
        MarketBook book = MarketBook.open(Treasury.sync(career), CricketSport.SQUADS, career.week());
        int borrower = career.competition().divisions().keySet().stream().sorted()
                .filter(club -> club != me && book.loanBlock(new PlayerLoan(youngster, me, club, 0, 24, 100, 0, true))
                        .isEmpty()).findFirst().orElseThrow();
        UserMarket.Outcome lent = MARKET.lendOut(career, youngster, borrower, 100, 0, 24, true);
        assertTrue(lent.done(), lent.message());
        List<PlayerLoan> loans = MARKET.loans(lent.career());
        assertEquals(1, loans.size());
        assertEquals(me, loans.getFirst().parentClubId());
        assertTrue(lent.career().news().getFirst().text().contains("on loan"));
        assertFalse(MARKET.lendOut(lent.career(), youngster, borrower, 100, 0, 24, true).done(), "already out");
        assertFalse(MARKET.lendOut(career, youngster, me, 100, 0, 24, true).done(), "not to yourself");
        // Recalling has to wait a week
        assertFalse(MARKET.recall(lent.career(), youngster).done());
        Career later = lent.career().at(lent.career().season(), 12);
        UserMarket.Outcome recalled = MARKET.recall(later, youngster);
        assertTrue(recalled.done(), recalled.message());
        assertEquals(0, MARKET.loans(recalled.career()).size());
        assertFalse(MARKET.recall(career, youngster).done(), "not on loan");
    }

    // Bids for the user's players

    private Career bidFor(int playerId, int buyer, long fee) {
        return career.withSquads(career.squads().withDesk(
                career.squads().desk().withApproaches(List.of(new Bid(buyer, playerId, fee)))));
    }

    private int richClub() {
        return career.competition().divisions().entrySet().stream()
                .filter(e -> e.getValue() == CountyPyramid.ONE && e.getKey() != KENT).map(java.util.Map.Entry::getKey)
                .findFirst().orElseThrow();
    }

    private int someonesWorth() {
        return career.market().contracts().stream().filter(c -> c.clubId() == KENT)
                .map(c -> player(career, c.playerId())).min(Comparator.comparingInt(LeaguePlayer::age)
                        .thenComparingInt(LeaguePlayer::id)).orElseThrow().id();
    }

    @Test
    void aBidForYourPlayerCanBeAccepted() {
        int id = someonesWorth();
        int buyer = richClub();
        Career bidding = bidFor(id, buyer, 20_000);
        assertEquals(1, MARKET.bids(bidding).size());
        UserMarket.Outcome accepted = MARKET.accept(bidding, id);
        if (!accepted.done()) {
            // The buyer's budget or the roster can be the reason; either way nothing has changed
            assertFalse(accepted.message().isBlank());
            return;
        }
        assertEquals(buyer, contractOf(accepted.career(), id).clubId());
        assertTrue(accepted.career().squads().desk().approaches().isEmpty());
        assertEquals(career.money().finances().get(KENT).balance() + 20_000,
                accepted.career().money().finances().get(KENT).balance());
        assertTrue(accepted.career().news().getFirst().text().contains("has left you"));
    }

    @Test
    void aBidForYourPlayerCanBeTurnedDown() {
        int id = someonesWorth();
        Career bidding = bidFor(id, richClub(), 20_000);
        UserMarket.Outcome declined = MARKET.decline(bidding, id);
        assertTrue(declined.done());
        assertTrue(declined.career().squads().desk().approaches().isEmpty());
        assertEquals(KENT, contractOf(declined.career(), id).clubId());
        assertTrue(declined.career().news().getFirst().text().contains("turned down"));
        assertThrows(IllegalArgumentException.class, () -> MARKET.decline(declined.career(), id));
    }

    @Test
    void askingForTooMuchSendsTheBidderAway() {
        int id = someonesWorth();
        Career bidding = bidFor(id, richClub(), 20_000);
        UserMarket.Outcome greedy = MARKET.counter(bidding, id, 100_000);
        assertTrue(greedy.done());
        assertEquals(Verdict.REJECT, greedy.verdict());
        assertTrue(greedy.career().squads().desk().approaches().isEmpty());
        assertEquals(KENT, contractOf(greedy.career(), id).clubId());
        assertTrue(greedy.career().news().getFirst().text().contains("walked away"));
    }

    @Test
    void aModestCounterIsPaid() {
        int id = someonesWorth();
        int buyer = richClub();
        Career bidding = bidFor(id, buyer, 20_000);
        UserMarket.Outcome modest = MARKET.counter(bidding, id, 24_000);
        if (modest.done() && modest.verdict() == Verdict.ACCEPT) {
            assertEquals(career.money().finances().get(KENT).balance() + 24_000,
                    modest.career().money().finances().get(KENT).balance());
            assertEquals(buyer, contractOf(modest.career(), id).clubId());
        }
        // Asking less than they bid is taking the bid
        UserMarket.Outcome under = MARKET.counter(bidding, id, 1_000);
        assertEquals(MARKET.accept(bidding, id).done(), under.done());
    }

    @Test
    void aUserCannotDoBusinessWithoutAClub() {
        Career unemployed = Worlds.ENGINE.resign(career);
        assertEquals(OptionalInt.empty(), unemployed.userClub());
        assertThrows(IllegalStateException.class, () -> MARKET.means(unemployed));
        assertEquals(0, UserMarket.expiring(unemployed));
    }

    @Test
    void aPlayerPushedTooOftenStopsHaggling() {
        UserMarket.Listing wanted = target(CountyPyramid.THREE);
        int id = wanted.player().id();
        PersonalTerms asked = MARKET.demand(career, id);
        PersonalTerms cheap = new PersonalTerms(asked.annualWage() * 4 / 5, asked.seasons(), asked.fullTime());
        PersonalTerms insult = new PersonalTerms(1, asked.seasons(), asked.fullTime());
        Career pushed = career;
        UserMarket.Outcome last = null;
        for (int i = 0; i < UserMarket.PATIENCE; i++) {
            last = MARKET.offer(pushed, id, wanted.asking(), i == 0 ? insult : cheap);
            assertFalse(last.done());
            pushed = last.career();
        }
        assertEquals(asked.annualWage(), last.counterTerms().annualWage());
        assertTrue(last.message().contains("haggling"), last.message());

        long least = MarketBook.open(Treasury.sync(career), CricketSport.SQUADS, career.week()).leastWage(id, KENT, asked.seasons());
        assertTrue(least < asked.annualWage(), "there was something to be had");
        PersonalTerms enough = new PersonalTerms(least, asked.seasons(), asked.fullTime());
        UserMarket.Outcome refused = MARKET.offer(pushed, id, wanted.asking(), enough);
        assertFalse(refused.done(), "it isn't any more");
        assertSame(pushed, refused.career(), "and there's nothing more to remember");
        assertEquals(asked.annualWage(), refused.counterTerms().annualWage());
        assertTrue(MARKET.offer(career, id, wanted.asking(), enough).done(), "as it was before they were pushed");
        assertTrue(MARKET.offer(pushed, id, wanted.asking(), asked).done(), "all they ask still does it");
        assertTrue(MARKET.offer(pushed.at(pushed.season(), 12), id, wanted.asking(),
                new PersonalTerms(MARKET.demand(pushed.at(pushed.season(), 12), id).annualWage(), asked.seasons(),
                        asked.fullTime())).done());
        assertEquals(0, pushed.squads().desk().lowOffers(id, pushed.season(), 12), "another week, another mood");
    }

    @Test
    void aBoardCanBeAskedForABiggerWageBudgetOnceEachHalfOfTheSeason() {
        Career founded = Worlds.founded();
        SeasonTargets before = founded.management().targetsFor(KENT).orElseThrow();
        UserMarket.Outcome raised = MARKET.askForWages(founded);
        assertTrue(raised.done(), raised.message());
        SeasonTargets after = raised.career().management().targetsFor(KENT).orElseThrow();
        assertTrue(after.wageBudget() > before.wageBudget());
        assertEquals(after.wageBudget() - MarketBook.open(Treasury.sync(raised.career()), CricketSport.SQUADS, 0).wageBill(KENT),
                MARKET.means(raised.career()).wageRoom(), "the market knows of it");
        assertTrue(raised.career().news().getFirst().text().contains("wage budget"));
        UserMarket.Outcome again = MARKET.askForWages(raised.career());
        assertFalse(again.done());
        assertSame(raised.career(), again.career());
        assertTrue(MARKET.askForWages(raised.career().at(raised.career().season(), 12)).done());
    }

    /**
     * @return a search's lowest figures of cricket's batting, bowling and keeping, those above 0 only
     */
    private static Map<String, Integer> minimums(int batting, int bowling, int keeping) {
        Map<String, Integer> minimums = new HashMap<>();
        if (batting > 0) {
            minimums.put("BATTING", batting);
        }
        if (bowling > 0) {
            minimums.put("BOWLING", bowling);
        }
        if (keeping > 0) {
            minimums.put("KEEPING", keeping);
        }
        return minimums;
    }
}
