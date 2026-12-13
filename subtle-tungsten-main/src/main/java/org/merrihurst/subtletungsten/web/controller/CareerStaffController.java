package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.league.commerce.StaffService;
import org.merrihurst.subtletungsten.league.finance.StaffBudget;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * What the club spends on its coaching, medical, youth and ground staff, and what each line does.
 */
@Controller
public class CareerStaffController {

    private final ClientSession clientSession;
    private final CareerService careers;
    private final StaffService staff;

    public CareerStaffController(ClientSession clientSession, CareerService careers, StaffService staff) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.staff = staff;
    }

    /**
     * One staff line.
     *
     * @param field the name the form sends its spending by
     */
    public record LineView(String label, String field, long spending, String spendingText, String standard, long most,
                           List<String> effects) {
    }

    /**
     * The staff page.
     *
     * @param headroom what's left of the board's wage budget, if it has set one
     */
    record StaffPage(CareerMoney.Menu menu, List<LineView> lines, String total, String standardTotal, String ceiling,
                     boolean overCeiling, String headroom) {
    }

    @GetMapping("/career/staff")
    public ModelAndView staff(HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = visit.career().get();
        if (career.userClub().isEmpty()) {
            return new ModelAndView("redirect:/career");
        }
        StaffService.Report report = staff.report(career);
        List<LineView> lines = report.lines().stream()
                .map(l -> new LineView(l.kind().label(), field(l.kind()), l.spending(),
                        CareerMoney.pounds(l.spending()), CareerMoney.pounds(l.standard()), l.most(), l.effects()))
                .toList();
        return PageModel.view("careerStaff", new StaffPage(CareerMoney.menu(CareerMoney.Tab.STAFF, career), lines,
                CareerMoney.pounds(report.total()), CareerMoney.pounds(report.standardTotal()),
                CareerMoney.pounds(report.ceiling()), report.total() > report.ceiling(),
                report.headroom().map(CareerMoney::pounds).orElse(null)));
    }

    private static String field(StaffService.Kind kind) {
        String name = kind.name().toLowerCase(Locale.ROOT);
        return kind == StaffService.Kind.GROUND_STAFF ? "groundStaff" : name;
    }

    @PostMapping("/career/staff")
    public ModelAndView set(@RequestParam("coaching") long coaching, @RequestParam("medical") long medical,
                            @RequestParam("youth") long youth, @RequestParam("groundStaff") long groundStaff,
                            HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        CareerMoney.change(() -> staff.set(clientId, new StaffBudget(coaching, medical, youth, groundStaff)));
        return new ModelAndView("redirect:/career/staff");
    }
}
