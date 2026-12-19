package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.finance.Cash;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.Ledger;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.market.Deal;
import org.merrihurst.subtletungsten.league.market.DealType;
import org.merrihurst.subtletungsten.league.market.MarketClub;
import org.merrihurst.subtletungsten.league.market.MarketState;
import org.merrihurst.subtletungsten.league.market.PlayerValuation;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Moving money between the ledgers and the market, which keeps its own picture of each club's cash. The ledgers are
 * the truth: the market's view is made from them whenever it's used, so a fee is only ever paid once.
 */
public final class Treasury {

    /**
     * How many seasons of ledger lines the user's club keeps in full; older ones are kept as a total each. A computer
     * club keeps none, as only the user's club has a ledger worth reading and a whole season's entries for seventy
     * clubs would swell every save.
     */
    private static final int SEASONS_OF_LEDGER = 2;

    private Treasury() {
    }

    public static Money post(Money money, int sideId, int season, int week, List<Cash> cash) {
        // A side's money is its club's
        int clubId = ClubIds.clubOf(sideId);
        ClubFinances finances = money.finances().get(clubId);
        if (finances == null || cash.isEmpty()) {
            return money;
        }
        // The side posted to decides whose the money is, whatever side the lines were made for
        Category side = ClubIds.categoryOf(sideId);
        List<Cash> sided = side == Category.MEN ? cash : cash.stream().map(c -> c.forSide(side)).toList();
        Map<Integer, ClubFinances> updated = new HashMap<>(money.finances());
        updated.put(clubId, finances.withLedger(finances.ledger().post(season, week, sided)));
        return money.withFinances(updated);
    }

    /**
     * Posts the fees of a market round's deals: a transfer's to the seller as income and the buyer as cost, and a loan's
     * likewise, and a release's severance as the releasing club's cost. Free signings, renewals and the rest cost
     * nothing at the time.
     */
    static Money postDeals(Money money, List<Deal> deals, int season, int week) {
        Money posted = money;
        for (Deal deal : deals) {
            if (deal.fee() <= 0) {
                continue;
            }
            if (deal.type() == DealType.RELEASE) {
                posted = post(posted, deal.fromClubId(), season, week, List.of(new Cash(
                        LedgerCategory.SEVERANCE, deal.fee(), "Severance")));
                continue;
            }
            boolean loan = deal.type() == DealType.LOAN;
            if (deal.type() != DealType.TRANSFER && !loan) {
                continue;
            }
            posted = post(posted, deal.fromClubId(), season, week, List.of(new Cash(
                    loan ? LedgerCategory.LOAN_FEE_IN : LedgerCategory.TRANSFER_FEE_IN, deal.fee(),
                    loan ? "Loan fee" : "Transfer fee")));
            posted = post(posted, deal.toClubId(), season, week, List.of(new Cash(
                    loan ? LedgerCategory.LOAN_FEE_OUT : LedgerCategory.TRANSFER_FEE_OUT, deal.fee(),
                    loan ? "Loan fee" : "Transfer fee")));
        }
        return posted;
    }

    /**
     * @return the market's view of the clubs, made afresh from the ledgers and the boards' budgets
     */
    static MarketState sync(Career career) {
        MarketState market = career.market();
        List<MarketClub> clubs = career.competition().divisions().entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> {
                    int clubId = entry.getKey();
                    Division division = entry.getValue();
                    // A women's side's money is its club's, and a town club's isn't kept until the women's money is
                    ClubFinances finances = career.money().finances().get(ClubIds.clubOf(clubId));
                    long budget = career.management().targetsFor(clubId)
                            .map(t -> t.wageBudget())
                            .orElse(PlayerValuation.averageWage(division) * 22);
                    return new MarketClub(clubId, division, budget, finances == null ? 0 : finances.balance(),
                            finances != null && finances.embargoed());
                })
                .toList();
        return new MarketState(market.season(), market.players(), clubs, market.contracts(), market.loans());
    }

    /**
     * Drops what a club's ledger no longer needs to show.
     */
    static Money trim(Money money, int season, java.util.OptionalInt userClub) {
        Map<Integer, ClubFinances> updated = new HashMap<>();
        money.finances().forEach((clubId, finances) -> {
            Ledger ledger = finances.ledger();
            boolean user = userClub.isPresent() && userClub.getAsInt() == clubId;
            updated.put(clubId, finances.withLedger(user ? ledger.archive(season - SEASONS_OF_LEDGER + 1)
                    : ledger.compact(Integer.MAX_VALUE)));
        });
        return money.withFinances(updated);
    }
}
