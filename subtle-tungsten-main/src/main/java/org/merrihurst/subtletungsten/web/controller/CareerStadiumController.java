package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.league.commerce.Labels;
import org.merrihurst.subtletungsten.league.commerce.StadiumService;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * The ground: its stands and fittings, what's being built, what could be, and what the division above asks of it.
 */
@Controller
public class CareerStadiumController {

    private final ClientSession clientSession;
    private final CareerService careers;
    private final StadiumService stadium;

    public CareerStadiumController(ClientSession clientSession, CareerService careers, StadiumService stadium) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.stadium = stadium;
    }

    public record StandView(String name, String seats, boolean closed) {
    }

    public record WorkView(String what, int weeksLeft) {
    }

    public record OptionView(String key, String label, String cost, int weeks) {
    }

    public record NeedView(String what, String have, String need, boolean met) {
    }

    @GetMapping("/career/stadium")
    public ModelAndView stadium(HttpServletRequest request, HttpServletResponse response,
                                Map<String, Object> model) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = visit.career().get();
        if (career.userClub().isEmpty()) {
            return new ModelAndView("redirect:/career");
        }
        StadiumService.Report report = StadiumService.report(career);
        Ground ground = report.ground();
        CareerMoney.menu(model, CareerMoney.Tab.STADIUM, career);
        model.put("ground", ground.name());
        model.put("capacity", String.format(Locale.UK, "%,d", ground.capacity()));
        model.put("open", String.format(Locale.UK, "%,d", report.openCapacity()));
        model.put("someClosed", report.openCapacity() < ground.capacity());
        model.put("floodlights", ground.floodlights());
        model.put("pavilion", ground.pavilion());
        model.put("boxes", ground.hospitalityBoxes());
        model.put("stands", ground.stands().stream().map(s -> new StandView(s.name(),
                String.format(Locale.UK, "%,d", s.capacity()), report.works().stream().anyMatch(w ->
                        s.name().equals(w.project().stand())
                                && w.project().kind() == org.merrihurst.subtletungsten.league.finance.BuildingProject
                                .Kind.EXTEND_STAND))).toList());
        List<WorkView> works = report.works().stream()
                .map(w -> new WorkView(Labels.project(w.project()), w.weeksLeft())).toList();
        model.put("works", works);
        model.put("anyWorks", !works.isEmpty());
        model.put("target", report.target().label());
        model.put("needs", report.needs().stream()
                .map(n -> new NeedView(n.what(), n.have(), n.need(), n.met())).toList());
        model.put("options", report.options().stream().map(o -> new OptionView(o.key(), o.label(),
                CareerMoney.pounds(o.cost()), o.weeks())).toList());
        model.put("balance", CareerMoney.pounds(report.balance()));
        model.put("borrowing", CareerMoney.pounds(report.borrowingLimit()));
        model.put("embargoed", report.embargoed());
        return CareerPages.page("careerStadium", model);
    }

    @PostMapping("/career/stadium/build")
    public ModelAndView build(@RequestParam("project") String project, @RequestParam("funding") String funding,
                              HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        StadiumService.Funding how;
        try {
            how = StadiumService.Funding.valueOf(funding);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No such way to pay: " + funding);
        }
        CareerMoney.change(() -> stadium.build(clientId, project, how));
        return new ModelAndView("redirect:/career/stadium");
    }
}
