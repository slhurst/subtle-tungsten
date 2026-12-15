package org.merrihurst.subtletungsten.persistence;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.DecidedFixture;
import org.merrihurst.subtletungsten.league.career.Desk;
import org.merrihurst.subtletungsten.league.career.SavedFilter;
import org.merrihurst.subtletungsten.league.career.Scouting;
import org.merrihurst.subtletungsten.league.career.UserMarket;
import org.merrihurst.subtletungsten.league.career.Women;
import org.merrihurst.subtletungsten.league.market.Role;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.league.commerce.Commerce;
import org.merrihurst.subtletungsten.league.commerce.TicketService;
import org.merrihurst.subtletungsten.league.finance.BankLoan;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.SlotType;
import org.merrihurst.subtletungsten.league.finance.SponsorOffer;
import org.merrihurst.subtletungsten.league.finance.SponsorSlot;
import org.merrihurst.subtletungsten.league.finance.TicketPrices;
import org.merrihurst.subtletungsten.league.market.Bid;
import org.merrihurst.subtletungsten.league.squad.Selection;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.Outcome;
import org.merrihurst.subtletungsten.model.league.PlayerPerformance;
import org.merrihurst.subtletungsten.model.league.SideScore;
import org.merrihurst.subtletungsten.persistence.CareerStore.StoredSnapshot;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The parts of a career that were added after the first saves: they survive a round trip, and a save made without them
 * still loads.
 */
class CareerStateRoundTripTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    /**
     * Kent's career after its first season, which has honours with reviews, a CV and a club that has moved on, and the
     * user's desk, a bank loan and the commerce they would have set.
     */
    private static Career busy() {
        Career season = Worlds.afterFirstSeason();
        int club = season.userClub().orElseThrow();
        List<Integer> ids = season.market().players().stream().limit(11).map(p -> p.id()).toList();
        Desk desk = Desk.EMPTY.withPick(7, new Selection(ids, ids, ids.getFirst()))
                .withApproaches(List.of(new Bid(club + 1, ids.getFirst(), 12_300)))
                .withFilter(new SavedFilter("Young quicks", new UserMarket.Search("", Role.PACE, 23, true, 0, 60, 0,
                        UserMarket.Order.BOWLING, Scouting.Interest.KEEN, 40_000)))
                .withLowOffer(ids.getLast(), season.season(), 0);
        Map<Integer, ClubFinances> finances = new HashMap<>(season.money().finances());
        finances.put(club, finances.get(club).withLoans(List.of(
                new BankLoan(1, 1_000_000, 10_000, 40, 900_000), new BankLoan(2, 1_000_000, 10_000, 40, 900_000))));
        SponsorOffer offer = new SponsorOffer(new SponsorSlot(SlotType.STAND_NAME, "Pavilion End"), "Acme", 3,
                50_000, 5_000, 2_000, 10, true);
        Commerce commerce = new Commerce(Map.of(club, new TicketPrices(19, 25, 25)), List.of(
                new Commerce.OpenOffer(club, season.season(), 3, offer, true)), List.of(new Commerce.Declined(club, season.season(), offer.slot())),
                Map.of(9L, new Commerce.Crowd(800, 1_000, List.of(900, 700))));
        FixtureResult ahead = new FixtureResult(9, Outcome.HOME_WIN, new SideScore(200, 4, 120),
                new SideScore(150, 10, 120), List.of(new PlayerPerformance(1, 2, 1, 1, 50, 40, 50, 0, 0, 0, 0, 1, 0)),
                "Kent won by 50 runs", 1);
        return season.withSquads(season.squads().withDesk(desk).withUnsigned(Map.of(ids.getFirst(), 2)))
                .withMoney(season.money().withFinances(finances).withCommerce(commerce))
                .withDecided(List.of(new DecidedFixture(ahead, java.util.Set.of(1))));
    }

    @Test
    void aCareerSavedBeforeWomensSidesLoadsWithNoneAndItsPlayersAsMen() throws Exception {
        Career career = Worlds.founded();
        assertTrue(career.women().founded());
        StoredSnapshot saved = CareerMapper.encode(career);
        assertEquals(career.women(), CareerMapper.decode(saved).women(), "the women's sides are saved");
        ObjectNode root = (ObjectNode) JSON.readTree(inflate(saved.data()));
        root.remove("women");
        root.get("market").get("players").forEach(player -> ((ObjectNode) player).remove("category"));

        Career read = CareerMapper.decode(new StoredSnapshot(saved.season(), saved.week(), saved.seasonStart(), 6,
                deflate(JSON.writeValueAsString(root))));

        assertEquals(Women.NONE, read.women());
        assertEquals(career.market(), read.market());
        assertEquals(career.withWomen(Women.NONE), read.withId(career.id()));
    }

    @Test
    void aDeskFromBeforeFiltersWereSavedStillLoads() throws Exception {
        Career career = busy();
        StoredSnapshot saved = CareerMapper.encode(career);
        ObjectNode root = (ObjectNode) JSON.readTree(inflate(saved.data()));
        ((ObjectNode) root.get("squads").get("desk")).remove("filters");

        Career read = CareerMapper.decode(new StoredSnapshot(saved.season(), saved.week(), saved.seasonStart(),
                saved.formatVersion(), deflate(JSON.writeValueAsString(root))));

        assertTrue(read.squads().desk().filters().isEmpty());
        assertEquals(career.squads().desk().picks(), read.squads().desk().picks());
    }

    @Test
    void theNewerPartsOfACareerReadBackAsTheyWere() {
        Career career = busy();
        assertFalse(career.competition().honours().isEmpty(), "a season has been played");
        assertNotNull(career.competition().honours().getLast().review());
        assertFalse(career.management().seasons().isEmpty(), "and it's on the CV");
        assertEquals(career, CareerMapper.decode(CareerMapper.encode(career)));
    }

    private static String inflate(String data) throws Exception {
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(data)))) {
            return new String(gzip.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String deflate(String json) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(bytes)) {
            gzip.write(json.getBytes(StandardCharsets.UTF_8));
        }
        return Base64.getEncoder().encodeToString(bytes.toByteArray());
    }

    @Test
    void aSaveFromBeforeTheNewerPartsExistedStillLoads() throws Exception {
        Career career = busy();
        StoredSnapshot saved = CareerMapper.encode(career);
        ObjectNode root = (ObjectNode) JSON.readTree(inflate(saved.data()));
        ((ObjectNode) root.get("management")).remove(List.of("jobs", "seasons"));
        ((ObjectNode) root.get("squads")).remove(List.of("desk", "unsigned"));
        root.get("management").get("targets").forEach(t -> ((ObjectNode) t).remove("raisedIn"));
        root.remove("decided");
        ((ObjectNode) root.get("money")).remove("commerce");
        for (JsonNode deals : root.get("money").get("sponsorships").values()) {
            for (JsonNode deal : deals) {
                ((ObjectNode) deal).remove("signedIn");
            }
        }
        for (JsonNode honour : root.get("competition").get("honours")) {
            ((ObjectNode) honour).remove("review");
        }
        for (JsonNode finances : root.get("money").get("finances").values()) {
            for (JsonNode loan : finances.get("loans")) {
                ((ObjectNode) loan).remove("id");
            }
        }
        StoredSnapshot old = new StoredSnapshot(saved.season(), saved.week(), saved.seasonStart(), 1,
                deflate(JSON.writeValueAsString(root)));

        Career read = CareerMapper.decode(old);

        assertTrue(read.management().jobs().isEmpty());
        assertTrue(read.management().seasons().isEmpty());
        assertEquals(Desk.EMPTY, read.squads().desk());
        assertTrue(read.squads().unsigned().isEmpty());
        assertTrue(read.management().targets().stream().allMatch(t -> t.raisedIn() == 0));
        assertEquals(Commerce.NONE, read.money().commerce());
        assertTrue(read.money().sponsorships().values().stream().flatMap(List::stream)
                .allMatch(d -> d.signedIn() == null));
        assertTrue(read.decided().isEmpty());
        assertTrue(read.competition().honours().stream().allMatch(h -> h.review() == null));
        assertEquals(career.competition().honours().size(), read.competition().honours().size());
        List<BankLoan> loans = read.money().finances().get(career.userClub().orElseThrow()).loans();
        assertEquals(List.of(1, 2), loans.stream().map(BankLoan::id).toList(),
                "loans saved without ids are numbered when they're read");
        assertEquals(career.market(), read.market());
    }

    @Test
    void aReviewSavedBeforeRetirementsWereKeptReadsAsHavingNone() throws Exception {
        Career career = busy();
        StoredSnapshot saved = CareerMapper.encode(career);
        ObjectNode root = (ObjectNode) JSON.readTree(inflate(saved.data()));
        for (JsonNode honour : root.get("competition").get("honours")) {
            // The pre-history's seasons were never reviewed
            if (honour.get("review") instanceof ObjectNode review) {
                review.remove("retirements");
            }
        }

        Career read = CareerMapper.decode(new StoredSnapshot(saved.season(), saved.week(), saved.seasonStart(), 1,
                deflate(JSON.writeValueAsString(root))));

        assertTrue(read.competition().honours().getLast().review().retirements().isEmpty());
    }

    @Test
    void aSaveFromBeforeTicketPricesHadFormatsPricesEachFormat() throws Exception {
        Career career = busy();
        int club = career.userClub().orElseThrow();
        StoredSnapshot saved = CareerMapper.encode(career);
        ObjectNode root = (ObjectNode) JSON.readTree(inflate(saved.data()));
        ObjectNode money = (ObjectNode) root.get("money");
        ObjectNode prices = (ObjectNode) money.get("ticketPrices");
        for (String id : List.copyOf(prices.propertyNames())) {
            prices.put(id, prices.get(id).get("oneDay").asLong());
        }
        // The dearest a ticket could cost before, which is dearer than a four-day ticket may cost now
        long dearest = 3 * TicketPrices.usual(career.competition().divisions().get(club)).t20();
        ((ObjectNode) money.get("commerce")).set("chosenPrices",
                JSON.createObjectNode().put(String.valueOf(club), dearest));
        ObjectNode crowd = (ObjectNode) money.get("commerce").get("crowds").get("9");
        crowd.remove("days");
        StoredSnapshot old = new StoredSnapshot(saved.season(), saved.week(), saved.seasonStart(), 1,
                deflate(JSON.writeValueAsString(root)));

        Career read = CareerMapper.decode(old);

        TicketPrices chosen = read.money().commerce().chosenPrices().get(club);
        assertEquals(dearest, chosen.oneDay(), "the price the user chose stands");
        assertEquals(dearest, chosen.t20());
        assertTrue(chosen.fourDay() < dearest, "but no dearer than a four-day ticket may now be");
        assertEquals(chosen.fourDay(), TicketService.clamped(career, club, chosen).fourDay());
        int other = career.money().ticketPrices().keySet().stream().filter(id -> id != club).findFirst()
                .orElseThrow();
        long limitedOvers = career.money().ticketPrices().get(other).oneDay();
        assertEquals(new TicketPrices(Math.round(limitedOvers * 0.75), limitedOvers, limitedOvers),
                read.money().ticketPrices().get(other), "a club's rule charges less for four-day cricket");
        assertEquals(List.of(), read.money().commerce().crowds().get(9L).days());
    }

    @Test
    void loansThatHaveIdsKeepThemWhenAnotherNeedsOne() {
        ClubFinances finances = ClubFinances.opening(1, 10).withLoans(List.of(
                new BankLoan(7, 100, 10, 5, 90), new BankLoan(100, 10, 5, 90), new BankLoan(3, 100, 10, 5, 90)));
        assertEquals(List.of(7, 8, 3), finances.loans().stream().map(BankLoan::id).toList());
    }

    @Test
    void loansWithoutDistinctIdsAreNumbered() {
        ClubFinances finances = ClubFinances.opening(1, 10).withLoans(List.of(
                new BankLoan(100, 10, 5, 90), new BankLoan(100, 10, 5, 90), BankLoan.of(500, 2)));
        assertEquals(List.of(1, 2, 3), finances.loans().stream().map(BankLoan::id).toList());
        assertEquals(4, finances.nextLoanId());
    }

    @Test
    void aDeskSavedBeforePlayersRememberedOffersStillLoads() throws Exception {
        Career career = busy();
        StoredSnapshot saved = CareerMapper.encode(career);
        ObjectNode root = (ObjectNode) JSON.readTree(inflate(saved.data()));
        ((ObjectNode) root.get("squads").get("desk")).remove("haggles");
        Career read = CareerMapper.decode(new StoredSnapshot(saved.season(), saved.week(), saved.seasonStart(),
                saved.formatVersion(), deflate(JSON.writeValueAsString(root))));
        assertTrue(read.squads().desk().haggles().isEmpty());
        assertEquals(career.squads().desk().picks(), read.squads().desk().picks());
    }
}
