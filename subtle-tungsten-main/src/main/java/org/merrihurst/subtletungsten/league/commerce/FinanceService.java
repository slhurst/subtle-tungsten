package org.merrihurst.subtletungsten.league.commerce;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.NewsItem;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.league.finance.Administration;
import org.merrihurst.subtletungsten.league.finance.BankLoan;
import org.merrihurst.subtletungsten.league.finance.Cash;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.FinanceEngine;
import org.merrihurst.subtletungsten.league.finance.Ledger;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.LedgerLine;
import org.merrihurst.subtletungsten.league.finance.LedgerEntry;
import org.merrihurst.subtletungsten.league.finance.SeasonSummary;
import org.merrihurst.subtletungsten.league.finance.TierEconomics;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.TreeMap;
import java.util.Optional;
import java.util.UUID;

/**
 * The user's club's books: the ledger by category, the wage bill against the board's budget, a forecast of the
 * season's end, how near the club is to trouble and its bank loans.
 */
@Component
public class FinanceService {

    /**
     * How a club stands with the bank and the League.
     */
    public enum Standing {
        /** In the black. */
        HEALTHY,
        /** Overdrawn, but within what the League allows. */
        OVERDRAWN,
        /** Overdrawn by more than half of what the League allows. */
        DANGER,
        /** Past its allowance, so in administration. */
        ADMINISTRATION
    }

    /**
     * One kind of money, for this season and the one before; negative is a cost.
     */
    public record Line(LedgerLine category, long thisSeason, long lastSeason) {
    }

    /**
     * @param wageBudget   the board's budget, or empty if it hasn't set one
     * @param forecast     the balance expected when the season's weeks are played
     * @param upcoming     what's due week by week until the next season
     * @param overdraft    how far into the red the club may go before it goes into administration
     * @param borrowing    how much more the club could borrow
     * @param lines        everything that has been posted, income first
     * @param loans        the bank loans, oldest first
     * @param week         what the latest week settled made, if any has been
     * @param seasons      every season's totals, oldest first, this one included once anything is posted
     * @param insolvency   why the club is in administration, if it is
     */
    public record Report(long balance, Standing standing, long overdraft, long wageBill, Optional<Long> wageBudget,
                         long forecast, List<CashForecast.Week> upcoming, long borrowing, long debt, List<Line> lines,
                         List<BankLoan> loans, int season, Optional<Week> week, List<SeasonSummary> seasons,
                         Optional<Insolvency> insolvency) {

        /**
         * @return the balance expected when the winter is over too
         */
        public long spring() {
            return upcoming.isEmpty() ? balance : upcoming.getLast().balance();
        }

        /**
         * The week to come with the least in the bank, which is the one that matters to the overdraft limit. No merit
         * payment is counted, as a club that finishes bottom gets none and a warning mustn't count on it.
         */
        public Optional<LowPoint> lowPoint() {
            long merit = 0;
            LowPoint low = null;
            for (CashForecast.Week week : upcoming) {
                merit += week.merit();
                long balance = week.balance() - merit;
                if (low == null || balance < low.balance()) {
                    low = new LowPoint(week.week(), balance);
                }
            }
            return Optional.ofNullable(low);
        }
    }

    public record LowPoint(int week, long balance) {
    }

    /**
     * One week's money, as a season's totals are held.
     */
    public record Week(int week, SeasonSummary totals) {
    }

    /**
     * How a club came to be in administration: the balance that did it, and the cash in and out over the weeks that
     * led there, which are the winter's if it went under in it and otherwise the season's so far.
     *
     * @param balance   negative
     * @param income    all that came in over those weeks
     * @param costs     all that went out, as a positive sum
     * @param wages     the players' wages among the costs
     */
    public record Insolvency(int season, int week, long balance, long overdraft, long income, long costs,
                             long wages) {
        public boolean winter() {
            return week > FinanceEngine.SEASON_WEEKS;
        }
    }

    private final CareerRepository careers;

    public FinanceService(CareerRepository careers) {
        this.careers = careers;
    }

    public static Report report(Career career) {
        int club = Edits.club(career);
        ClubFinances finances = career.money().finances().get(ClubIds.clubOf(club));
        Division division = career.competition().divisions().get(club);
        TierEconomics tier = TierEconomics.of(division);
        long wages = wageBill(career, club);
        List<Line> lines = new ArrayList<>();
        for (LedgerLine category : LedgerCategory.values()) {
            long now = finances.ledger().total(career.season(), category);
            long before = finances.ledger().total(career.season() - 1, category);
            if (now != 0 || before != 0) {
                lines.add(new Line(category, now, before));
            }
        }
        lines.sort(Comparator.comparing((Line l) -> !l.category().income())
                .thenComparing(Line::category, LedgerLine.ORDER));
        List<CashForecast.Week> upcoming = CashForecast.weeks(career, club);
        return new Report(finances.balance(), standing(finances, tier), tier.overdraft(), wages,
                career.management().targetsFor(club).map(t -> t.wageBudget()),
                forecast(finances.balance(), upcoming), upcoming, FinanceEngine.borrowingLimit(finances, division), finances.debt(),
                lines, finances.loans(), career.season(), latestWeek(finances.ledger()), finances.ledger().seasons(),
                insolvency(finances, tier));
    }

