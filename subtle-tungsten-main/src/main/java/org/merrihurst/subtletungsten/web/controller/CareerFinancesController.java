package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.league.commerce.FinanceService;
import org.merrihurst.subtletungsten.league.commerce.Labels;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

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
    public record LoanView(int index, String principal, String repayment, int weeksLeft, String outstanding, long owing) {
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
                List<LineView> costs, boolean anyIncome, boolean anyCosts, List<LoanView> loans, boolean anyLoans) {
    }

    @GetMapping("/career/finances")
    public ModelAndView finances(HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = visit.career().get();
        if (career.userClub().isEmpty()) {
            return new ModelAndView("redirect:/career");
        }
        FinanceService.Report report = FinanceService.report(career);
        List<LineView> income = report.lines().stream().filter(l -> l.category().income()).map(this::line).toList();
        List<LineView> costs = report.lines().stream().filter(l -> !l.category().income()).map(this::line).toList();
        List<LoanView> loans = new ArrayList<>();
        for (int i = 0; i < report.loans().size(); i++) {
            var loan = report.loans().get(i);
            loans.add(new LoanView(i, CareerMoney.pounds(loan.principal()), CareerMoney.pounds(loan.repayment()),
                    loan.weeksLeft(), CareerMoney.pounds(loan.outstanding()), loan.outstanding()));
        }
        return PageModel.view("careerFinances", new FinancesPage(CareerMoney.menu(CareerMoney.Tab.FINANCES, career),
                CareerMoney.pounds(report.balance()), CareerMoney.pounds(report.overdraft()),
                CareerMoney.pounds(report.forecast()), report.forecast() < 0, CareerMoney.pounds(report.wageBill()),
                report.wageBudget().map(b -> new Budget(CareerMoney.pounds(b), report.wageBill() > b)).orElse(null),
                CareerMoney.ticketPrices(career, career.userClub().getAsInt()),
                CareerMoney.pounds(report.borrowing()), CareerMoney.pounds(report.debt()), report.season(),
                report.season() - 1, report.standing() == FinanceService.Standing.ADMINISTRATION,
                report.standing() == FinanceService.Standing.DANGER,
                report.standing() == FinanceService.Standing.OVERDRAWN, income, costs, !income.isEmpty(),
                !costs.isEmpty(), loans, !loans.isEmpty()));
    }

    private LineView line(FinanceService.Line line) {
        return new LineView(Labels.category(line.category()), CareerMoney.pounds(line.thisSeason()),
                CareerMoney.pounds(line.lastSeason()));
    }

    @PostMapping("/career/finances/repay")
    public ModelAndView repay(@RequestParam("loan") int loan, @RequestParam("owing") long owing,
                              HttpServletRequest request,
                              HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        CareerMoney.change(() -> finances.repay(clientId, loan, owing));
        return new ModelAndView("redirect:/career/finances");
    }
}
