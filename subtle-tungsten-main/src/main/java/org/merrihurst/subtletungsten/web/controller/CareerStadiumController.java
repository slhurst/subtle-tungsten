package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.cricket.StadiumDesk;

import org.merrihurst.subtletungsten.league.cricket.GroundstaffDesk;

import org.merrihurst.career.commerce.TicketDesk;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.engine.TimeOfYear;
import org.merrihurst.subtletungsten.engine.ball.GroundCondition;
import org.merrihurst.career.Career;
import org.merrihurst.subtletungsten.model.ground.CricketGround;
import org.merrihurst.subtletungsten.model.pitch.Groundsperson;
import org.merrihurst.subtletungsten.service.CareerService;
import org.merrihurst.subtletungsten.service.GroundstaffService;
import org.merrihurst.career.commerce.Labels;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.service.StadiumService;
import org.merrihurst.career.finance.BankLoan;
import org.merrihurst.career.finance.BuildingPlan;
import org.merrihurst.career.finance.BuildingProject;
import org.merrihurst.subtletungsten.league.cricket.groundspeople.GroundspersonMarket;
import org.merrihurst.career.market.MarketRules;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Ground;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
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
import java.util.TreeMap;
import java.util.UUID;

/**
 * The ground: its stands and fittings, what's being built, what could be, what the division above asks of it, and the
 * head groundsperson who prepares its pitches.
 */
@Controller
public class CareerStadiumController {

    private final ClientSession clientSession;
    private final CareerService careers;
    private final StadiumService stadium;
    private final GroundstaffService groundstaff;

