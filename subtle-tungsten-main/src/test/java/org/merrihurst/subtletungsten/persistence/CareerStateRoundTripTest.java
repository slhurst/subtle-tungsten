package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.CricketFigures;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.Career;
import org.merrihurst.career.DecidedFixture;
import org.merrihurst.career.Desk;
import org.merrihurst.career.SavedFilter;
import org.merrihurst.career.Scouting;
import org.merrihurst.career.UserMarket;
import org.merrihurst.career.Worlds;
import org.merrihurst.career.commerce.Commerce;
import org.merrihurst.subtletungsten.league.cricket.Role;
import org.merrihurst.career.finance.BankLoan;
import org.merrihurst.career.finance.ClubFinances;
import org.merrihurst.career.finance.SlotType;
import org.merrihurst.career.finance.SponsorOffer;
import org.merrihurst.career.finance.SponsorSlot;
import org.merrihurst.career.finance.TicketPrices;
import org.merrihurst.career.market.Bid;
import org.merrihurst.career.squad.Selection;
import org.merrihurst.career.versus.Outcome;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.subtletungsten.league.cricket.SideScore;
import org.merrihurst.career.store.CareerStore.StoredSnapshot;
import tools.jackson.databind.json.JsonMapper;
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
                .withFilter(new SavedFilter("Young quicks", new UserMarket.Search("", "PACE", 23, true,
                        Map.of("BOWLING", 60), "BOWLING", Scouting.Interest.KEEN, 40_000, Map.of("BOWLS", "FAST"))))
                .withLowOffer(ids.getLast(), season.season(), 0);
        Map<Integer, ClubFinances> finances = new HashMap<>(season.money().finances());
        finances.put(club, finances.get(club).withLoans(List.of(
                new BankLoan(1, 1_000_000, 10_000, 40, 900_000), new BankLoan(2, 1_000_000, 10_000, 40, 900_000))));
        SponsorOffer offer = new SponsorOffer(new SponsorSlot(SlotType.STAND_NAME, "Pavilion End"), "Acme", 3,
                50_000, 5_000, 2_000, 10, true);
        Commerce commerce = new Commerce(Map.of(club, CricketFormats.prices(19, 25, 25)), List.of(
                new Commerce.OpenOffer(club, season.season(), 3, offer, true)), List.of(new Commerce.Declined(club,
                        season.season(), offer.slot())),
                Map.of(9L, new Commerce.Crowd(800, 1_000, List.of(900, 700))));
        // With the innings its splits are counted from, which a result decided ahead keeps until the week is played
        FixtureResult ahead = new FixtureResult(9, Outcome.HOME_WIN.between(1, 2),
                List.of(new PlayerPerformance(1, 2, new CricketFigures(1, 1, 50, 40, 50, 12, 9, 1, 1, 1, 0, 9,
                        List.of(new CricketFigures.Knock(1, 3, 50, 40, true)),
                        List.of(new CricketFigures.Spell(2, 12, 9, 1)), PitchType.DUSTBOWL))),
                        "Kent won by 50 runs", 1,
                new ScoreSummary(new SideScore(200, 4, 120), new SideScore(150, 10, 120)));
        return season.withSquads(season.squads().withDesk(desk).withUnsigned(Map.of(ids.getFirst(), 2)))
                .withMoney(season.money().withFinances(finances).withCommerce(commerce))
                .withDecided(List.of(new DecidedFixture(ahead, java.util.Set.of(1))));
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
