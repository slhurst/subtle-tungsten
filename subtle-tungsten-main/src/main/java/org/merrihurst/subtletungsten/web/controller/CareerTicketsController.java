package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.league.commerce.TicketService;
import org.merrihurst.subtletungsten.league.finance.TicketPrices;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

import java.util.List;
import java.util.UUID;

/**
 * The price of a ticket in each format, with what each price would draw.
 */
@Controller
public class CareerTicketsController {

    private final ClientSession clientSession;
    private final CareerService careers;
    private final TicketService tickets;

    public CareerTicketsController(ClientSession clientSession, CareerService careers, TicketService tickets) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.tickets = tickets;
    }

    /**
     * A price and its expected crowd.
     */
    public record ProjectionView(String price, int buying, int crowd, int fill, int sellOut, String gate,
                                 boolean current, boolean best) {
    }

    /**
     * One format's price, with what each price would draw.
     *
     * @param field  the name the form sends its price by
     * @param sample the day its projections are for
     */
    public record FormatView(String label, String field, long price, String priceText, String usual, long cheapest,
                             long dearest, long best, String bestText, int interested, String sample,
                             List<ProjectionView> projections) {
    }

    /**
     * The ticket page.
     *
     * @param recentFill the share of the ground filled lately, as a percentage, if there have been crowds
     */
    record TicketsPage(CareerMoney.Menu menu, List<FormatView> formats, boolean chosen, Long recentFill) {
    }

    @GetMapping("/career/tickets")
    public ModelAndView tickets(HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = visit.career().get();
        if (career.userBusiness().isEmpty()) {
            return new ModelAndView("redirect:/career");
        }
        TicketService.Report report = tickets.report(career);
        List<FormatView> formats = report.formats().stream().map(CareerTicketsController::format).toList();
        return PageModel.view("careerTickets", new TicketsPage(CareerMoney.menu(CareerMoney.Tab.TICKETS, career),
                formats, report.chosen(),
                report.recentFill() >= 0 ? Math.round(report.recentFill() * 100) : null));
    }

    private static FormatView format(TicketService.FormatReport format) {
        List<ProjectionView> projections = format.projections().stream()
                .map(p -> new ProjectionView(CareerMoney.pounds(p.price()), p.buyingPercent(), p.crowd(),
                        p.fillPercent(), p.sellOutPercent(), CareerMoney.pounds(p.gate()), p.current(), p.best()))
                .toList();
        String sample = switch (format.format()) {
            case FOUR_DAY -> "the first day of a four-day match in midweek";
            case ONE_DAY -> "a Sunday one-day match";
            case T20 -> "a Saturday T20";
        };
        return new FormatView(TicketService.label(format.format()), field(format.format()), format.price(),
                CareerMoney.pounds(format.price()), CareerMoney.pounds(format.usual()), format.cheapest(),
                format.dearest(), format.best(), CareerMoney.pounds(format.best()), format.interested(), sample,
                projections);
    }

    private static String field(CompetitionFormat format) {
        return switch (format) {
            case FOUR_DAY -> "fourDay";
            case ONE_DAY -> "oneDay";
            case T20 -> "t20";
        };
    }

    @PostMapping("/career/tickets")
    public ModelAndView set(@RequestParam("fourDay") long fourDay, @RequestParam("oneDay") long oneDay,
                            @RequestParam("t20") long t20, HttpServletRequest request,
                            HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        CareerMoney.change(() -> tickets.set(clientId, new TicketPrices(fourDay, oneDay, t20)));
        return new ModelAndView(CareerNotices.Done.TICKETS.redirect("/career/tickets"));
    }

    @PostMapping("/career/tickets/reset")
    public ModelAndView reset(HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        CareerMoney.change(() -> tickets.reset(clientId));
        return new ModelAndView(CareerNotices.Done.TICKETS_RESET.redirect("/career/tickets"));
    }
}