    public CareerStadiumController(ClientSession clientSession, CareerService careers, StadiumService stadium,
                                   GroundstaffService groundstaff) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.stadium = stadium;
        this.groundstaff = groundstaff;
    }

    public record StandView(String name, String seats, boolean closed) {
    }

    public record WorkView(String what, int weeksLeft) {
    }

    public record OptionView(String key, String label, String cost, int weeks, String interest) {
    }

    public record NeedView(String what, String have, String need, boolean met) {
    }

    public record HeadView(String name, int age, int skill, String specialism, String wage, int until,
                           String severance, String record) {
    }

    public record ChoiceView(String value, String label, boolean selected) {
    }

    public record StandingView(String format, String label, List<ChoiceView> choices) {
    }

    public record CandidateView(int id, String name, int age, int skill, String specialism, String demand,
                                long minimum, String record) {
    }

    /**
     * The stadium page: the ground, the work under way, what the next division needs, and what could be built.
     */
    record StadiumPage(CareerMoney.Menu menu, String ground, String boundary, String leaning, String capacity,
                String open, boolean someClosed, boolean floodlights, int pavilion, int boxes, List<StandView> stands, List<WorkView> works,
                boolean anyWorks, String target, List<NeedView> needs, List<OptionView> options, String loanRate, String balance,
                String borrowing, boolean embargoed, HeadView head, boolean hasHead,
                List<CandidateView> groundspeople, int mostSeasons, int severanceShare,
                List<StandingView> standing, String beyondBest) {
    }

    /**
     * @return what the next standard of a pavilion already at the graded best would cost and do, or null for one below
     * it, whose next standard grading may ask for
     */
    static String beyondBest(int pavilion) {
        if (pavilion < BuildingProject.BEST_FACILITIES) {
            return null;
        }
        long upkeep = BuildingProject.upkeepBeyondBest(pavilion + 1) - BuildingProject.upkeepBeyondBest(pavilion);
        return "No ground grading asks for a better pavilion than yours. Raising it again costs "
                + CareerMoney.pounds(BuildingProject.facilities().cost(pavilion)) + " and " + CareerMoney.pounds(upkeep)
                + " a year more to keep up, and brings your players on half as much as the last standard did.";
    }

    @GetMapping("/career/stadium")
    public ModelAndView stadium(HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = visit.career().get();
        if (career.userBusiness().isEmpty()) {
            return new ModelAndView("redirect:/career");
        }
        StadiumDesk.Report report = StadiumDesk.report(career);
        Ground ground = report.ground();
        List<StandView> stands = ground.stands().stream().map(s -> new StandView(s.name(),
                String.format(Locale.UK, "%,d", s.capacity()), report.works().stream().anyMatch(w ->
                        s.name().equals(w.project().stand())
                                && w.project().kind() == BuildingProject.Kind.EXTEND_STAND))).toList();
        GroundstaffDesk.Report staff = GroundstaffDesk.report(career);
        HeadView head = staff.current().map(p -> new HeadView(p.name(), p.age(), p.skill(), specialism(p),
                CareerMoney.pounds(staff.contract().orElseThrow().annualWage()),
                staff.contract().orElseThrow().expirySeason(), CareerMoney.pounds(staff.severance()), record(p)))
                .orElse(null);
        List<CandidateView> candidates = staff.pool().stream().map(c -> new CandidateView(c.person().id(),
                c.person().name(), c.person().age(), c.person().skill(), specialism(c.person()),
                CareerMoney.pounds(c.demand()), c.demand(), record(c.person()))).toList();
        List<WorkView> works = report.works().stream()
                .map(w -> new WorkView(Labels.project(w.project(), career.sport().glossary()), w.weeksLeft())).toList();
        return PageModel.view("careerStadium", new StadiumPage(CareerMoney.menu(CareerMoney.Tab.STADIUM, career),
                ground.name(), GroundCondition.dimensions(CricketGround.of(ground).boundary()),
                pitches(CricketGround.of(ground).pitchLeaning()).toLowerCase(Locale.UK),
                String.format(Locale.UK, "%,d", ground.capacity()),
                String.format(Locale.UK, "%,d", report.openCapacity()), report.openCapacity() < ground.capacity(),
                ground.floodlights(), ground.facilities(), ground.hospitalityBoxes(), stands, works, !works.isEmpty(),
                report.target().label(), report.needs().stream()
                        .map(n -> new NeedView(n.what(), n.have(), n.need(), n.met())).toList(),
                report.options().stream().map(o -> new OptionView(o.key(), o.label(), CareerMoney.pounds(o.cost()),
                        o.weeks(), CareerMoney.pounds(BankLoan.of(o.cost(), BuildingPlan.LOAN_YEARS).interestToCome())))
                        .toList(),
                CareerMoney.percent(BankLoan.ANNUAL_RATE), CareerMoney.pounds(report.balance()), CareerMoney.pounds(report.borrowingLimit()),
                report.embargoed(), head, head != null, candidates, GroundspersonMarket.MOST_SEASONS,
                MarketRules.SEVERANCE_SHARE, CricketFormats.ALL.stream()
                        .map(f -> new StandingView(f.name(), TicketDesk.label(f),
                                choices(staff.standing().get(f), "As it comes"))).toList(),
                beyondBest(ground.facilities())));
    }

    /**
     * @param chosen the type asked for, or {@code null} for none
     * @param none   what asking for none is called
     */
    static List<ChoiceView> choices(PitchType chosen, String none) {
        return choices(chosen, none, TimeOfYear.UNKNOWN);
    }

    /**
     * As {@link #choices(PitchType, String)}, saying which pitches the time of year makes easier or harder to prepare.
     */
    static List<ChoiceView> choices(PitchType chosen, String none, TimeOfYear time) {
        List<ChoiceView> choices = new java.util.ArrayList<>();
        choices.add(new ChoiceView("", none, chosen == null));
        for (PitchType type : PitchType.values()) {
            choices.add(new ChoiceView(type.name(), pitch(type) + ease(type, time), type == chosen));
        }
        return choices;
    }

    private static String ease(PitchType type, TimeOfYear time) {
        return time.helps(type) ? " (easier in " + time.label() + ")"
                : time.hinders(type) ? " (harder in " + time.label() + ")" : "";
    }

    /**
     * @return the type a form sent, or {@code null} for none
     */
    static PitchType pitchType(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return PitchType.valueOf(value);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No such pitch: " + value);
        }
    }

    static String pitch(PitchType type) {
        return switch (type) {
            case BALANCED -> "A balanced pitch";
            case GREEN_SEAMER -> "A green seamer";
            case DUSTBOWL -> "A dustbowl";
            case ROAD -> "A road";
        };
    }

    @PostMapping("/career/stadium/pitches")
    public ModelAndView askStanding(@RequestParam Map<String, String> form, HttpServletRequest request,
                                    HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        Map<CompetitionFormat, PitchType> asked = new TreeMap<>();
        for (CompetitionFormat format : CricketFormats.ALL) {
            PitchType type = pitchType(form.get(format.name()));
            if (type != null) {
                asked.put(format, type);
            }
        }
        CareerMoney.change(() -> groundstaff.askStanding(clientId, asked));
        return new ModelAndView(CareerNotices.Done.PITCHES.redirect("/career/stadium"));
    }

    private static String specialism(Groundsperson person) {
        return person.specialism().map(CareerStadiumController::pitches).orElse("None");
    }

    static String pitches(PitchType type) {
        return switch (type) {
            case BALANCED -> "Balanced pitches";
            case GREEN_SEAMER -> "Green seamers";
            case DUSTBOWL -> "Dustbowls";
            case ROAD -> "Roads";
        };
    }

    static String record(Groundsperson person) {
        Groundsperson.PitchRecord record = person.record();
        if (record.pitches() == 0) {
            return "No pitches yet";
        }
        String pitches = record.pitches() + (record.pitches() == 1 ? " pitch" : " pitches");
        return record.requested() == 0 ? pitches
                : pitches + ", " + record.granted() + " of " + record.requested() + " requests met";
    }

    @PostMapping("/career/stadium/groundsperson")
    public ModelAndView hire(@RequestParam("id") int id, @RequestParam("wage") long wage,
                             @RequestParam("seasons") int seasons, HttpServletRequest request,
                             HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        CareerMoney.change(() -> groundstaff.hire(clientId, id, wage, seasons));
        return new ModelAndView(CareerNotices.Done.GROUNDSPERSON.redirect("/career/stadium"));
    }

    @PostMapping("/career/stadium/build")
    public ModelAndView build(@RequestParam("project") String project, @RequestParam("funding") String funding,
                              HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        StadiumDesk.Funding how;
        try {
            how = StadiumDesk.Funding.valueOf(funding);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No such way to pay: " + funding);
        }
        CareerMoney.change(() -> stadium.build(clientId, project, how));
        return new ModelAndView(CareerNotices.Done.BUILDING.redirect("/career/stadium"));
    }
}
