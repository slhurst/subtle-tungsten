package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.finance.Cash;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.LedgerEntry;
import org.merrihurst.subtletungsten.league.world.ClubIds;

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
            assertTrue(town >= ClubIds.FIRST_TOWN && town <= ClubIds.LAST_TOWN);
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
                .fixtures().stream().filter(f -> !f.isCup() && f.homeClubId() == KENT).count();
        assertTrue(gateDays > mensHome, gateDays + " gates for " + mensHome + " men's home fixtures");
    }
}
