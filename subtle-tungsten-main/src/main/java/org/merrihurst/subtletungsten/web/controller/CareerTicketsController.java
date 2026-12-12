package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.league.commerce.TicketService;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

import java.util.List;
import java.util.UUID;

/**
 * The price of a ticket, with what each price would draw.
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
    public record ProjectionView(String price, int crowd, int fill, String gate, boolean current) {
    }

    /**
     * The ticket page.
     *
     * @param recentFill the share of the ground filled lately, as a percentage, if there have been crowds
     */
    record TicketsPage(CareerMoney.Menu menu, long price, String priceText, String usual, long cheapest, long dearest,
                boolean chosen, Long recentFill, List<ProjectionView> projections) {
    }

    @GetMapping("/career/tickets")
    public ModelAndView tickets(HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = visit.career().get();
        if (career.userClub().isEmpty()) {
            return new ModelAndView("redirect:/career");
        }
        TicketService.Report report = tickets.report(career);
        List<ProjectionView> projections = report.projections().stream()
                .map(p -> new ProjectionView(CareerMoney.pounds(p.price()), p.crowd(), p.fillPercent(),
                        CareerMoney.pounds(p.gate()), p.current())).toList();
        return PageModel.view("careerTickets", new TicketsPage(CareerMoney.menu(CareerMoney.Tab.TICKETS, career),
                report.price(), CareerMoney.pounds(report.price()), CareerMoney.pounds(report.usual()),
                report.cheapest(), report.dearest(), report.chosen(),
                report.recentFill() >= 0 ? Math.round(report.recentFill() * 100) : null, projections));
    }

    @PostMapping("/career/tickets")
    public ModelAndView set(@RequestParam("price") long price, HttpServletRequest request,
                            HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        CareerMoney.change(() -> tickets.set(clientId, price));
        return new ModelAndView("redirect:/career/tickets");
    }

    @PostMapping("/career/tickets/reset")
    public ModelAndView reset(HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        CareerMoney.change(() -> tickets.reset(clientId));
        return new ModelAndView("redirect:/career/tickets");
    }
}
