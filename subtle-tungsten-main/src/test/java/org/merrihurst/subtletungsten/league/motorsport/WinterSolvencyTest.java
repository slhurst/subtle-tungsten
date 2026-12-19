package org.merrihurst.subtletungsten.league.motorsport;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.UserEvents;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.Ledger;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.LedgerEntry;
import org.merrihurst.subtletungsten.league.finance.TierEconomics;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The order of a rollover's money, which is the career's and no sport's, so it's tested on the motorsport's real races
 * rather than cricket's stand-in fixtures. A motorsport career has no women's sides, whose money would keep a club in
 * credit through the winter.
 */
class WinterSolvencyTest {

    private static final Career HELD = Careers.play(1).played().getFirst();
    private static final int CLUB = HELD.userClub().orElseThrow();

    private static ClubFinances rolled(long balance) {
        ClubFinances before = HELD.money().finances().get(CLUB);
        Map<Integer, ClubFinances> all = new HashMap<>(HELD.money().finances());
        all.put(CLUB, new ClubFinances(CLUB, new Ledger(balance,
                before.ledger().entries()), List.of(), null, null));
        Career career = HELD.withMoney(HELD.money().withFinances(all));
        return Careers.ENGINE.advance(career, UserEvents.NONE).career().money().finances().get(CLUB);
    }

    @Test
    void theSeasonsPrizeMoneyIsBankedBeforeTheWintersBills() {
        int season = HELD.season();
        // Only what the rollover posted: a race's prize money was paid in the season, and is already in the balance
        List<LedgerEntry> before = HELD.money().finances().get(CLUB).ledger().entries();
        List<LedgerEntry> after = rolled(100_000_000).ledger().entries();
        List<LedgerEntry> entries = after.subList(before.size(), after.size()).stream()
                .filter(e -> e.season() == season).toList();
        long winter = entries.stream().filter(e -> e.week() > SeasonCalendar.WEEKS).mapToLong(LedgerEntry::amount)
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
