package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.commerce.CoachDesk;

import org.merrihurst.subtletungsten.league.commerce.StaffDesk;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.service.CareerService;
import org.merrihurst.subtletungsten.league.coaches.CoachMarket;
import org.merrihurst.subtletungsten.service.CoachService;
import org.merrihurst.subtletungsten.service.StaffService;
import org.merrihurst.subtletungsten.league.market.MarketRules;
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
 * What the club spends on its coaching, medical, youth and ground staff, what each line does, and the coaches it
 * employs.
 */
@Controller
public class CareerStaffController {

    private final ClientSession clientSession;
    private final CareerService careers;
    private final StaffService staff;
    private final CoachService coaches;

    public CareerStaffController(ClientSession clientSession, CareerService careers, StaffService staff,
                                 CoachService coaches) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.staff = staff;
        this.coaches = coaches;
    }

    /**
     * One staff line.
     *
     * @param field the name the form sends its spending by
     * @param fixed whether the line follows the coaches hired rather than being set here
     */
    public record LineView(String label, String field, long spending, String spendingText, String standard, long most,
                           List<String> effects, boolean fixed) {
    }

    public record CoachView(String name, int age, int skill, String wage, int until, String severance,
                            String effect) {
    }

    public record CandidateView(int id, String name, int age, int skill, String demand, long minimum,
                                String effect) {
    }

    /**
     * One coaching role: who holds it, and who could instead.
     */
    public record PostView(String label, String key, int usual, CoachView coach, boolean hasCoach,
                           List<CandidateView> candidates) {
    }

    /**
     * The staff page.
     *
     * @param headroom what's left of the board's wage budget, if it has set one
     */
    record StaffPage(CareerMoney.Menu menu, List<LineView> lines, String total, String standardTotal, String ceiling,
                     boolean overCeiling, String headroom, List<PostView> posts, boolean embargoed, int mostSeasons,
                     int severanceShare) {
    }

    @GetMapping("/career/staff")
    public ModelAndView staff(HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = visit.career().get();
        if (career.userBusiness().isEmpty()) {
            return new ModelAndView("redirect:/career");
        }
        StaffDesk.Report report = StaffDesk.report(career);
        boolean coached = career.coaches().employs(career.userBusiness().getAsInt());
        List<LineView> lines = report.lines().stream()
                .map(l -> new LineView(l.kind().label(), field(l.kind()), l.spending(),
                        CareerMoney.pounds(l.spending()), CareerMoney.pounds(l.standard()), l.most(), l.effects(),
                        coached && l.kind() == StaffDesk.Kind.COACHING))
                .toList();
        CoachDesk.Report coaching = CoachDesk.report(career);
        List<PostView> posts = coaching.posts().stream().map(p -> {
            CoachView coach = p.current().map(c -> new CoachView(c.name(), c.age(), c.skill(),
                    CareerMoney.pounds(p.contract().orElseThrow().annualWage()),
                    p.contract().orElseThrow().expirySeason(), CareerMoney.pounds(p.severance()), p.effect()))
                    .orElse(null);
            return new PostView(p.role().label(), p.role().name().toLowerCase(Locale.ROOT), p.usualSkill(), coach,
                    coach != null, p.pool().stream().map(c -> new CandidateView(c.coach().id(), c.coach().name(),
                    c.coach().age(), c.coach().skill(), CareerMoney.pounds(c.demand()), c.demand(), c.effect()))
                    .toList());
        }).toList();
        return PageModel.view("careerStaff", new StaffPage(CareerMoney.menu(CareerMoney.Tab.STAFF, career), lines,
                CareerMoney.pounds(report.total()), CareerMoney.pounds(report.standardTotal()),
                CareerMoney.pounds(report.ceiling()), report.total() > report.ceiling(),
                report.headroom().map(CareerMoney::pounds).orElse(null), posts, coaching.embargoed(),
                CoachMarket.MOST_SEASONS, MarketRules.SEVERANCE_SHARE));
    }

    @PostMapping("/career/staff/coach")
    public ModelAndView hire(@RequestParam("id") int id, @RequestParam("wage") long wage,
                             @RequestParam("seasons") int seasons, HttpServletRequest request,
                             HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        CareerMoney.change(() -> coaches.hire(clientId, id, wage, seasons));
        return new ModelAndView(CareerNotices.Done.COACH.redirect("/career/staff"));
    }

    private static String field(StaffDesk.Kind kind) {
        String name = kind.name().toLowerCase(Locale.ROOT);
        return kind == StaffDesk.Kind.GROUND_STAFF ? "groundStaff" : name;
    }

    @PostMapping("/career/staff")
    public ModelAndView set(@RequestParam("coaching") long coaching, @RequestParam("medical") long medical,
                            @RequestParam("youth") long youth, @RequestParam("groundStaff") long groundStaff,
                            HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        CareerMoney.change(() -> staff.set(clientId, new StaffBudget(coaching, medical, youth, groundStaff)));
        return new ModelAndView(CareerNotices.Done.STAFF.redirect("/career/staff"));
    }
}
