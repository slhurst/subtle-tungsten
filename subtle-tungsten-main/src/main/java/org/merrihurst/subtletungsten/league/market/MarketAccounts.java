package org.merrihurst.subtletungsten.league.market;

import org.merrihurst.subtletungsten.league.finance.Cash;
import org.merrihurst.subtletungsten.league.finance.Ledger;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.SquadAsset;
import org.merrihurst.subtletungsten.league.finance.WeekAccounts;
import org.merrihurst.subtletungsten.model.league.Contract;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns what the market did into what a club's books need, so that finance never has to know about the market. The
 * club's wages come from the contracts it holds, loaned out or not, at the full wage. The borrower's share of a loaned
 * player's wage then comes back as {@link LedgerCategory#LOAN_WAGE_IN} and goes out of the borrower's books as
 * {@link LedgerCategory#LOAN_WAGE_OUT}, so that the two add up to {@link MarketBook#wageBill}.
 */
public final class MarketAccounts {
    private MarketAccounts() {
    }

    /**
     * @param accounts the club's week so far; its contracts, assets and other cash are added to
     * @param book     the market, opened for the week
     * @param clubId   the club whose books these are
     * @param deals    the business done that week, which fees are posted for. Forced sales are among them, and what
     *                 they raise is posted as a transfer fee in like any other sale. A release's
     *                 severance is posted as the releasing club's cost.
     * @return the week with the club's contracts, what it could be made to sell, and the week's fees and loan wages
     */
    public static WeekAccounts apply(WeekAccounts accounts, MarketBook book, int clubId, List<Deal> deals) {
        List<Contract> own = book.state().contracts().stream().filter(c -> c.clubId() == clubId).toList();
        List<SquadAsset> assets = book.ownPlayers(clubId).stream()
                .filter(p -> book.canSpare(clubId, p.id()))
                .map(p -> new SquadAsset(p.id(), book.value(p.id())))
                .toList();
        List<Cash> other = new ArrayList<>(accounts.other());
        other.addAll(fees(clubId, deals, book));
        other.addAll(loanWages(clubId, book, accounts.week()));
        return accounts.withContracts(own).withAssets(assets).withOther(other);
    }

    private static List<Cash> fees(int clubId, List<Deal> deals, MarketBook book) {
        List<Cash> cash = new ArrayList<>();
        for (Deal deal : deals) {
            if (deal.fee() == 0 || (deal.fromClubId() != clubId && deal.toClubId() != clubId)) {
                continue;
            }
            boolean buying = deal.toClubId() == clubId;
            if (deal.type() != DealType.TRANSFER && deal.type() != DealType.LOAN && deal.type() != DealType.RELEASE) {
                continue;
            }
            String name = book.player(deal.playerId()).player().name();
            switch (deal.type()) {
                case TRANSFER -> cash.add(new Cash(
                        buying ? LedgerCategory.TRANSFER_FEE_OUT : LedgerCategory.TRANSFER_FEE_IN, deal.fee(), name));
                case LOAN -> cash.add(new Cash(
                        buying ? LedgerCategory.LOAN_FEE_OUT : LedgerCategory.LOAN_FEE_IN, deal.fee(), name));
                case RELEASE -> cash.add(new Cash(LedgerCategory.SEVERANCE, deal.fee(), name));
                default -> {
                }
            }
        }
        return cash;
    }

    /**
     * Loans only run in the season's weeks; the off-season's, and the weeks after a loan ends, have none. A lent player's contract
     * can't end while the loan runs, as every loan ends with its season and contracts only expire after it.
     */
    private static List<Cash> loanWages(int clubId, MarketBook book, int week) {
        List<Cash> cash = new ArrayList<>();
        if (week > MarketRules.SEASON_WEEKS) {
            return cash;
        }
        for (PlayerLoan loan : book.state().loans()) {
            if (week < loan.fromWeek() || week > loan.untilWeek()
                    || loan.parentClubId() != clubId && loan.borrowingClubId() != clubId) {
                continue;
            }
            long share = book.contract(loan.playerId()).orElseThrow().annualWage() * loan.wageShare() / 100;
            long weekly = Ledger.weeklyShare(share, week);
            String name = book.player(loan.playerId()).player().name();
            cash.add(new Cash(loan.borrowingClubId() == clubId
                    ? LedgerCategory.LOAN_WAGE_OUT : LedgerCategory.LOAN_WAGE_IN, weekly, name));
        }
        return cash;
    }
}
