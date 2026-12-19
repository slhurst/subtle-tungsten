package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerEngine;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.league.career.ClubService;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.SquadDesk;
import org.merrihurst.subtletungsten.league.cricket.CricketConditioning;
import org.merrihurst.subtletungsten.league.cricket.CricketLineUp;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.cricket.Role;
import org.merrihurst.subtletungsten.league.cricket.SquadSelector;
import org.merrihurst.subtletungsten.league.squad.Candidate;
import org.merrihurst.subtletungsten.league.cricket.CricketLine;
import org.merrihurst.subtletungsten.league.squad.CareerRecord;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.league.squad.SeasonDays;
import org.merrihurst.subtletungsten.league.squad.Selection;
import org.merrihurst.subtletungsten.league.squad.Temperament;
import org.merrihurst.subtletungsten.league.competition.Rivalries;
import org.merrihurst.subtletungsten.league.versus.Sides;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.repository.ClubRepository;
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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * The side for one of the user's fixtures, which either the selectors pick or the user does: the XI in batting order,
 * the wicketkeeper and the reserves, from those who are fit and free to play. A user who picks starts from the
 * selectors' choice, and what they save is the side their match is played with, or simulated with.
 */
@Controller
public class SquadPickController {

    private static final int XI = 11;
    private static final String SLOT = "slot_";
    private static final String RESERVE = "R";

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubService club;
    private final SquadDesk squad;
    private final ClubRepository clubs;
    private final CareerEngine engine;

