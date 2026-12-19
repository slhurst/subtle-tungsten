package org.merrihurst.subtletungsten.league.commerce;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.league.finance.AttendanceModel;
import org.merrihurst.subtletungsten.league.finance.BankLoan;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.Concessions;
import org.merrihurst.subtletungsten.league.finance.FinanceEngine;
import org.merrihurst.subtletungsten.league.finance.Ledger;
import org.merrihurst.subtletungsten.league.finance.Popularity;
import org.merrihurst.subtletungsten.league.finance.Sponsorship;
import org.merrihurst.subtletungsten.league.finance.Stadium;
import org.merrihurst.subtletungsten.league.finance.StaffBudget;
import org.merrihurst.subtletungsten.league.finance.TicketPrices;
import org.merrihurst.subtletungsten.league.finance.TierEconomics;
import org.merrihurst.subtletungsten.league.groundspeople.Groundstaff;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.TreeMap;

/**
 * What's due in and out of the user's club, week by week, from now until the next season starts: the steady flows as
 * the books will post them, the home and away days still to play at what the home days have drawn so far, and the
 * season's merit payment as for a mid-table finish. It's an estimate, which cup ties and signings will change.
 */
public final class CashForecast {

    private static final int SEATS_PER_BOX = 10;

    private CashForecast() {
    }

    /**
     * A week to come; costs are positive sums.
     *
     * @param week    from 1 to {@link Ledger#WEEKS}, those past the season's being the winter's
     * @param gates   the home days' gates, concessions and hospitality
     * @param income  central money, the grounds grant and any parachute payment
     * @param running staff, groundsperson and ground upkeep
     * @param loans   bank loan instalments, interest and all
     * @param balance the balance expected after the week
     */
    public record Week(int week, long gates, long income, long sponsors, long merit, long wages, long running,
                       long loans, long travel, long balance) {
    }

    /**
     * @return the weeks still to be settled this money year, in order
     */
    public static List<Week> weeks(Career career, int club) {
        ClubFinances finances = career.money().finances().get(ClubIds.clubOf(club));
        Division division = career.competition().divisions().get(club);
        TierEconomics tier = TierEconomics.of(division);
        int season = career.season();
        long central = tier.centralMoney();
        long grant = StaffBudget.groundsGrant(division);
        long parachute = finances.parachute() == null ? 0 : finances.parachute().annual(season, division);
        List<Long> deals = career.money().sponsorships().getOrDefault(club, List.of()).stream()
                .filter(d -> d.activeIn(season)).map(Sponsorship::annualFee).toList();
        long wages = wageBill(career, club);
        var staff = career.money().staff().get(club);
        List<Long> running = new ArrayList<>();
        if (staff != null) {
            running.addAll(List.of(staff.coaching(), staff.medical(), staff.youth(), staff.groundStaff()));
        }
        running.add(career.extension(Groundstaff.EXTENSION).annualWage(club));
        running.add(FinanceEngine.upkeep(career.money().stadiums().get(club).ground()));
        long clubs = career.competition().divisions().values().stream().filter(d -> d == division).count();

        int first = Math.max(1, career.week());
        Map<Integer, Long> gates = new HashMap<>();
        Map<Integer, Long> travel = new HashMap<>();
        matchDays(career, club, first, gates, travel);

        List<BankLoan> loans = new ArrayList<>(finances.loans());
        List<Week> weeks = new ArrayList<>();
        long balance = finances.balance();
        for (int week = first; week <= Ledger.WEEKS; week++) {
            int w = week;
            long sponsors = deals.stream().mapToLong(d -> Ledger.weeklyShare(d, w)).sum();
            long income = Ledger.weeklyShare(central, week) + Ledger.weeklyShare(grant, week)
                    + Ledger.weeklyShare(parachute, week);
            // The season's merit payment comes with its last week, or at the turn of the year if that's been played
            long merit = week == Math.max(SeasonCalendar.WEEKS, first) ? tier.meritStep() * (clubs - 1) / 2 : 0;
            long wage = Ledger.weeklyShare(wages, week);
            long run = running.stream().mapToLong(r -> Ledger.weeklyShare(r, w)).sum();
            long instalments = loans.stream().mapToLong(BankLoan::due).sum();
            loans = new ArrayList<>(loans.stream().map(BankLoan::paid).filter(l -> !l.repaid()).toList());
            long gate = gates.getOrDefault(week, 0L);
            long away = travel.getOrDefault(week, 0L);
            balance += gate + income + sponsors + merit - wage - run - instalments - away;
            weeks.add(new Week(week, gate, income, sponsors, merit, wage, run, instalments, away, balance));
        }
        return weeks;
    }

