package org.merrihurst.subtletungsten.league.commerce;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.NewsItem;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.league.finance.AttendanceModel;
import org.merrihurst.subtletungsten.league.finance.BankLoan;
import org.merrihurst.subtletungsten.league.finance.Cash;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.FinanceEngine;
import org.merrihurst.subtletungsten.league.finance.Ledger;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.Sponsorship;
import org.merrihurst.subtletungsten.league.finance.Stadium;
import org.merrihurst.subtletungsten.league.finance.StaffBudget;
import org.merrihurst.subtletungsten.league.finance.TicketPrices;
import org.merrihurst.subtletungsten.league.finance.TierEconomics;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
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
    public record Line(LedgerCategory category, long thisSeason, long lastSeason) {
    }

    /**
     * @param wageBudget   the board's budget, or empty if it hasn't set one
     * @param forecast     the balance expected when the season's weeks are played
     * @param overdraft    how far into the red the club may go before it goes into administration
     * @param borrowing    how much more the club could borrow
     * @param lines        everything that has been posted, income first
     * @param loans        the bank loans, oldest first
     */
    public record Report(long balance, Standing standing, long overdraft, long wageBill, Optional<Long> wageBudget,
                         long forecast, long borrowing, long debt, List<Line> lines, List<BankLoan> loans,
                         int season) {
    }

    private static final int SEATS_PER_BOX = 10;

    private final CareerRepository careers;

    public FinanceService(CareerRepository careers) {
        this.careers = careers;
    }

    public static Report report(Career career) {
        int club = Edits.club(career);
        ClubFinances finances = career.money().finances().get(club);
        Division division = career.competition().divisions().get(club);
        TierEconomics tier = TierEconomics.of(division);
        long wages = wageBill(career, club);
        List<Line> lines = new ArrayList<>();
        for (LedgerCategory category : LedgerCategory.values()) {
            long now = finances.ledger().total(career.season(), category);
            long before = finances.ledger().total(career.season() - 1, category);
            if (now != 0 || before != 0) {
                lines.add(new Line(category, now, before));
            }
        }
        lines.sort(Comparator.comparing((Line l) -> !l.category().income())
                .thenComparing(l -> l.category().ordinal()));
        return new Report(finances.balance(), standing(finances, tier), tier.overdraft(), wages,
                career.management().targetsFor(club).map(t -> t.wageBudget()), forecast(career, club),
                FinanceEngine.borrowingLimit(finances, division), finances.debt(), lines, finances.loans(),
                career.season());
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
     * The balance the club can expect when the season is over: the steady flows of the weeks to come, and the home
     * and away days still to play at what the home days have drawn so far. It is an estimate, which cup ties and
     * signings will change.
     */
    static long forecast(Career career, int club) {
        ClubFinances finances = career.money().finances().get(club);
        Division division = career.competition().divisions().get(club);
        TierEconomics tier = TierEconomics.of(division);
        Stadium stadium = career.money().stadiums().get(club);
        int season = career.season();
        int weeks = Math.max(0, SeasonCalendar.WEEKS - Math.max(1, career.week()) + 1);
        long income = tier.centralMoney() + StaffBudget.groundsGrant(division);
        for (Sponsorship deal : career.money().sponsorships().getOrDefault(club, List.of())) {
            if (deal.activeIn(season)) {
                income += deal.annualFee();
            }
        }
        if (finances.parachute() != null) {
            income += finances.parachute().annual(season, division);
        }
        var staff = career.money().staff().get(club);
        long costs = wageBill(career, club) + FinanceEngine.upkeep(stadium.ground())
                + (staff == null ? 0 : staff.total())
                + career.groundstaff().annualWage(club);
        long steady = (income - costs) * weeks / Ledger.WEEKS;
        long loans = finances.loans().stream().mapToLong(l -> l.repayment() * Math.min(weeks, l.weeksLeft())).sum();

        TicketPrices prices = career.money().ticketPrices(club, division);
        Map<CompetitionFormat, List<Commerce.Crowd>> held = new EnumMap<>(CompetitionFormat.class);
        Map<Long, Commerce.Crowd> crowds = career.money().commerce().crowds();
        // Home days still to come in each format, whose crowds and prices differ
        Map<CompetitionFormat, Integer> homeDays = new EnumMap<>(CompetitionFormat.class);
        int awayDays = 0;
        for (Fixture fixture : career.competition().fixtures()) {
            if (fixture.isCup() || fixture.neutralVenue() || !fixture.involves(club)) {
                continue;
            }
            int days = fixture.format() == CompetitionFormat.FOUR_DAY ? 3 : 1;
            if (fixture.week() >= Math.max(1, career.week())) {
                if (fixture.homeClubId() == club) {
                    homeDays.merge(fixture.format(), days, Integer::sum);
                } else {
                    awayDays += days;
                }
            } else if (fixture.homeClubId() == club && crowds.containsKey(fixture.id())) {
                held.computeIfAbsent(fixture.format(), _ -> new ArrayList<>()).add(crowds.get(fixture.id()));
            }
        }
        // A format's crowds so far; failing those, the other formats' crowds as a T20 would have drawn them, scaled to
        // what this format draws; or a guess before any
        OptionalDouble asT20 = held.entrySet().stream().flatMapToDouble(e -> e.getValue().stream()
                .mapToDouble(c -> c.crowd() / AttendanceModel.formatDraw(e.getKey()))).average();
        long gates = 0;
        for (var entry : homeDays.entrySet()) {
            CompetitionFormat format = entry.getKey();
            double guess = asT20.isPresent()
                    ? Math.min(stadium.openCapacity(), asT20.getAsDouble() * AttendanceModel.formatDraw(format))
                    : stadium.openCapacity() * 0.55;
            double crowd = held.getOrDefault(format, List.of()).stream().mapToInt(Commerce.Crowd::crowd)
                    .average().orElse(guess);
            double fill = stadium.openCapacity() == 0 ? 0 : Math.min(1, crowd / stadium.openCapacity());
            long box = Math.round(stadium.ground().hospitalityBoxes() * SEATS_PER_BOX * (0.3 + 0.7 * fill))
                    * tier.boxSeatPrice();
            gates += entry.getValue()
                    * (Math.round(crowd * (prices.price(entry.getKey()) + tier.cateringPerHead())) + box);
        }
        return finances.balance() + steady - loans + gates - awayDays * tier.awayTrip();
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
        ClubFinances finances = career.money().finances().get(club);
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