    /**
     * @return every line the ledger knows of in the season or the one before, held as entries or as a season's totals
     */
    private static Set<LedgerLine> lines(Ledger ledger, int season) {
        Set<LedgerLine> lines = new TreeSet<>(LedgerLine.ORDER);
        ledger.entries().stream().filter(e -> e.season() >= season - 1).forEach(e -> lines.add(e.category()));
        ledger.history().stream().filter(s -> s.season() >= season - 1).forEach(s -> lines.addAll(s.totals().keySet()));
        return lines;
    }

    /**
     * @return the latest week the books were settled for, which every week's central money marks
     */
    static Optional<Week> latestWeek(Ledger ledger) {
        return ledger.entries().stream()
                .filter(e -> e.category() == LedgerCategory.CENTRAL)
                .max(Comparator.comparingInt(LedgerEntry::season).thenComparingInt(LedgerEntry::week))
                .map(latest -> {
                    Map<LedgerLine, Long> totals = new TreeMap<>(LedgerLine.ORDER);
                    ledger.entries().stream()
                            .filter(e -> e.season() == latest.season() && e.week() == latest.week())
                            .forEach(e -> totals.merge(e.category(), e.amount(), Long::sum));
                    return new Week(latest.week(), new SeasonSummary(latest.season(), totals, ledger.balance()));
                });
    }

    public static Optional<Insolvency> insolvency(ClubFinances finances, TierEconomics tier) {
        Administration administration = finances.administration();
        if (administration == null) {
            return Optional.empty();
        }
        int season = administration.season();
        int week = administration.week();
        List<LedgerEntry> entries = finances.ledger().entries();
        int first = week > FinanceEngine.SEASON_WEEKS ? FinanceEngine.SEASON_WEEKS + 1 : 0;
        List<LedgerEntry> led = entries.stream()
                .filter(e -> e.season() == season && e.week() >= first && e.week() <= week)
                .toList();
        long balance = administration.balance();
        if (balance == 0) {
            // An older save didn't remember it, so it's worked back from today's by what has been posted since
            int last = entries.size() - 1;
            while (last >= 0 && !(entries.get(last).season() == season && entries.get(last).week() == week)) {
                last--;
            }
            balance = finances.balance()
                    - entries.subList(last + 1, entries.size()).stream().mapToLong(LedgerEntry::amount).sum();
        }
        return Optional.of(new Insolvency(season, week, balance,
                administration.overdraft() == 0 ? tier.overdraft() : administration.overdraft(),
                led.stream().mapToLong(LedgerEntry::amount).filter(a -> a > 0).sum(),
                -led.stream().mapToLong(LedgerEntry::amount).filter(a -> a < 0).sum(),
                -led.stream().filter(e -> e.category() == LedgerCategory.WAGES).mapToLong(LedgerEntry::amount)
                        .sum()));
    }

    public static Standing standing(ClubFinances finances, TierEconomics tier) {
        if (finances.administration() != null) {
            return Standing.ADMINISTRATION;
        }
        if (finances.balance() >= 0) {
            return Standing.HEALTHY;
        }
        return -finances.balance() > tier.overdraft() / 2 ? Standing.DANGER : Standing.OVERDRAWN;
    }

    static long wageBill(Career career, int club) {
        return career.market().contracts().stream().filter(c -> c.clubId() == club)
                .mapToLong(Contract::annualWage).sum();
    }

    /**
     * The balance the club can expect when the season's weeks are played, before its merit payment.
     */
    static long forecast(Career career, int club) {
        return forecast(career.money().finances().get(ClubIds.clubOf(club)).balance(), CashForecast.weeks(career, club));
    }

    private static long forecast(long balance, List<CashForecast.Week> weeks) {
        return weeks.stream().filter(w -> w.week() <= SeasonCalendar.WEEKS).reduce((_, later) -> later)
                .map(w -> w.balance() - w.merit())
                .orElse(balance);
    }

    /**
     * Pays off a bank loan now from the club's cash.
     *
     * @param index       which of {@link Report#loans()}
     * @param outstanding what the page showed as owing, so that a stale page can't pay off a different loan
     * @throws IllegalArgumentException if there's no such loan or the club hasn't the cash
     */
    public void repay(UUID clientId, int index, long outstanding) {
        Edits.edit(careers, clientId, career -> repay(career, index, outstanding));
    }

    static Career repay(Career career, int index, long outstanding) {
        int club = Edits.club(career);
        ClubFinances finances = career.money().finances().get(ClubIds.clubOf(club));
        if (index < 0 || index >= finances.loans().size()) {
            throw new IllegalArgumentException("There's no such loan");
        }
        BankLoan loan = finances.loans().get(index);
        if (loan.outstanding() != outstanding) {
            throw new IllegalArgumentException("That loan has changed since you looked: look again");
        }
        if (finances.balance() < loan.outstanding()) {
            throw new IllegalArgumentException("The club hasn't the cash to pay off "
                    + UserFinance.pounds(loan.outstanding()));
        }
        List<BankLoan> rest = new ArrayList<>(finances.loans());
        rest.remove(index);
        ClubFinances paid = finances.withLoans(rest).withLedger(finances.ledger().post(career.season(), career.week(),
                List.of(new Cash(LedgerCategory.LOAN_REPAYMENT, loan.outstanding(), "Loan paid off early"))));
        Map<Integer, ClubFinances> all = new HashMap<>(career.money().finances());
        all.put(club, paid);
        return career.withMoney(career.money().withFinances(all)).withNews(List.of(new NewsItem(career.season(),
                career.week(), "You paid off a bank loan with " + UserFinance.pounds(loan.outstanding()) + " owing")));
    }
}