    public SquadPickController(ClientSession clientSession, CareerService careers, ClubService club, SquadDesk squad,
                               ClubRepository clubs, CareerEngine engine) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.club = club;
        this.squad = squad;
        this.clubs = clubs;
        this.engine = engine;
    }

    /**
     * A place in the batting order to choose.
     */
    public record Slot(String value, String label, boolean selected) {
    }

    /**
     * A player who might be picked, with what the user needs to choose between them: what kind of cricketer they are,
     * how good at each discipline, how they're playing and how worn, and what they've done in the fixture's format.
     *
     * @param style       how they bat and bowl, in shorthand, such as "RHB, SLC"
     * @param styleInFull the same in words, such as "Right-handed, left-arm wrist spin"
     * @param batting     their batting rating
     * @param bowling     their bowling rating
     * @param appearances the fixtures they've played this season
     * @param runs        their runs in the fixture's format, with their average
     * @param wickets     their wickets in the fixture's format, with their average, or "-" if they've bowled none
     * @param captain     whether they captain the side shown
     * @param captaincy   how well they'd captain, in short, such as "62/48"
     * @param captaincyInFull the same in words, with how they handle pressure
     */
    public record Candidacy(int id, String name, String role, String style, String styleInFull, int age, boolean overseas, int ability,
                            int batting, int bowling, String form, String risk, String tiredness, int appearances,
                            String runs, String wickets, boolean pickable, String why, boolean canKeep,
                            boolean keeper, String place, List<Slot> slots, boolean captain, String captaincy,
                            String captaincyInFull) {
    }

    @GetMapping("/career/squad/pick")
    public ModelAndView pick(@RequestParam(name = "fixtureId", required = false) Long fixtureId,
                             HttpServletRequest request, HttpServletResponse response) {
        return page(fixtureId, null, request, response);
    }

    /**
     * The team sheet for a fixture.
     *
     * @param week    the fixture's
     * @param format  the fixture's format, which the candidates' figures are for
     * @param picked  whether the user is picking this side, rather than the selectors
     * @param lapsed  why a side the user saved can no longer be played, so the selectors are picking after all
     * @param outlook the pitch and weather the fixture will start in
     * @param message why the user's last pick was refused, if it was
     * @param derby   what the fixture means if it's a derby, and who will feel it most, otherwise {@code null}
     * @param clubCaptain what the club captain means for this side, or {@code null} if there isn't one
     */
    record PickPage(CareerPages.Menu menu, long fixtureId, String fixture, int week, String format,
                    List<Candidacy> candidates, boolean picked, String lapsed, int maxOverseas, Outlook outlook, String message,
                    String derby, String clubCaptain) {
    }

    /**
     * @return whether the club captain leads the side shown, or why the captain is chosen for this match
     */
    static String clubCaptainNote(LeaguePlayer captain, Selection shown) {
        String name = captain.name();
        return shown.xi().contains(captain.id())
                ? name + " is club captain and captains this side."
                : name + ", the club captain, isn't in this side, so another captains it.";
    }

    /** How many of the players who'll feel a derby most the team sheet names. */
    static final int NERVOUS_NAMED = 3;

    /**
     * @return what a derby means, and which of the club's players will feel it most, or {@code null} if the fixture
     * isn't one
     */
    static String derby(Career career, Clubs clubs, Fixture fixture, List<Candidate> roster) {
        int rivalry = clubs.rivalry(Sides.home(fixture), Sides.away(fixture));
        if (!Rivalries.derby(rivalry)) {
            return null;
        }
        int mine = career.userClub().orElseThrow();
        int other = Sides.opponent(fixture, mine);
        Map<Integer, CareerRecord> records = career.squads().records();
        List<String> nervous = roster.stream()
                .sorted(Comparator.comparingDouble((Candidate c) -> -Temperament.nerves(rivalry,
                        Temperament.loyalty(Temperament.seasonsAt(
                                records.getOrDefault(c.player().id(), CareerRecord.NONE), mine),
                                career.squads().academy().homeGrown(c.player().id(), mine)),
                        Temperament.susceptibility(c.player()))).thenComparing(c -> c.player().name()))
                .limit(NERVOUS_NAMED).map(c -> c.player().name()).toList();
        // As Temperament weighs a derby: by seasons at the club and coming through its academy, and by age as well as
        // nature
        String said = "A derby: " + clubs.club(other).name() + " are "
                + Rivalries.describe(rivalry).toLowerCase(java.util.Locale.UK) + ". Those long at the club or brought"
                + " up in it, and the young, feel it most";
        return nervous.isEmpty() ? said + "." : said + ", " + String.join(", ", nervous) + " above all.";
    }

    private ModelAndView page(Long fixtureId, String message, HttpServletRequest request,
                              HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        Optional<ModelAndView> elsewhere = CareerPages.withClub(visit);
        if (elsewhere.isPresent()) {
            return elsewhere.get();
        }
        Career career = visit.career().orElseThrow();
        Fixture fixture = SquadController.upcoming(squad, career, fixtureId);
        List<Candidate> roster = squad.candidates(career, fixture);
        Optional<Selection> picked = squad.picked(career, fixture);
        // The club captain leads whichever side plays, as the match will have it
        Optional<LeaguePlayer> clubCaptain = squad.clubCaptain(career);
        Selection shown = picked.orElseGet(() -> squad.suggest(career, fixture))
                .captainedBy(clubCaptain.map(LeaguePlayer::id).orElse(null));
        int day = SeasonDays.start(fixture);
        CareerEngine.Conditions conditions = engine.conditionsOf(career, fixture);
        Map<Integer, CareerRecord> records = career.squads().records();
        Integer captainId = CricketLineUp.captainIn(shown, roster);
        List<Candidacy> candidates = roster.stream()
                .map(c -> candidacy(c, shown, captainId, day, CricketLine.of(records.getOrDefault(c.player().id(),
                        CareerRecord.NONE).in(fixture.format()))))
                .sorted(Comparator.comparingInt((Candidacy c) -> position(shown, c.id()))
                        .thenComparing(Comparator.comparingInt(Candidacy::ability).reversed())).toList();
        return PageModel.view("careerPick", new PickPage(CareerPages.menu(CareerPages.Page.SQUAD, career), fixture.id(),
                new Clubs(clubs, career).describe(fixture), fixture.week(), SquadController.format(fixture.format()),
                candidates, picked.isPresent(), squad.lapsed(career, fixture, roster).orElse(null),
                SquadSelector.MAX_OVERSEAS, Outlook.of(conditions.type(), conditions.weather(), conditions.surface()),
                message, derby(career, new Clubs(clubs, career), fixture, roster),
                clubCaptain.map(p -> clubCaptainNote(p, shown)).orElse(null)));
    }

    /**
     * @return where the player is in the side, in words, for showing a side nobody is choosing
     */
    private static String place(Selection selection, int id) {
        int xi = selection.xi().indexOf(id);
        return xi >= 0 ? "Bats " + (xi + 1) : selection.squad().contains(id) ? "Reserve" : "Not selected";
    }

    private static int position(Selection selection, int id) {
        int xi = selection.xi().indexOf(id);
        return xi >= 0 ? xi : selection.squad().contains(id) ? XI : XI + 1;
    }

    /**
     * @param captainId who captains the side shown, or {@code null} if nobody does
     * @param figures   what they've done in the fixture's format
     */
    static Candidacy candidacy(Candidate c, Selection shown, Integer captainId, int day, CricketLine figures) {
        PlayerCondition condition = c.condition().restedTo(day);
        boolean fit = condition.fitOn(day);
        boolean pickable = fit && c.available();
        String why = !fit ? "Injured, out " + condition.weeksOut(day) + " more weeks" : !c.available() ? "At work" : "";
        int id = c.player().id();
        int at = shown.xi().indexOf(id);
        String chosen = at >= 0 ? String.valueOf(at + 1) : shown.squad().contains(id) ? RESERVE : "";
        List<Slot> slots = new ArrayList<>();
        slots.add(new Slot("", "-", chosen.isEmpty()));
        slots.add(new Slot(RESERVE, "Reserve", chosen.equals(RESERVE)));
        for (int i = 1; i <= XI; i++) {
            slots.add(new Slot(String.valueOf(i), "Bats " + i, chosen.equals(String.valueOf(i))));
        }
        Player player = Cricketer.player(c.player());
        boolean canKeep = player.wicketkeeper();
        return new Candidacy(id, player.name(), MarketController.roleLabel(Role.of(player)), style(player), styleInFull(player),
                c.player().age(),
                c.player().overseas(), Cricketer.ability(player), player.battingAttributes().overallRating(),
                player.bowlingAttributes().overallRating(), String.format("%+d", Math.round(condition.form())),
                CricketConditioning.INSTANCE.risk(c.player(), condition.load()).label(), SquadDesk.tiredness(condition.load()),
                condition.appearances(), runs(figures), wickets(figures), pickable, why, canKeep,
                canKeep && Integer.valueOf(id).equals(shown.specialistId()), place(shown, id), slots, captainId != null && captainId == id,
                player.captaincy().management() + "/" + player.captaincy().tactics(), captaincyInFull(player));
    }

    /**
     * @return how well the player would captain, in words: their management, their tactics and how they handle
     * pressure, which is their composure against their batting
     */
    static String captaincyInFull(Player player) {
        int pressure = player.battingAttributes().composure() - player.battingAttributes().overallRating();
        String nerve = pressure >= 5 ? "thrives under pressure" : pressure <= -5 ? "feels pressure"
                : "neither thrives under pressure nor wilts";
        return "Management " + player.captaincy().management() + ", tactics " + player.captaincy().tactics() + "; "
                + nerve;
    }

    /**
     * @return how they bat and bowl in a scorebook's shorthand, such as "RHB, SLA", which keeps the team sheet narrow
     */
    static String style(Player player) {
        BowlingAttributes bowling = player.bowlingAttributes();
        boolean left = bowling.arm() == BowlingArm.LEFT;
        String bowls = switch (bowling.style()) {
            case FAST -> "F";
            case FAST_MEDIUM -> "FM";
            case MEDIUM_FAST -> "MF";
            case MEDIUM -> "M";
            case FINGER_SPIN -> left ? "SLA" : "OB";
            case WRIST_SPIN -> left ? "SLC" : "LB";
        };
        boolean pace = !bowling.style().isSpin();
        return (player.battingAttributes().hand() == BattingHand.LEFT ? "LHB" : "RHB") + ", "
                + (pace ? (left ? "L" : "R") : "") + bowls;
    }

    /**
     * @return how they bat and bowl in words, such as "Right-handed, left-arm finger spin"
     */
    static String styleInFull(Player player) {
        BowlingAttributes bowling = player.bowlingAttributes();
        return player.battingAttributes().hand().description() + ", "
                + bowling.arm().description().toLowerCase(java.util.Locale.ROOT) + " " + bowling.style().description();
    }

    private static String runs(CricketLine figures) {
        if (figures.innings() == 0) {
            return "-";
        }
        return figures.dismissals() == 0 ? figures.runs() + ", never out"
                : figures.runs() + " at " + SquadController.number(figures.battingAverage());
    }

    private static String wickets(CricketLine figures) {
        if (figures.ballsBowled() == 0) {
            return "-";
        }
        return figures.wickets() == 0 ? "0"
                : figures.wickets() + " at " + SquadController.number(figures.bowlingAverage());
    }

    @PostMapping("/career/squad/pick")
    public ModelAndView save(@RequestParam("fixtureId") long fixtureId,
                             @RequestParam(name = "action", defaultValue = "save") String action,
                             @RequestParam(name = "keeper", defaultValue = "0") int keeper,
                             @RequestParam(name = "captain", required = false) Integer captain,
                             @RequestParam Map<String, String> form, HttpServletRequest request,
                             HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        try {
            switch (action) {
                case "suggest" -> club.useSuggestion(clientId, fixtureId);
                case "clear" -> club.clearPick(clientId, fixtureId);
                case "save" -> {
                    Map<Integer, Integer> batting = new TreeMap<>();
                    Set<Integer> reserves = new HashSet<>();
                    for (Map.Entry<String, String> entry : form.entrySet()) {
                        if (entry.getKey().startsWith(SLOT) && !entry.getValue().isBlank()) {
                            int id = Integer.parseInt(entry.getKey().substring(SLOT.length()));
                            if (entry.getValue().equals(RESERVE)) {
                                reserves.add(id);
                            } else if (batting.put(Integer.parseInt(entry.getValue()), id) != null) {
                                throw new IllegalArgumentException("Two players are set to bat in the same place");
                            }
                        }
                    }
                    club.pick(clientId, fixtureId, new ArrayList<>(batting.values()), reserves, keeper, captain);
                }
                default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No such action " + action);
            }
        } catch (NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A batting place isn't a number");
        } catch (IllegalArgumentException | IllegalStateException e) {
            return page(fixtureId, e.getMessage(), request, response);
        }
        CareerNotices.Done done = switch (action) {
            case "suggest" -> CareerNotices.Done.SUGGESTED;
            case "clear" -> CareerNotices.Done.CLEARED;
            default -> CareerNotices.Done.PICKED;
        };
        return new ModelAndView(done.redirect("/career/squad/pick?fixtureId=" + fixtureId));
    }
}
