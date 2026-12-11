package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.board.UserSeason;
import org.merrihurst.subtletungsten.league.career.BoardReport;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.Honour;
import org.merrihurst.subtletungsten.league.career.SeasonReview;
import org.merrihurst.subtletungsten.league.competition.ClubMove;
import org.merrihurst.subtletungsten.league.finance.Popularity;
import org.merrihurst.subtletungsten.league.history.History;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The League's history: its honours, a review of each season, and a page for each club.
 */
@Controller
public class CareerHistoryController {

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubRepository clubs;

    public CareerHistoryController(ClientSession clientSession, CareerService careers, ClubRepository clubs) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.clubs = clubs;
    }

    public record HonourRow(int season, List<String> champions, String cup, boolean current) {
    }

    public record TableRowView(int position, String club, int clubId, boolean mine, String played, String record,
                               String points) {
    }

    public record TableView(String division, boolean detailed, List<TableRowView> rows) {
    }

    public record AwardView(String title, String player, String club, String figure) {
    }

    public record MoveView(String club, int clubId, String from, String to, String reason) {
    }

    public record ClubRow(int id, String name, String reputation, int titles, int cups) {
    }

    public record ClubGroup(String division, List<ClubRow> clubs) {
    }

    public record NamedYear(String text) {
    }

    public record RecordView(String name, String value, int season) {
    }

    public record GreatView(String name, String years, int born) {
    }

    private Optional<Career> career(HttpServletRequest request, HttpServletResponse response) {
        return CareerPages.visit(clientSession, careers, request, response).career();
    }

    // Honours

    @GetMapping("/career/honours")
    public ModelAndView honours(HttpServletRequest request, HttpServletResponse response, Map<String, Object> model) {
        Optional<Career> found = career(request, response);
        if (found.isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = found.get();
        Clubs names = new Clubs(clubs, career);
        CareerPages.menu(model, CareerPages.Page.HONOURS, career);
        int first = career.world().history().map(History::lastSeason).orElse(0);
        List<HonourRow> rows = career.competition().honours().reversed().stream().map(h -> new HonourRow(h.season(),
                h.champions().entrySet().stream().sorted(Map.Entry.comparingByKey())
                        .map(e -> short_(e.getKey()) + ": " + names.club(e.getValue()).name()).toList(),
                h.cupWinner() == 0 ? "" : names.club(h.cupWinner()).name(), h.season() > first)).toList();
        model.put("seasons", rows);
        model.put("any", !rows.isEmpty());
        // Who has won most
        Map<Integer, Integer> titles = new java.util.HashMap<>();
        career.competition().honours().forEach(h -> h.champions().values().forEach(c -> titles.merge(c, 1, Integer::sum)));
        Map<Integer, Integer> cups = new java.util.HashMap<>();
        career.competition().honours().stream().filter(h -> h.cupWinner() != 0)
                .forEach(h -> cups.merge(h.cupWinner(), 1, Integer::sum));
        model.put("mostTitles", leaders(titles, names));
        model.put("mostCups", leaders(cups, names));
        return CareerPages.page("careerHonours", model);
    }

    private static List<NamedYear> leaders(Map<Integer, Integer> counts, Clubs names) {
        return counts.entrySet().stream()
                .sorted(Map.Entry.<Integer, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(5).map(e -> new NamedYear(names.club(e.getKey()).name() + " (" + e.getValue() + ")")).toList();
    }

    private static String short_(Division division) {
        return switch (division) {
            case ONE -> "Division One";
            case TWO -> "Division Two";
            case THREE -> "Division Three";
            case FOUR -> "Division Four";
            case NATIONAL_NORTH -> "National North";
            case NATIONAL_SOUTH -> "National South";
        };
    }

    // The review of a season

    @GetMapping("/career/review")
    public ModelAndView review(@RequestParam(name = "season", required = false) Integer season,
                               HttpServletRequest request, HttpServletResponse response, Map<String, Object> model) {
        Optional<Career> found = career(request, response);
        if (found.isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = found.get();
        CareerPages.menu(model, CareerPages.Page.REVIEW, career);
        List<Honour> honours = career.competition().honours();
        if (honours.isEmpty()) {
            model.put("none", true);
            return CareerPages.page("careerReview", model);
        }
        int year = season == null ? honours.getLast().season() : season;
        Honour honour = honours.stream().filter(h -> h.season() == year).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No season " + year));
        Clubs names = new Clubs(clubs, career);
        OptionalInt mine = honour.review() == null ? OptionalInt.empty() : userClub(career, year);
        model.put("year", year);
        model.put("latest", year == honours.getLast().season());
        model.put("previous", honours.stream().map(Honour::season).filter(y -> y < year).max(Integer::compare).orElse(0));
        model.put("next", honours.stream().map(Honour::season).filter(y -> y > year).min(Integer::compare).orElse(0));
        model.put("cupWinner", honour.cupWinner() == 0 ? "" : names.club(honour.cupWinner()).name());
        model.put("tables", tables(career, honour, year, names, mine));
        model.put("moves", honour.moves().stream().map(m -> move(m, names)).toList());
        model.put("awards", honour.review() == null ? List.of() : honour.review().awards().stream()
                .map(a -> new AwardView(a.title(), a.player(), a.clubId() == 0 ? "" : names.club(a.clubId()).name(),
                        a.figure())).toList());
        career.management().seasons().stream().filter(s -> s.season() == year).findFirst().ifPresent(s -> {
            model.put("yours", yours(s, names));
        });
        return CareerPages.page("careerReview", model);
    }

    private static OptionalInt userClub(Career career, int year) {
        return career.management().seasons().stream().filter(s -> s.season() == year).mapToInt(UserSeason::clubId)
                .findFirst();
    }

    private static String yours(UserSeason s, Clubs names) {
        return names.club(s.clubId()).name() + " finished " + BoardReport.ordinal(s.finalPosition()) + " of "
                + s.clubsInDivision() + " in " + s.division().label()
                + (s.targetFinish() == 0 ? "" : "; the board wanted " + BoardReport.ordinal(s.targetFinish()))
                + (s.champions() ? ". Champions!" : s.promoted() ? ". Promoted." : s.relegated() ? ". Relegated." : ".");
    }

    private List<TableView> tables(Career career, Honour honour, int year, Clubs names, OptionalInt mine) {
        List<TableView> views = new ArrayList<>();
        SeasonReview review = honour.review();
        if (review != null) {
            review.tables().forEach((division, rows) -> views.add(new TableView(division.label(), true, rows.stream()
                    .map(r -> new TableRowView(r.position(), names.club(r.clubId()).name(), r.clubId(),
                            mine.isPresent() && mine.getAsInt() == r.clubId(), String.valueOf(r.played()),
                            r.won() + "-" + r.lost() + "-" + r.drawn(), String.valueOf(r.points()))).toList())));
            return views;
        }
        career.world().history().flatMap(h -> h.seasons().stream().filter(s -> s.year() == year).findFirst())
                .ifPresent(s -> s.tables().forEach((division, order) -> {
                    List<TableRowView> rows = new ArrayList<>();
                    for (int i = 0; i < order.size(); i++) {
                        rows.add(new TableRowView(i + 1, names.club(order.get(i)).name(), order.get(i), false, "", "", ""));
                    }
                    views.add(new TableView(division.label(), false, rows));
                }));
        return views;
    }

    private static MoveView move(ClubMove move, Clubs names) {
        return new MoveView(names.club(move.clubId()).name(), move.clubId(), move.from().label(), move.to().label(),
                switch (move.reason()) {
                    case PROMOTED -> "promoted";
                    case RELEGATED -> "relegated";
                    case REGION_TRANSFER -> "moved region";
                });
    }

    // Clubs

    @GetMapping("/career/clubs")
    public ModelAndView clubList(HttpServletRequest request, HttpServletResponse response, Map<String, Object> model) {
        Optional<Career> found = career(request, response);
        if (found.isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = found.get();
        Clubs names = new Clubs(clubs, career);
        CareerPages.menu(model, CareerPages.Page.CLUBS, career);
        Map<Division, List<ClubRow>> by = new EnumMap<>(Division.class);
        career.competition().divisions().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(e -> by.computeIfAbsent(e.getValue(), _ -> new ArrayList<>()).add(row(career, names, e.getKey())));
        model.put("divisions", by.entrySet().stream().map(e -> new ClubGroup(e.getKey().label(),
                e.getValue().stream().sorted(Comparator.comparing(ClubRow::name)).toList())).toList());
        return CareerPages.page("careerClubs", model);
    }

    private ClubRow row(Career career, Clubs names, int clubId) {
        return new ClubRow(clubId, names.club(clubId).name(), reputation(career, clubId), titles(career, clubId),
                cups(career, clubId));
    }

    private static int titles(Career career, int clubId) {
        int before = career.world().history().map(h -> h.clubs().get(clubId)).map(History.Legacy::leagueTitles).orElse(0);
        long after = career.competition().honours().stream().filter(h -> h.season() > lastHistory(career))
                .filter(h -> h.champions().containsValue(clubId)).count();
        return before + (int) after;
    }

    private static int cups(Career career, int clubId) {
        int before = career.world().history().map(h -> h.clubs().get(clubId)).map(History.Legacy::cups).orElse(0);
        long after = career.competition().honours().stream().filter(h -> h.season() > lastHistory(career))
                .filter(h -> h.cupWinner() == clubId).count();
        return before + (int) after;
    }

    private static int lastHistory(Career career) {
        return career.world().history().map(History::lastSeason).orElse(0);
    }

    private static String reputation(Career career, int clubId) {
        int score = career.world().history().map(h -> h.clubs().get(clubId)).map(History.Legacy::reputation).orElse(0);
        return score >= 75 ? "Famous" : score >= 55 ? "Well known" : score >= 35 ? "Established" : score >= 15 ? "Local" : "Obscure";
    }

    @GetMapping("/career/clubs/{id}")
    public ModelAndView club(@PathVariable("id") int id, HttpServletRequest request, HttpServletResponse response,
                             Map<String, Object> model) {
        Optional<Career> found = career(request, response);
        if (found.isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = found.get();
        if (!career.competition().divisions().containsKey(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No club " + id);
        }
        Clubs names = new Clubs(clubs, career);
        CareerPages.menu(model, CareerPages.Page.CLUBS, career);
        model.put("name", names.club(id).name());
        model.put("division", career.competition().divisions().get(id).label());
        model.put("reputation", reputation(career, id));
        model.put("following", Math.round(career.money().popularity().getOrDefault(id, Popularity.ORDINARY).score()));
        model.put("titles", titles(career, id));
        model.put("cups", cups(career, id));
        model.put("manager", career.management().appointment(id)
                .map(a -> career.management().manager(a.managerId()).name()).orElse("None"));
        model.put("yours", career.userClub().isPresent() && career.userClub().getAsInt() == id);
        List<NamedYear> won = new ArrayList<>();
        List<NamedYear> cupYears = new ArrayList<>();
        for (Honour honour : career.competition().honours().reversed()) {
            honour.champions().entrySet().stream().filter(e -> e.getValue() == id)
                    .forEach(e -> won.add(new NamedYear(honour.season() + ", " + e.getKey().label())));
            if (honour.cupWinner() == id) {
                cupYears.add(new NamedYear(String.valueOf(honour.season())));
            }
        }
        model.put("won", won);
        model.put("cupYears", cupYears);
        Optional<History> history = career.world().history();
        model.put("records", history.map(h -> h.records().stream().filter(r -> r.clubId() == id)
                .map(r -> new RecordView(r.name(), r.value(), r.season())).toList()).orElse(List.of()));
        model.put("greats", history.map(h -> h.greats().stream().filter(g -> g.clubId() == id)
                .map(g -> new GreatView(g.player().player().name(), g.firstSeason() + " to " + g.lastSeason(), g.born()))
                .toList()).orElse(List.of()));
        Ground ground = names.ground(id);
        model.put("ground", ground.name());
        model.put("capacity", String.format(java.util.Locale.UK, "%,d", names.capacity(id)));
        model.put("pavilion", ground.pavilion());
        model.put("floodlights", ground.floodlights());
        model.put("boundary", ground.boundaryMetres());
        model.put("pitch", ground.pitchLeaning().name().toLowerCase().replace('_', ' '));
        return CareerPages.page("careerClub", model);
    }
}