    private static void matchDays(Career career, int club, int first, Map<Integer, Long> gates,
                                  Map<Integer, Long> travel) {
        Division division = career.competition().divisions().get(club);
        TierEconomics tier = TierEconomics.of(division);
        Stadium stadium = career.money().stadiums().get(club);
        TicketPrices prices = career.money().ticketPrices(club, division);
        Concessions spend = Concessions.of(division,
                career.money().popularity().getOrDefault(club, Popularity.ORDINARY),
                career.money().sponsorships().getOrDefault(club, List.of()), career.season());
        Map<CompetitionFormat, List<Commerce.Crowd>> held = new TreeMap<>();
        Map<Long, Commerce.Crowd> crowds = career.money().commerce().crowds();
        List<Fixture> toCome = new ArrayList<>();
        for (Fixture fixture : career.competition().fixtures()) {
            if (fixture.isCup() || fixture.neutralVenue() || !fixture.involves(club)) {
                continue;
            }
            if (fixture.week() >= first) {
                toCome.add(fixture);
            } else if (career.sport().structure().hosts(fixture, club) && crowds.containsKey(fixture.id())) {
                held.computeIfAbsent(fixture.format(), _ -> new ArrayList<>()).add(crowds.get(fixture.id()));
            }
        }
        // A format's crowds so far; failing those, the other formats' crowds as a T20 would have drawn them, scaled to
        // what this format draws; or a guess before any
        OptionalDouble asT20 = held.entrySet().stream().flatMapToDouble(e -> e.getValue().stream()
                .mapToDouble(c -> c.crowd() / AttendanceModel.formatDraw(e.getKey()))).average();
        for (Fixture fixture : toCome) {
            CompetitionFormat format = fixture.format();
            // A trip's nights: one for a day's event, and one fewer than its days for a longer one
            int days = Math.max(1, format.traits().days() - 1);
            if (!career.sport().structure().hosts(fixture, club)) {
                travel.merge(fixture.week(), days * tier.trip(), Long::sum);
                continue;
            }
            double guess = asT20.isPresent()
                    ? Math.min(stadium.openCapacity(), asT20.getAsDouble() * AttendanceModel.formatDraw(format))
                    : stadium.openCapacity() * 0.55;
            double crowd = held.getOrDefault(format, List.of()).stream().mapToInt(Commerce.Crowd::crowd)
                    .average().orElse(guess);
            double fill = stadium.openCapacity() == 0 ? 0 : Math.min(1, crowd / stadium.openCapacity());
            long box = Math.round(stadium.ground().hospitalityBoxes() * SEATS_PER_BOX * (0.3 + 0.7 * fill))
                    * tier.boxSeatPrice();
            gates.merge(fixture.week(),
                    days * (Math.round(crowd * (prices.price(format) + spend.perHead(format))) + box), Long::sum);
        }
    }

    /**
     * @return what the club pays its players a year, on the contracts it has now
     */
    public static long wageBill(Career career, int club) {
        return career.market().contracts().stream().filter(c -> c.clubId() == club)
                .mapToLong(Contract::annualWage).sum();
    }
}
