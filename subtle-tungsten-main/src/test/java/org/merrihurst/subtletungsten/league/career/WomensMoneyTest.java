package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.MatchDayTakings;
import org.merrihurst.subtletungsten.league.competition.ClubMove;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.PointsDeduction;
import org.merrihurst.subtletungsten.league.finance.Cash;
import org.merrihurst.subtletungsten.league.finance.FinanceDecision;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.LedgerLine;
import org.merrihurst.subtletungsten.league.finance.LedgerEntry;
import org.merrihurst.subtletungsten.league.finance.Popularity;
import org.merrihurst.subtletungsten.league.finance.PrizeMoney;
import org.merrihurst.subtletungsten.league.versus.Sides;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.league.world.ClubRoster;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class WomensMoneyTest {

    private static final int KENT = 18;

    @Test
    void aTownClubHasBooksFromTheStart() {
        Career career = Worlds.founded();
        Map<Integer, Integer> towns = WomensMoney.townSides(career);
        assertFalse(towns.isEmpty());
        towns.keySet().forEach(town -> {
            assertTrue(ClubIds.isTown(town));
            assertFalse(ClubIds.isTown(KENT));
            assertTrue(career.money().finances().get(town).balance() > 0, town + " has money");
        });
        assertSame(career, WomensMoney.opened(career));
    }

    @Test
    void aWomensSideCostsItsWagesAndEarnsItsShirtAndOnlyAClubWithAMensSideIsPaidCentralMoneyBesides() {
        Career career = Worlds.founded();
        Map<Integer, List<Cash>> week = WomensMoney.week(career, 5);
        List<Cash> kent = week.get(KENT);
        assertTrue(kent.stream().anyMatch(c -> c.category() == LedgerCategory.WAGES && c.amount() > 0));
        assertTrue(kent.stream().anyMatch(c -> c.category() == LedgerCategory.CENTRAL && c.amount() > 0));
        assertTrue(kent.stream().anyMatch(c -> c.category() == LedgerCategory.SPONSORSHIP && c.amount() > 0));
        // A town club is settled by its side's division, which pays the central money
        WomensMoney.townSides(career).keySet().forEach(town ->
                assertTrue(week.get(town).stream().noneMatch(c -> c.category() == LedgerCategory.CENTRAL)));
    }

    @Test
    void theUsersClubsBooksHaveItsWomensSeason() {
        Career career = Worlds.afterFirstSeason();
        List<LedgerEntry> entries = career.money().finances().get(KENT).ledger().entries().stream()
                .filter(e -> e.season() == career.season() - 1).toList();
        for (String note : List.of("Women's wages", "Women's central money", "Women's sponsors")) {
            assertTrue(entries.stream().anyMatch(e -> e.note().equals(note)), note);
        }
        // The women's home crowds are among the club's gates: more than the men's home days alone would make
        long gateDays = entries.stream().filter(e -> e.category() == LedgerCategory.GATE).count();
        long mensHome = career.competition().honours().isEmpty() ? 0 : Worlds.endOfFirstSeason().competition()
                .fixtures().stream().filter(f -> !f.isCup() && Sides.home(f) == KENT).count();
        assertTrue(gateDays > mensHome, gateDays + " gates for " + mensHome + " men's home fixtures");
        // The women's lines are told apart from the men's, so the two sides' money can be counted apart
        assertTrue(entries.stream().filter(e -> e.note().startsWith("Women's"))
                .allMatch(e -> e.side() == Category.WOMEN));
        for (LedgerLine category : List.of(LedgerCategory.GATE, LedgerCategory.CATERING, LedgerCategory.TRAVEL,
                LedgerCategory.WAGES)) {
            assertTrue(entries.stream().anyMatch(e -> e.category() == category && e.side() == Category.WOMEN),
                    category + " for the women");
            assertTrue(entries.stream().anyMatch(e -> e.category() == category && e.side() == Category.MEN),
                    category + " for the men");
        }
        assertTrue(entries.stream().filter(e -> e.category() == LedgerCategory.COACHING)
                .allMatch(e -> e.side() == Category.MEN));
    }

    @Test
    void aFoundedSidesWagesAreCutToWhatItsBoardWouldAllow() {
        Career career = Worlds.founded();
        int side = ClubIds.sideOf(KENT, org.merrihurst.subtletungsten.model.league.Category.WOMEN);
        var market = career.women().market();
        List<org.merrihurst.subtletungsten.model.league.Contract> dear = market.contracts().stream()
                .map(c -> c.clubId() != side ? c : new org.merrihurst.subtletungsten.model.league.Contract(
                        c.playerId(), c.clubId(), c.annualWage() * 10, c.expirySeason(), c.fullTime())).toList();
        Career overpaid = career.withWomen(career.women().withMarket(new org.merrihurst.subtletungsten.league.market
                .MarketState(market.season(), market.players(), market.clubs(), dear, market.loans())));

        Career fitted = WomensMoney.fitted(overpaid, Worlds.CLUBS);
        long budget = PreSeasonTargets.womensTargets(overpaid, Worlds.CLUBS).stream().filter(t -> t.clubId() == side)
                .findFirst().orElseThrow().wageBudget();
        long bill = fitted.women().market().contracts().stream().filter(c -> c.clubId() == side)
                .mapToLong(c -> c.annualWage()).sum();
        assertTrue(bill <= budget + 100L * dear.size(), bill + " for a budget of " + budget);
        assertTrue(bill > budget / 2, "cut to the budget, not below it");
    }

    @Test
    void aDoubleHeadersCrowdIsTheBiggerAndATenthSharedByTheirOwnCrowds() {
        assertArrayEquals(new int[]{6_188, 2_062}, MatchDayTakings.sharedCrowd(7_500, 2_500));
        // Never more than the two would have drawn apart
        assertArrayEquals(new int[]{1_000, 50}, MatchDayTakings.sharedCrowd(1_000, 50));
        assertArrayEquals(new int[]{0, 0}, MatchDayTakings.sharedCrowd(0, 0));
    }

    @Test
    void aTownClubsAdministrationCostsItsWomensSideThePoints() {
        Career career = Worlds.founded();
        Map.Entry<Integer, Integer> town = WomensMoney.townSides(career).entrySet().iterator().next();
        Administrations administrations = new Administrations(career);
        assertEquals(" their side", administrations.deduct(
                new FinanceDecision.PointsDeduction(town.getKey(), career.season() + 1, 12), town.getValue()));
        assertEquals("", administrations.deduct(
                new FinanceDecision.PointsDeduction(KENT, career.season() + 1, 12), null));
        Career deducted = administrations.applied(career);
        assertEquals(List.of(new SeasonDeduction(career.season() + 1, PointsDeduction.administration(town.getValue()))),
                deducted.women().competition().deductions());
        assertEquals(List.of(new SeasonDeduction(career.season() + 1, PointsDeduction.administration(KENT))),
                deducted.competition().deductions());
        // With nothing new, the women's game is left as it was
        assertSame(career.women(), new Administrations(career).applied(career).women());
    }

    @Test
    void aWomensSideIsPaidItsPrizeMoneyIntoItsClubsBooks() {
        Career career = Worlds.founded();
        int side = ClubIds.sideOf(KENT, Category.WOMEN);
        Map<Division, LeagueTable> tables = Tables.all(WomensSeason.view(career), Category.WOMEN);
        Division division = career.women().divisions().get(side);
        LeagueTable table = tables.get(division);
        int position = table.clubIds().indexOf(side) + 1;
        long expected = PrizeMoney.season(division, position, table.standings().size(), true).stream()
                .mapToLong(Cash::amount).sum();
        assertTrue(expected > 0);
        Career paid = WomensMoney.prizes(career, tables,
                List.of(new ClubMove(side, division, division, ClubMove.Reason.PROMOTED)));
        assertEquals(expected, paid.money().finances().get(KENT).balance()
                - career.money().finances().get(KENT).balance());
        assertTrue(paid.money().finances().get(KENT).ledger().entries().stream()
                .skip(career.money().finances().get(KENT).ledger().entries().size())
                .allMatch(e -> e.side() == Category.WOMEN));
        // The user manages Kent's men, so the women's prizes aren't their news
        assertEquals(career.news(), paid.news());
    }

    @Test
    void aWomensHonourLiftsItsClubsFollowingButNotAnAmateurs() {
        Career career = Worlds.founded();
        int amateur = career.women().outside().stream().mapToInt(ClubRoster::clubId)
                .filter(s -> ClubIds.clubOf(s) >= ClubIds.FIRST_AMATEUR).findFirst().orElseThrow();
        Career honoured = WomensSeason.honoured(career, List.of(ClubIds.sideOf(KENT, Category.WOMEN)), amateur);
        Map<Integer, Popularity> before = career.money().popularity();
        Map<Integer, Popularity> after = honoured.money().popularity();
        assertEquals(before.getOrDefault(KENT, Popularity.ORDINARY).honoured(), after.get(KENT));
        assertFalse(after.containsKey(ClubIds.clubOf(amateur)));
        assertFalse(after.containsKey(amateur));
    }
}
