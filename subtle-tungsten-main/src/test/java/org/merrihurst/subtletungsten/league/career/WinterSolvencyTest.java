package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.LedgerEntry;
import org.merrihurst.subtletungsten.league.finance.TierEconomics;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WinterSolvencyTest {

    /**
     * The club without its women's side, whose money is the men's equal: Kent's is in the Women's Premier, whose
     * sponsors keep the club in credit through the winter, so the men's bills alone are what this is about.
     */
    private static final Career HELD = Worlds.endOfFirstSeason().withWomen(Women.NONE);
    private static final int CLUB = HELD.userClub().orElseThrow();

    private static ClubFinances rolled(long balance) {
        ClubFinances before = HELD.money().finances().get(CLUB);
        Map<Integer, ClubFinances> all = new HashMap<>(HELD.money().finances());
        all.put(CLUB, new ClubFinances(CLUB, new org.merrihurst.subtletungsten.league.finance.Ledger(balance,
                before.ledger().entries()), List.of(), null, null));
        Career career = HELD.withMoney(HELD.money().withFinances(all));
        return Worlds.QUICK.advance(career, _ -> java.util.Optional.empty()).career().money().finances().get(CLUB);
    }

    @Test
    void theSeasonsPrizeMoneyIsBankedBeforeTheWintersBills() {
        int season = HELD.season();
        List<LedgerEntry> entries = rolled(100_000_000).ledger().entries().stream()
                .filter(e -> e.season() == season).toList();
        long winter = entries.stream().filter(e -> e.week() > Weekly.SEASON_WEEKS).mapToLong(LedgerEntry::amount)
                .sum();
        long prizes = entries.stream()
                .filter(e -> e.category() == LedgerCategory.MERIT || e.category() == LedgerCategory.PRIZE
                        || e.category() == LedgerCategory.SPONSOR_BONUS)
                .mapToLong(LedgerEntry::amount).sum();
        long overdraft = TierEconomics.of(HELD.competition().divisions().get(CLUB)).overdraft();
        assertTrue(winter < 0 && prizes > 0, "winter " + winter + ", prizes " + prizes);

        // Enough to get through the winter only with the prize money in the bank
        assertFalse(rolled(-overdraft - winter - prizes / 2).embargoed());
    }
}
