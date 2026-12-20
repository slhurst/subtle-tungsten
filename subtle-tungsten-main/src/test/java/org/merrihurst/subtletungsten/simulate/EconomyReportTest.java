package org.merrihurst.subtletungsten.simulate;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EconomyReportTest {

    private static final EconomyReport.Shares GOOD = new EconomyReport.Shares(0.55, 0.2, 0.25);

    private static final EconomyReport.FreeAgency HEALTHY_POOL = new EconomyReport.FreeAgency(50, 40, 10, 30, 5, 20, 90);

    private static EconomyReport.Season season(int number, double wage, double topIncome, EconomyReport.Shares shares,
                                                int administrations, double headroom, int champion, Set<Integer> up, Set<Integer> down) {
        return season(number, wage, topIncome, shares, administrations, headroom, HEALTHY_POOL, champion, up, down);
    }

    private static EconomyReport.Season season(int number, double wage, double topIncome, EconomyReport.Shares shares,
                                                int administrations, double headroom, EconomyReport.FreeAgency pool,
                                                int champion, Set<Integer> up, Set<Integer> down) {
        return new EconomyReport.Season(number, wage, wage * 10, 40, 10, headroom, pool, Map.of(CountyPyramid.ONE, topIncome, CountyPyramid.FOUR, 1.0),
                Map.of(CountyPyramid.ONE, 1.0), Map.of(CountyPyramid.ONE, 0.1), shares,
                administrations == 0 ? Map.of() : Map.of(CountyPyramid.FOUR, administrations), 60, Map.of(CountyPyramid.ONE, champion), up, down,
                Map.of(CountyPyramid.ONE, new EconomyReport.Spread(2, 3)),
                Map.of(CountyPyramid.ONE, new EconomyReport.Sources(10, 2, 3, 1, 40, 70)),
                Map.of(CountyPyramid.WOMEN_PREMIER, new EconomyReport.Books(5_000_000, 2_000_000, 1_500_000,
                        new EconomyReport.Spread(1.5, 1.25))),
                Map.of(CountyPyramid.ONE, new EconomyReport.Holdings(2_000_000, 9_000_000, 12_000, 20_000, 500_000,
                        1_800_000, 400_000, 900_000, 0, 2_000_000)));
    }

    private static EconomyReport report(double wageGrowth, double topIncome, EconomyReport.Shares shares,
                                        int administrations, boolean sameChampion) {
        return report(wageGrowth, topIncome, shares, administrations, 0.8, sameChampion);
    }

    private static EconomyReport report(double wageGrowth, double topIncome, EconomyReport.Shares shares,
                                        int administrations, double headroom, boolean sameChampion) {
        List<EconomyReport.Season> seasons = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            double wage = 100 * (1 + wageGrowth * i / 19);
            seasons.add(season(i + 1, wage, topIncome, shares, administrations, headroom, sameChampion ? 1 : i % 6,
                    Set.of(i % 10), Set.of((i + 5) % 10)));
        }
        return new EconomyReport(List.of(new EconomyReport.Career(1, seasons)));
    }

    @Test
    void sharesAddUpToOneAndFollowTheFormatThatSpreadsTheTable() {
        List<EconomyReport.FormatPoints> clubs = List.of(new EconomyReport.FormatPoints(60, 10, 8),
                new EconomyReport.FormatPoints(40, 11, 8), new EconomyReport.FormatPoints(20, 9, 9),
                new EconomyReport.FormatPoints(0, 10, 7));
        EconomyReport.Shares shares = EconomyReport.sharesOf(clubs);
        assertEquals(1, shares.fourDay() + shares.oneDay() + shares.t20(), 1e-9);
        assertTrue(shares.fourDay() > 0.9);
    }

    @Test
    void aLevelTableOrALoneClubExplainsNothing() {
        assertEquals(new EconomyReport.Shares(0, 0, 0), EconomyReport.sharesOf(List.of()));
        assertEquals(new EconomyReport.Shares(0, 0, 0), EconomyReport.sharesOf(List.of(
                new EconomyReport.FormatPoints(1, 2, 3), new EconomyReport.FormatPoints(1, 2, 3))));
    }

    @Test
    void divisionsCountEqually() {
        EconomyReport.Shares mean = EconomyReport.average(List.of(new EconomyReport.Shares(0.4, 0.3, 0.3),
                new EconomyReport.Shares(0.6, 0.2, 0.2)));
        assertEquals(0.5, mean.fourDay(), 1e-9);
        assertEquals(0.25, mean.oneDay(), 1e-9);
    }

    @Test
    void aHealthyLeaguePassesEveryCheck() {
        EconomyReport report = report(0.05, 20, GOOD, 0, false);
        assertTrue(report.passed(), report.render());
        assertEquals(20, report.moneyGap(), 1e-9);
        assertEquals(10, report.bouncers());
    }

    @Test
    void wageInflationFails() {
        EconomyReport report = report(1.0, 20, GOOD, 0, false);
        assertFalse(report.passed());
        assertTrue(report.render().contains("FAIL Wages"));
    }

    @Test
    void aMoneyGapThatIsTooSmallFails() {
        assertFalse(report(0, 2, GOOD, 0, false).passed());
    }

    @Test
    void aMarketWithNoRoomToSignAnyoneFails() {
        EconomyReport report = report(0, 20, GOOD, 0, 0.1, false);
        assertFalse(report.passed());
        assertTrue(report.render().contains("FAIL Wage headroom"));
    }

    @Test
    void aFreeAgentMarketEmptiedBeforeTheUserLooksFails() {
        List<EconomyReport.Season> seasons = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            seasons.add(season(i + 1, 100, 20, GOOD, 0, 0.8, new EconomyReport.FreeAgency(4, 2, 0, 300, 250, 80, 90),
                    i % 6, Set.of(i % 10), Set.of((i + 5) % 10)));
        }
        EconomyReport report = new EconomyReport(List.of(new EconomyReport.Career(1, seasons)));
        assertFalse(report.passed());
        assertTrue(report.render().contains("FAIL Free agents"), report.render());
        assertTrue(report.render().contains("computer clubs signed 300.0 a season (250.0 before the user's pre-season look), 89% of them"), report.render());
    }

    @Test
    void administrationsFail() {
        assertFalse(report(0, 20, GOOD, 3, false).passed());
    }

    @Test
    void oneClubWinningEverythingFails() {
        EconomyReport report = report(0, 20, GOOD, 0, true);
        assertEquals(1, report.topTitleShare(), 1e-9);
        assertFalse(report.passed());
    }

    @Test
    void anUnbalancedTableFails() {
        assertFalse(report(0, 20, new EconomyReport.Shares(0.9, 0.05, 0.05), 0, false).passed());
    }

    @Test
    void tooFewSeasonsCannotShowInflation() {
        EconomyReport report = new EconomyReport(List.of(new EconomyReport.Career(1, List.of())));
        assertFalse(report.passed());
        assertTrue(report.render().contains("too few seasons"));
    }

    @Test
    void spreadIsTheTopThirdsMeanOverTheBottomThirds() {
        assertEquals(6.5, EconomyReport.Spread.of(List.of(1.0, 3.0, 2.0, 9.0, 4.0, 1.0)), 1e-9);
        assertEquals(0, EconomyReport.Spread.of(List.of(1.0, 2.0)), 1e-9);
        assertEquals(0, EconomyReport.Spread.of(List.of(0.0, 2.0, 3.0)), 1e-9);
        EconomyReport report = report(0, 10, GOOD, 0, false);
        assertEquals(2, report.spread(EconomyReport.Spread::income, CountyPyramid.ONE), 1e-9);
        assertTrue(report.render().contains("spread 2.00 / 3.00"), report.render());
        assertTrue(report.render().contains("popularity 40 to 70"), report.render());
    }

    @Test
    void womensSidesAreReportedApartFromTheirClubs() {
        String rendered = report(0, 10, GOOD, 0, false).render();
        assertTrue(rendered.contains("Women's sides, counted apart"), rendered);
        assertTrue(rendered.contains("5,000,000 /    2,000,000 /    1,500,000  spread 1.50 / 1.25"), rendered);
    }

    @Test
    void balancesAndGroundsAreReportedByDivision() {
        String rendered = report(0, 10, GOOD, 0, false).render();
        assertTrue(rendered.contains("balance    2,000,000 /    9,000,000  ground  12,000 /  20,000"), rendered);
        assertTrue(rendered.contains("building    500,000  staff  1,800,000"), rendered);
        assertTrue(rendered.contains("      400,000 /     900,000"), rendered);
        assertTrue(rendered.contains("  20    2.0 /    9.0"), rendered);
        assertTrue(rendered.contains("wages 10% of income"), rendered);
    }
}
