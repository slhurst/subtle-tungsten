package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.SquadDesk;
import org.merrihurst.career.UserMarket;
import org.merrihurst.career.WomensSeason;
import org.merrihurst.career.market.PersonalTerms;
import org.merrihurst.career.market.PlayerLoan;
import org.merrihurst.career.market.Verdict;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.sport.StatBook;
import org.merrihurst.career.squad.CareerRecord;
import org.merrihurst.career.squad.DressingRoom;
import org.merrihurst.career.world.ClubIds;
import org.merrihurst.subtletungsten.league.cricket.CricketLine;
import org.merrihurst.subtletungsten.league.cricket.seconds.SecondElevens;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.service.CareerService;
import org.merrihurst.subtletungsten.service.ClubService;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

/**
 * The user's squad: who they have and how they're doing, each player's contract and career figures, and what the user
 * can do about them: renew, release, lend and recall.
 */
@Controller
public class SquadController {

    /** The longest notice a page will show from its address, which anyone can write. */
    static final int LONGEST_NOTICE = 300;

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubService club;
    private final SquadDesk squad;
    private final UserMarket market;
    private final ClubRepository clubs;

    public SquadController(ClientSession clientSession, CareerService careers, ClubService club, SquadDesk squad,
                           UserMarket market, ClubRepository clubs) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.club = club;
        this.squad = squad;
        this.market = market;
        this.clubs = clubs;
    }

    /**
     * A player of the squad, as a row.
     *
     * @param style how they go about their game, in brief, or {@code null} if the sport doesn't say
     * @param brief their figures in brief, after the matches they've played, in the sport's columns
     */
    public record PlayerRow(int id, String name, String role, StatBook.Style style, int age, String nationality, boolean overseas, int ability,
                            List<StatBook.Rated> ratings, String contract, boolean fullTime, boolean expiring, boolean borrowed, boolean lentOut,
                            String form, String confidence, String morale, String tiredness, String risk, String status,
                            boolean unavailable, String matches, List<StatBook.Cell> brief, int expires) {

        /**
         * @return the player's figure in the rating, found by its key rather than its place, so a sport needn't list
         * a player's ratings in the order of its book for the squad to be ordered by one
         */
        int rated(StatBook.Rating rating) {
            return ratings.stream().filter(r -> r.rating().key().equals(rating.key())).mapToInt(StatBook.Rated::value)
                    .findFirst().orElseThrow(() -> new IllegalStateException(name + " has no " + rating.noun()));
        }
    }

    /**
     * A line of a player's career figures.
     *
     * @param cells the figures after the matches, in the sport's columns
     */
    public record Figures(String label, int matches, List<StatBook.Cell> cells) {
    }

    /**
     * A line of a player's season-by-season figures: one season in one format.
     *
     * @param clubs whom he played for, more than one if he moved during the season
     */
    public record SeasonFigures(int season, String clubs, Figures line) {
    }

    /**
     * A club a player can be lent to.
     */
    public record ClubChoice(int id, String label) {
    }

    /**
     * The next fixture the squad has to be picked for.
     */
    record Next(String nextFixture, long nextFixtureId, int nextWeek) implements PageModel.Part {
    }

    /**
     * An order the squad can be shown in, each by a link in its column's heading, as the market's results are: by
     * name, age, ability, form or contract, or by any of the sport's ratings, named by the rating's key.
     *
     * @param key what a link names it by
     */
    record SquadOrder(String key, String label, Comparator<PlayerRow> order) {

        private static final SquadOrder ABILITY =
                new SquadOrder("ABILITY", "best first", Comparator.comparingInt(PlayerRow::ability).reversed());

        static final Map<String, SquadOrder> FIXED = Map.of(
                "ABILITY", ABILITY,
                "NAME", new SquadOrder("NAME", "by name", Comparator.comparing(PlayerRow::name)),
                "AGE", new SquadOrder("AGE", "youngest first", Comparator.comparingInt(PlayerRow::age)),
                "FORM", new SquadOrder("FORM", "best form first",
                        Comparator.comparingInt((PlayerRow r) -> Integer.parseInt(r.form())).reversed()),
                "CONTRACT", new SquadOrder("CONTRACT", "soonest ending first",
                        Comparator.comparingInt(PlayerRow::expires)));

        Comparator<PlayerRow> comparator() {
            return order.thenComparing(PlayerRow::name);
        }

        /**
         * @return the order named, or best first if the name is none of them. A sport's rating is found by its key,
         * after the fixed orders, so one keyed as they are would never be reached (see {@link StatBook.Rating})
         */
        static SquadOrder of(String name, StatBook book) {
            SquadOrder fixed = name == null ? null : FIXED.get(name);
            if (fixed != null) {
                return fixed;
            }
            return book.ratings().stream().filter(rating -> rating.key().equals(name)).findFirst()
                    .map(rating -> new SquadOrder(rating.key(), "best " + rating.noun() + " first",
                            Comparator.comparingInt((PlayerRow r) -> r.rated(rating)).reversed()))
                    .orElse(ABILITY);
        }
    }

    /**
     * The squad page: the players, those lent out, and the wage bill against the board's budget.
     *
     * @param academy       how many youngsters are in the club's academy
     * @param next          the next fixture, if there is one this season
     * @param ordered       how the players are ordered, in words
     * @param headings      the table's headings, those that order it linked and the one in use marked
     * @param styleKey      what the abbreviations of how a player goes about their game stand for
     * @param clubCaptain   the club captain's name, or {@code null} if the captain is chosen fixture by fixture
     * @param captains      whom the user can appoint club captain
     */
    record SquadPage(CareerPages.Menu menu, String club, List<PlayerRow> players, List<PlayerRow> lentOut,
                     boolean anyLentOut, String wageBill, String wageBudget, boolean overBudget, int size,
                     long fullTime, Next next, int academy, String ordered, List<TableHeading> headings,
                     List<StatBook.Style> styleKey, String clubCaptain, List<CaptainChoice> captains) {
    }

    /**
     * A player the user could appoint club captain, with how well they'd do it.
     */
    record CaptainChoice(int id, String label, boolean selected) {
    }

    @GetMapping("/career/squad")
    public ModelAndView squad(@RequestParam(name = "sort", required = false) String sort,
                              HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        Optional<ModelAndView> elsewhere = CareerPages.withClub(visit);
        if (elsewhere.isPresent()) {
            return elsewhere.get();
        }
        Career career = WomensSeason.forUser(visit.career().orElseThrow());
        SquadDesk.SquadView view = squad.squad(career);
        Optional<LeaguePlayer> clubCaptain = squad.clubCaptain(career, view);
        Clubs names = new Clubs(clubs, career);
        SquadOrder order = SquadOrder.of(sort, career.sport().statBook());
        return PageModel.view("careerSquad", new SquadPage(CareerPages.menu(CareerPages.Page.SQUAD, career),
                names.club(view.clubId()).name(), view.rows().stream().map(r -> row(career, r, false))
                .sorted(order.comparator()).toList(),
                view.lentOut().stream().map(r -> row(career, r, true)).toList(), !view.lentOut().isEmpty(),
                CareerPages.pounds(view.wageBill()), CareerPages.pounds(view.wageBudget()),
                view.wageBill() > view.wageBudget(), view.rows().size(), view.fullTime(),
                view.next().map(f -> new Next(names.describe(f), f.id(), f.week())).orElse(null),
                career.squads().academy().of(view.clubId()).size(),
                "Players " + order.label(), headings(career.sport().statBook(), order),
                career.sport().statBook().styleKey(),
                clubCaptain.map(p -> p.name()).orElse(null), captains(view, clubCaptain.orElse(null))));
    }

    /**
     * @return the squad's headings, in the order of its cells, with the one it's sorted by marked
     */
    static List<TableHeading> headings(StatBook book, SquadOrder order) {
        List<TableHeading> headings = new ArrayList<>(List.of(
                sorting("Player", "NAME", null, null, TableHeading.ASCENDING, false, order),
                TableHeading.words("Role", null), TableHeading.words("Style", null),
                sorting("Age", "AGE", null, "youngest first", TableHeading.ASCENDING, true, order),
                sorting("Ability", "ABILITY", null, "best first", TableHeading.DESCENDING, true, order)));
        book.ratings().forEach(r -> headings.add(
                sorting(r.heading(), r.key(), r.title(), "best first", TableHeading.DESCENDING, true, order)));
        headings.addAll(List.of(
                sorting("Form", "FORM", null, "best form first", TableHeading.DESCENDING, true, order),
                TableHeading.words("Confidence", null), TableHeading.words("Morale", null),
                TableHeading.words("Tiredness", null), TableHeading.words("Risk", "Injury risk"),
                sorting("Contract", "CONTRACT", "The season it ends with, and the wage a year", "soonest ending first",
                        TableHeading.ASCENDING, false, order),
                TableHeading.figures("M", "Matches")));
        book.briefColumns().forEach(c -> headings.add(TableHeading.of(c)));
        return List.copyOf(headings);
    }

    private static TableHeading sorting(String heading, String key, String means, String way, String direction,
                                        boolean numeric, SquadOrder order) {
        return new TableHeading(heading, means, way, "/career/squad?sort=" + key,
                key.equals(order.key()) ? direction : null, numeric);
    }

    /**
     * @param appointed the club captain, or {@code null} if there's none
     * @return whom the user can appoint: the club's own players at the club, as one out on loan can't lead it, best
     * captains first as the selectors judge them (see {@link Team#bestCaptain}), so the first is whom they'd choose
     * from the whole squad. A club captain out on loan is offered too, at the end, so that the form keeps them rather
     * than ending their appointment unasked
     */
    static List<CaptainChoice> captains(SquadDesk.SquadView view, LeaguePlayer appointed) {
        List<CaptainChoice> choices = new ArrayList<>(view.rows().stream().filter(r -> !r.borrowed())
                .map(SquadDesk.Row::player)
                .sorted(Comparator.comparingInt((LeaguePlayer p) -> -Team.captaincyScore(Cricketer.player(p)))
                        .thenComparing(p -> p.name()))
                .map(p -> new CaptainChoice(p.id(), p.name() + " (" + Cricketer.player(p).captaincy().management()
                        + "/" + Cricketer.player(p).captaincy().tactics() + ")", appointed != null && p.id() == appointed.id()))
                .toList());
        if (appointed != null && choices.stream().noneMatch(CaptainChoice::selected)) {
            choices.add(new CaptainChoice(appointed.id(), appointed.name() + " (out on loan)", true));
        }
        return choices;
    }

    @PostMapping("/career/squad/captain")
    public ModelAndView appoint(@RequestParam(name = "id", required = false) Integer id, HttpServletRequest request,
                                HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        try {
            club.appointCaptain(clientId, id);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
        return new ModelAndView(id == null ? CareerNotices.Done.UNAPPOINTED.redirect("/career/squad")
                : CareerNotices.Done.APPOINTED.redirect("/career/squad", id));
    }

    private static PlayerRow row(Career career, SquadDesk.Row r, boolean lentOut) {
        LeaguePlayer p = r.player();
        CricketLine total = CricketLine.of(career.squads().records().getOrDefault(p.id(), CareerRecord.NONE)
                .total());
        String status = !r.fit() ? "Injured, " + r.weeksOut() + (r.weeksOut() == 1 ? " week" : " weeks")
                : !r.available() ? "At work" : "Fit";
        String contract = CareerPages.contract(r.contract());
        return new PlayerRow(p.id(), p.name(), r.role().label(), career.sport().statBook().style(p), p.age(), p.nationality(),
                p.overseas(), r.ability(), career.sport().statBook().rate(p), contract, r.contract().fullTime(),
                r.expiring(), r.borrowed(), lentOut,
                String.format("%+d", r.form()), r.confidence(), morale(career, p.id()), r.tiredness(), r.risk().label(), status, !r.pickable(),
                String.valueOf(total.matches()), career.sport().statBook().brief(total), r.contract().expirySeason());
    }

    /**
     * @return how the player feels about the club, and why if they're unhappy. A borrowed player is another club's
     */
    private static String morale(Career career, int id) {
        DressingRoom room = career.squads().dressingRoom();
        String mood = room.describe(id);
        DressingRoom.Mood felt = room.mood(id);
        return felt.grievance() != null && (mood.equals("Unhappy") || felt.wantsAway())
                ? mood + " (" + felt.grievance().label().toLowerCase(java.util.Locale.ROOT) + ")" : mood;
    }

    // One player

    @GetMapping("/career/squad/player")
    public ModelAndView player(@RequestParam("id") int id,
                               @RequestParam(name = "notice", required = false) String notice,
                               @RequestParam(name = "from", required = false) String from,
                               @RequestParam(name = "countered", defaultValue = "false") boolean countered,
                               @RequestParam(name = "wage", required = false) Long wage,
                               @RequestParam(name = "seasons", defaultValue = "1") int seasons,
                               @RequestParam(name = "fullTime", defaultValue = "false") boolean fullTime,
                               HttpServletRequest request, HttpServletResponse response) {
        // What the form holds after a refused offer: the player's counter, or else what was offered
        PersonalTerms offered = wage == null ? null : new PersonalTerms(wage, seasons, fullTime);
        return playerPage(id, notice == null ? null : notice.substring(0, Math.min(notice.length(), LONGEST_NOTICE)),
                countered, offered, from, request, response);
    }

    /**
     * Where one of the user's players is lent out to.
     */
    record Loan(String loanClub, int loanUntil, boolean recallable) implements PageModel.Part {
    }

    /**
     * What the user can do with a player under contract to their club: renew, lend, recall or release him.
     *
     * @param loan where he's lent out to, if he is
     */
    record Terms(long offerWage, int offerSeasons, boolean offerFullTime, boolean onLoan, Loan loan,
                 boolean lendable, String severance, boolean cannotAfford, List<ClubChoice> lendTo,
                 List<PlayerPages.WeekChoice> untilWeeks) implements PageModel.Part {
    }

    /**
     * A player in the user's squad.
     *
     * @param message what became of the user's last request, if it was refused
     * @param countered whether the player came back with terms of his own, if there was a refusal
     * @param mine    whether he's under contract to the user's club, not just on loan to it
     * @param terms   what the user can do with him, if he's theirs
     * @param figureColumns the sport's columns of a line of figures, after the matches
     * @param figures       the career's figures in each format
     * @param competitions  the same broken down by competition, or empty where that would only repeat them
     * @param secondEleven  their figures for second elevens, season by season, kept apart from the first team's
     */
    record PlayerPage(CareerPages.Menu menu, PlayerPages.Profile profile, PlayerRow player,
                      List<StatBook.Column> figureColumns, List<Figures> figures, List<Figures> competitions,
                      List<SeasonFigures> seasons, List<SeasonFigures> secondEleven, String message, boolean countered,
                      boolean mine,
                      Terms terms, BackLink back, PlayerPages.Rivals rivals, PlayerPages.Awards awards,
                      PlayerSplits.View splits) {
    }

    private ModelAndView playerPage(int id, String message, boolean countered, PersonalTerms offered, String from,
                                    HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        Optional<ModelAndView> elsewhere = CareerPages.withClub(visit);
        if (elsewhere.isPresent()) {
            return elsewhere.get();
        }
        Career career = WomensSeason.forUser(visit.career().orElseThrow());
        int me = career.userClub().orElseThrow();
        SquadDesk.SquadView view = squad.squad(career);
        SquadDesk.Row found = java.util.stream.Stream.concat(view.rows().stream(), view.lentOut().stream())
                .filter(r -> r.player().id() == id).findFirst().orElseThrow(
                        () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No such player in your squad"));
        boolean mine = found.contract().clubId() == me;
        CareerRecord record = career.squads().records().getOrDefault(id, CareerRecord.NONE);
        return PageModel.view("careerPlayer", new PlayerPage(CareerPages.menu(CareerPages.Page.SQUAD, career),
                PlayerPages.profile(career.sport().statBook(), found.player(), found.ability()),
                row(career, found, mine && view.lentOut().stream().anyMatch(r -> r.player().id() == id)),
                career.sport().statBook().figureColumns(), figures(career.sport().statBook(), record),
                competitions(career.sport().statBook(), record),
                seasons(career.sport().statBook(), record, new Clubs(clubs, career)),
                seasons(career.sport().statBook(), SecondElevens.of(career).figuresOf(id), new Clubs(clubs, career)),
                message, countered, mine,
                mine ? terms(career, me, id, offered) : null,
                BackLink.of(from, new BackLink("/career/squad", "The squad")), PlayerPages.rivals(career, id),
                PlayerPages.awards(career, id), PlayerSplits.of(career, id)));
    }

    private Terms terms(Career career, int me, int id, PersonalTerms offered) {
        PersonalTerms start = offered != null ? offered : market.demand(career, id);
        Optional<PlayerLoan> loan = market.loans(career).stream().filter(l -> l.playerId() == id).findFirst();
        // Shown by the button, so the user knows the cost before they let him go
        long severance = market.severance(career, id);
        return new Terms(start.annualWage(), start.seasons(), start.fullTime(), loan.isPresent(),
                loan.map(l -> new Loan(new Clubs(clubs, career).club(l.borrowingClubId()).name(), l.untilWeek(), l.recallable()))
                        .orElse(null),
                loan.isEmpty(), CareerPages.pounds(severance),
                severance > career.money().finances().get(ClubIds.clubOf(me)).balance(), lendTo(career, me),
                PlayerPages.weeks(career));
    }

    private List<ClubChoice> lendTo(Career career, int me) {
        List<ClubChoice> choices = new ArrayList<>();
        // A women's side is named as its club's women's side
        Clubs names = new Clubs(clubs, career);
        career.competition().divisions().entrySet().stream().filter(e -> e.getKey() != me)
                .sorted(Comparator.comparing((Map.Entry<Integer, Division> e) -> e.getValue())
                        .thenComparing(e -> names.club(e.getKey()).name()))
                .forEach(e -> choices.add(new ClubChoice(e.getKey(),
                        names.club(e.getKey()).name() + " (" + e.getValue().label() + ")")));
        return choices;
    }

    /**
     * @return the career's figures in each format played, in the formats' order: every season, club and competition
     * added up, as a career's figures are given. Formats aren't added to one another, as an average of four-day and
     * T20 innings together says nothing of either.
     */
    static List<Figures> figures(StatBook book, CareerRecord record) {
        return formats(record).stream()
                .map(format -> figures(book, format(format), CricketLine.of(record.in(format)))).toList();
    }

    /**
     * @return the career's figures in each competition and format, every season added up, ordered by format and then
     * division with the cup last; or none if each format was played in only one competition, when they'd be the
     * format's figures again
     */
    static List<Figures> competitions(StatBook book, CareerRecord record) {
        Map<CompetitionFormat, List<Division>> played = new TreeMap<>();
        for (CareerRecord.Entry entry : record.entries()) {
            List<Division> divisions = played.computeIfAbsent(entry.format(), _ -> new ArrayList<>());
            if (!divisions.contains(entry.division())) {
                divisions.add(entry.division());
            }
        }
        if (played.values().stream().allMatch(divisions -> divisions.size() == 1)) {
            return List.of();
        }
        List<Figures> lines = new ArrayList<>();
        played.forEach((format, divisions) -> divisions.stream()
                .sorted(Comparator.nullsLast(Comparator.<Division>naturalOrder()))
                .forEach(division -> lines.add(figures(book,
                        (division == null ? "Challenge Cup" : division.label()) + ", " + format(format),
                        CricketLine.of(division == null ? record.inCup(format) : record.in(division, format))))));
        return lines;
    }

    private static List<CompetitionFormat> formats(CareerRecord record) {
        return record.entries().stream().map(CareerRecord.Entry::format).distinct().sorted().toList();
    }

    static List<SeasonFigures> seasons(StatBook book, CareerRecord record, Clubs names) {
        return record.seasons().stream().map(s -> new SeasonFigures(s.season(),
                String.join(", ", s.clubIds().stream().map(c -> names.club(c).name()).toList()),
                figures(book, format(s.format()), CricketLine.of(s.line())))).toList();
    }

    static String format(CompetitionFormat format) {
        return format.name().replace('_', ' ').toLowerCase();
    }

    private static Figures figures(StatBook book, String label, CricketLine l) {
        return new Figures(label, l.matches(), book.figures(l));
    }

    static String number(Double value) {
        return value == null ? "-" : String.format("%.2f", value);
    }

    // What the user does about a player

    @PostMapping("/career/squad/renew")
    public ModelAndView renew(@RequestParam("id") int id, @RequestParam("wage") long wage,
                              @RequestParam("seasons") int seasons,
                              @RequestParam(name = "fullTime", defaultValue = "false") boolean fullTime,
                              HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        PersonalTerms offer = new PersonalTerms(wage, seasons, fullTime);
        UserMarket.Outcome outcome = call(() -> club.renew(clientId, id, offer));
        if (outcome.done()) {
            return new ModelAndView(CareerNotices.Done.RENEWED.redirect("/career/squad", id, seasons));
        }
        // A counter-offer goes into the form, so that accepting it is one click
        PersonalTerms next = outcome.counterTerms() != null ? outcome.counterTerms() : offer;
        return new ModelAndView(refusal(id, outcome) + "&countered=" + (outcome.verdict() == Verdict.COUNTER)
                + "&wage=" + next.annualWage() + "&seasons=" + next.seasons() + "&fullTime=" + next.fullTime());
    }

    @PostMapping("/career/squad/release")
    public ModelAndView release(@RequestParam("id") int id, HttpServletRequest request,
                                HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        return outcome(id, call(() -> club.release(clientId, id)),
                CareerNotices.Done.RELEASED.redirect("/career/squad", id));
    }

    @PostMapping("/career/squad/lend")
    public ModelAndView lend(@RequestParam("id") int id, @RequestParam("club") int borrower,
                             @RequestParam("wageShare") int wageShare, @RequestParam("until") int until,
                             @RequestParam(name = "recallable", defaultValue = "false") boolean recallable,
                             HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        return outcome(id, call(() -> club.lendOut(clientId, id, borrower, wageShare, 0, until, recallable)),
                CareerNotices.Done.LENT.redirect("/career/squad", id));
    }

    @PostMapping("/career/squad/recall")
    public ModelAndView recall(@RequestParam("id") int id, HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        return outcome(id, call(() -> club.recall(clientId, id)),
                CareerNotices.Done.RECALLED.redirect("/career/squad", id));
    }

    /**
     * Both outcomes redirect, so that a refresh asks for the page again rather than to send the form again: a
     * refusal goes back to the player with what to tell the user.
     */
    private ModelAndView outcome(int id, UserMarket.Outcome outcome, String done) {
        if (outcome.done()) {
            return new ModelAndView(done);
        }
        return new ModelAndView(refusal(id, outcome));
    }

    private static String refusal(int id, UserMarket.Outcome outcome) {
        return "redirect:/career/squad/player?id=" + id + "&notice="
                + java.net.URLEncoder.encode(outcome.message(), java.nio.charset.StandardCharsets.UTF_8);
    }

    /**
     * Makes the call, turning what the rules refuse into a page's error.
     */
    static UserMarket.Outcome call(java.util.function.Supplier<UserMarket.Outcome> call) {
        try {
            return call.get();
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw Refusals.conflict(e);
        }
    }

    /**
     * @return the fixture a page is about, which must be one of the user's still to play
     */
    static Fixture upcoming(SquadDesk squad, Career career, Long fixtureId) {
        try {
            return fixtureId == null ? squad.nextFixture(career).orElseThrow(
                    () -> new IllegalArgumentException("Your club has no fixture to pick a side for"))
                    : squad.upcoming(career, fixtureId);
        } catch (IllegalArgumentException e) {
            throw Refusals.notFound(e);
        }
    }
}
