package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.commerce.FinanceDesk;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.commerce.CashForecast;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.league.finance.Ledger;
import org.merrihurst.subtletungsten.league.finance.BankLoan;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.LedgerLine;
import org.merrihurst.subtletungsten.league.finance.SeasonSummary;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.service.CareerService;
import org.merrihurst.subtletungsten.service.FinanceService;
import org.merrihurst.subtletungsten.league.commerce.Labels;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.ToLongFunction;

/**
 * The club's finances: the balance, what's come in and gone out, the wage bill against the board's budget, the forecast
 * and the bank loans.
 */
@Controller
public class CareerFinancesController {

    private final ClientSession clientSession;
    private final CareerService careers;
    private final FinanceService finances;

    public CareerFinancesController(ClientSession clientSession, CareerService careers, FinanceService finances) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.finances = finances;
    }

    /**
     * A kind of money in the ledger, in pounds as text; costs are negative.
     */
    public record LineView(String category, String thisSeason, String lastSeason) {
    }

    /**
     * A bank loan.
     */
    public record LoanView(int index, String principal, String repayment, int weeksLeft, String outstanding, long owing,
                           String rate, String weeklyInterest, String interestToCome) {
    }

    /**
     * A column of the profit and loss: a week's, or a season's. A negative result is a loss.
     */
    public record PeriodView(String label, String income, String costs, String profit, boolean loss,
                             String buildingAndLoans, String change) {
    }

    /**
     * A season's money, with each kind of it, for the history.
     */
    public record SeasonView(int season, String income, String costs, String profit, boolean loss,
                             String buildingAndLoans, String closing, List<KindView> kinds) {
    }

    public record KindView(String category, String amount) {
    }

    /**
     * A week or a run of weeks to come, and the balance expected after it.
     */
    public record DueView(String when, String gates, String grants, String sponsors, String merit, String wages,
                          String running, String loans, String balance, boolean breach) {
    }

    /**
     * What's due before next season, and the least the club expects to have in the bank on the way.
     *
     * @param chart the balance week by week, drawn, if there are weeks to come
     */
    record Upcoming(List<DueView> upcoming, boolean anyUpcoming, String lowBalance, String lowWhen, String headroom,
                    boolean breach, BalanceChart chart) implements PageModel.Part {
    }

    /**
     * The wage budget the board has set, if it has, and whether the wage bill is over it.
     */
    record Budget(String wageBudget, boolean overBudget) implements PageModel.Part {
    }

    /**
     * The finances page.
     *
     * @param budget the board's wage budget, if it has set one
     */
    record FinancesPage(CareerMoney.Menu menu, String balance, String overdraft, String forecast, boolean forecastNegative,
                String wageBill, Budget budget, String ticketPrices, String borrowing, String debt, int seasonNow, int seasonBefore,
                boolean administration, boolean danger, boolean overdrawn, List<LineView> income,
                List<LineView> costs, boolean anyIncome, boolean anyCosts, List<LoanView> loans, boolean anyLoans,
                Upcoming due, String spring, String loanRate, String interestSeason,
                String interestToCome, List<PeriodView> periods, List<SeasonView> history, boolean anyHistory,
                String insolvency) {
    }

    @GetMapping("/career/finances")
    public ModelAndView finances(HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = visit.career().get();
        if (career.userBusiness().isEmpty()) {
            return new ModelAndView("redirect:/career");
        }
        FinanceDesk.Report report = FinanceDesk.report(career);
        List<LineView> income = report.lines().stream().filter(l -> l.category().income()).map(this::line).toList();
        List<LineView> costs = report.lines().stream().filter(l -> !l.category().income()).map(this::line).toList();
        List<LoanView> loans = new ArrayList<>();
        for (int i = 0; i < report.loans().size(); i++) {
            var loan = report.loans().get(i);
            loans.add(new LoanView(i, CareerMoney.pounds(loan.principal()), CareerMoney.pounds(loan.repayment()),
                    loan.weeksLeft(), CareerMoney.pounds(loan.outstanding()), loan.outstanding(),
                    CareerMoney.percent(loan.rate()), CareerMoney.pounds(loan.interestDue()),
                    CareerMoney.pounds(loan.interestToCome())));
        }
        List<PeriodView> periods = new ArrayList<>();
        report.week().ifPresent(w -> periods.add(period("Week " + w.week() + ", " + w.totals().season(),
                w.totals())));
        periods.add(period(report.season() + " so far", season(report, report.season())));
        periods.add(period(String.valueOf(report.season() - 1), season(report, report.season() - 1)));
        List<SeasonView> history = report.seasons().reversed().stream().map(this::history).toList();
        return PageModel.view("careerFinances", new FinancesPage(CareerMoney.menu(CareerMoney.Tab.FINANCES, career),
                CareerMoney.pounds(report.balance()), CareerMoney.pounds(report.overdraft()),
                CareerMoney.pounds(report.forecast()), report.forecast() < 0, CareerMoney.pounds(report.wageBill()),
                report.wageBudget().map(b -> new Budget(CareerMoney.pounds(b), report.wageBill() > b)).orElse(null),
                CareerMoney.ticketPrices(career, career.userBusiness().getAsInt()),
                CareerMoney.pounds(report.borrowing()), CareerMoney.pounds(report.debt()), report.season(),
                report.season() - 1, report.standing() == FinanceDesk.Standing.ADMINISTRATION,
                report.standing() == FinanceDesk.Standing.DANGER,
                report.standing() == FinanceDesk.Standing.OVERDRAWN, income, costs, !income.isEmpty(),
                !costs.isEmpty(), loans, !loans.isEmpty(), upcoming(report),
                CareerMoney.pounds(report.spring()), CareerMoney.percent(BankLoan.ANNUAL_RATE),
                CareerMoney.pounds(-season(report, report.season()).totals()
                        .getOrDefault(LedgerCategory.LOAN_INTEREST, 0L)),
                CareerMoney.pounds(report.loans().stream().mapToLong(BankLoan::interestToCome).sum()), periods,
                history, !history.isEmpty(),
                report.insolvency().map(MoneyAlerts::explain).orElse(null)));
    }

    private static Upcoming upcoming(FinanceDesk.Report report) {
        List<CashForecast.Week> weeks = report.upcoming();
        List<DueView> rows = new ArrayList<>();
        int from = 0;
        while (from < weeks.size()) {
            int first = weeks.get(from).week();
            // The next week by itself, then about a month at a time, ending with the season and then the winter
            int last = from == 0 ? first
                    : Math.min(first + (first > SeasonCalendar.WEEKS ? 13 : 3),
                    first > SeasonCalendar.WEEKS ? Ledger.WEEKS : SeasonCalendar.WEEKS);
            int to = from + last - first + 1;
            rows.add(due(weeks.subList(from, to), report.overdraft()));
            from = to;
        }
        return report.lowPoint().map(low -> new Upcoming(rows, true, CareerMoney.pounds(low.balance()),
                        when(low.week()), CareerMoney.pounds(low.balance() + report.overdraft()),
                        low.balance() < -report.overdraft(),
                        weeks.isEmpty() ? null : BalanceChart.of(weeks, report.overdraft())))
                .orElseGet(() -> new Upcoming(rows, false, "", "", "", false, null));
    }

    private static DueView due(List<CashForecast.Week> weeks, long overdraft) {
        int first = weeks.getFirst().week();
        int last = weeks.getLast().week();
        String span = first == last ? "Week " + first : "Weeks " + first + " to " + last;
        long balance = weeks.getLast().balance();
        return new DueView(first > SeasonCalendar.WEEKS ? span + " (winter)" : span,
                total(weeks, CashForecast.Week::gates), total(weeks, CashForecast.Week::income),
                total(weeks, CashForecast.Week::sponsors), total(weeks, CashForecast.Week::merit),
                total(weeks, w -> -w.wages()), total(weeks, w -> -w.running() - w.travel()),
                total(weeks, w -> -w.loans()), CareerMoney.pounds(balance), balance < -overdraft);
    }

    private static String total(List<CashForecast.Week> weeks, ToLongFunction<CashForecast.Week> of) {
        return CareerMoney.pounds(weeks.stream().mapToLong(of).sum());
    }

    private static String when(int week) {
        return week > SeasonCalendar.WEEKS ? "week " + week + ", in the winter" : "week " + week;
    }

    private static SeasonSummary season(FinanceDesk.Report report, int season) {
        return report.seasons().stream().filter(s -> s.season() == season).findFirst()
                .orElseGet(() -> new SeasonSummary(season, Map.of(), 0));
    }

    private PeriodView period(String label, SeasonSummary s) {
        return new PeriodView(label, CareerMoney.pounds(s.income()), CareerMoney.pounds(s.costs()),
                CareerMoney.pounds(s.profit()), s.profit() < 0, CareerMoney.pounds(s.buildingAndLoans()),
                CareerMoney.pounds(s.change()));
    }

    private SeasonView history(SeasonSummary s) {
        List<KindView> kinds = s.totals().keySet().stream()
                .sorted(LedgerLine.ORDER)
                .filter(c -> s.totals().get(c) != 0)
                .map(c -> new KindView(Labels.category(c), CareerMoney.pounds(s.totals().get(c))))
                .toList();
        return new SeasonView(s.season(), CareerMoney.pounds(s.income()), CareerMoney.pounds(s.costs()),
                CareerMoney.pounds(s.profit()), s.profit() < 0, CareerMoney.pounds(s.buildingAndLoans()),
                CareerMoney.pounds(s.closingBalance()), kinds);
    }

    private LineView line(FinanceDesk.Line line) {
        return new LineView(Labels.category(line.category()), CareerMoney.pounds(line.thisSeason()),
                CareerMoney.pounds(line.lastSeason()));
    }

    @PostMapping("/career/finances/repay")
    public ModelAndView repay(@RequestParam("loan") int loan, @RequestParam("owing") long owing,
                              HttpServletRequest request,
                              HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        CareerMoney.change(() -> finances.repay(clientId, loan, owing));
        return new ModelAndView(CareerNotices.Done.REPAID.redirect("/career/finances"));
    }
}
