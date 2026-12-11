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
import java.util.Map;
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

    @GetMapping("/career/finances")
    public ModelAndView finances(HttpServletRequest request, HttpServletResponse response,
                                 Map<String, Object> model) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = visit.career().get();
        if (career.userClub().isEmpty()) {
            return new ModelAndView("redirect:/career");
        }
        FinanceService.Report report = FinanceService.report(career);
        CareerMoney.menu(model, CareerMoney.Tab.FINANCES, career);
        model.put("balance", CareerMoney.pounds(report.balance()));
        model.put("overdraft", CareerMoney.pounds(report.overdraft()));
        model.put("forecast", CareerMoney.pounds(report.forecast()));
        model.put("forecastNegative", report.forecast() < 0);
        model.put("wageBill", CareerMoney.pounds(report.wageBill()));
        report.wageBudget().ifPresent(budget -> {
            model.put("wageBudget", CareerMoney.pounds(budget));
            model.put("overBudget", report.wageBill() > budget);
        });
        model.put("borrowing", CareerMoney.pounds(report.borrowing()));
        model.put("debt", CareerMoney.pounds(report.debt()));
        model.put("seasonNow", report.season());
        model.put("seasonBefore", report.season() - 1);
        model.put("administration", report.standing() == FinanceService.Standing.ADMINISTRATION);
        model.put("danger", report.standing() == FinanceService.Standing.DANGER);
        model.put("overdrawn", report.standing() == FinanceService.Standing.OVERDRAWN);
        List<LineView> income = report.lines().stream().filter(l -> l.category().income()).map(this::line).toList();
        List<LineView> costs = report.lines().stream().filter(l -> !l.category().income()).map(this::line).toList();
        model.put("income", income);
        model.put("costs", costs);
        model.put("anyIncome", !income.isEmpty());
        model.put("anyCosts", !costs.isEmpty());
        List<LoanView> loans = new ArrayList<>();
        for (int i = 0; i < report.loans().size(); i++) {
            var loan = report.loans().get(i);
            loans.add(new LoanView(i, CareerMoney.pounds(loan.principal()), CareerMoney.pounds(loan.repayment()),
                    loan.weeksLeft(), CareerMoney.pounds(loan.outstanding()), loan.outstanding()));
        }
        model.put("loans", loans);
        model.put("anyLoans", !loans.isEmpty());
        return CareerPages.page("careerFinances", model);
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
