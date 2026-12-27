package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.api.dto.toclient.Highlight;
import org.merrihurst.career.model.Difficulty;
import org.merrihurst.subtletungsten.api.dto.toclient.PlayControls;
import org.merrihurst.subtletungsten.model.pitch.Roller;
import org.merrihurst.subtletungsten.web.MatchDto;
import org.merrihurst.subtletungsten.model.BreakInPlay;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.SuperOvers;
import org.merrihurst.subtletungsten.model.TieBreak;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Squad;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.repository.TeamRepository;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.merrihurst.subtletungsten.match.FollowOn;
import org.merrihurst.subtletungsten.match.HighlightChoice;
import org.merrihurst.subtletungsten.match.Highlights;
import org.merrihurst.subtletungsten.match.InningsView;
import org.merrihurst.subtletungsten.match.MatchService;
import org.merrihurst.subtletungsten.match.MatchSetup;
import org.merrihurst.subtletungsten.match.StandaloneGrounds;
import org.merrihurst.subtletungsten.match.Venue;
import org.merrihurst.subtletungsten.match.WomensSquads;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@RestController
public class MainController {

    private static final int FOURTH_INNINGS_INDEX = 3;

    private final ClientSession clientSession;
    private final TeamRepository teamRepository;
    private final MatchService matchService;
    private final MatchSetup matchSetup;
    private final Highlights highlights;
    private final Resumption resumption;
    private final SingleMatchMode singleMatches;
    private final StandaloneGrounds grounds;
    private final WomensSquads womensSquads;

    public MainController(ClientSession clientSession, TeamRepository teamRepository, MatchService matchService,
                          MatchSetup matchSetup, Highlights highlights, Resumption resumption,
                          SingleMatchMode singleMatches, StandaloneGrounds grounds, WomensSquads womensSquads) {
        this.clientSession = clientSession;
        this.teamRepository = teamRepository;
        this.matchService = matchService;
        this.matchSetup = matchSetup;
        this.highlights = highlights;
        this.resumption = resumption;
        this.singleMatches = singleMatches;
        this.grounds = grounds;
        this.womensSquads = womensSquads;
    }

    /**
     * The main menu: what Resume carries on with, the client's matches, newest first, and those that aren't being
     * saved.
     *
     * @param resume      where Resume goes, if there's anything in progress
     * @param matchGroups the matches in progress, then the finished ones, without a group that has none
     * @param listMatches whether to list the matches, which is only worth doing without single matches if there are
     *                    some, a career's included, to look back at
     * @param home        whether the page is the main menu, which the header doesn't then link back to
     * @param careerUnderWay whether Resume already leads to a career, so that the career needn't be offered again
     */
    record HomePage(Resumption.Target resume, List<MatchGroup> matchGroups, boolean anyMatches, boolean listMatches,
                    List<Unsaved> unsaved, boolean home, boolean careerUnderWay) {
    }

    /**
     * Matches listed together on the main menu, newest first.
     *
     * @param id      the id of the group's heading, which names its lists
     * @param latest  the matches always shown
     * @param earlier the rest, which are folded away so that a long list doesn't bury the page
     */
    record MatchGroup(String id, String title, List<MatchRow> latest, List<MatchRow> earlier) {

        static final int SHOWN = 5;

        static MatchGroup of(String id, String title, List<MatchRow> matches) {
            int shown = Math.min(SHOWN, matches.size());
            return new MatchGroup(id, title, matches.subList(0, shown), matches.subList(shown, matches.size()));
        }

        public boolean anyEarlier() {
            return !earlier.isEmpty();
        }

        public int earlierCount() {
            return earlier.size();
        }
    }

    /**
     * A match on the main menu.
     *
     * @param state how far it has got, or how it ended
     */
    record MatchRow(long matchId, String teams, String format, String state) {

        static MatchRow of(MatchDto match) {
            return new MatchRow(match.matchId, sides(match), match.format,
                    match.complete ? match.outcome : match.progress);
        }
    }

    private static String sides(MatchDto match) {
        return match.playerTeamName + " v " + match.oppositionTeamName;
    }

    @GetMapping("/")
    public ModelAndView home(HttpServletRequest request, HttpServletResponse response, Map<String, Object> model) {
        UUID clientId = clientSession.clientId(request, response);
        matchService.matches(clientId).forEach(m -> matchService.retryFailedSave(clientId, m.id()));
        // Newest first, as that's the one most likely to be wanted
        List<Match> all = matchService.matches(clientId).stream()
                .sorted(Comparator.comparingLong(Match::id).reversed()).toList();
        // A super over is listed as the match it settles, which leads to it while there's one to play
        Map<Boolean, List<MatchRow>> matches = all.stream().filter(m -> !m.isSuperOver())
                .map(m -> MatchDto.fromMatch(clientId, SuperOvers.of(m, all)))
                .collect(Collectors.partitioningBy(m -> m.complete, Collectors.mapping(MatchRow::of, Collectors.toList())));
        List<Unsaved> unsaved = all.stream().map(m -> MatchDto.fromMatch(clientId, m))
                .map(m -> unsaved(m, matchService.saveWarning(clientId, m.matchId)))
                .filter(Objects::nonNull)
                .toList();
        List<MatchGroup> groups = Stream.of(MatchGroup.of("inProgress", "In progress", matches.get(false)),
                        MatchGroup.of("finished", "Finished", matches.get(true)))
                .filter(g -> !g.latest().isEmpty()).toList();
        boolean anyMatches = !groups.isEmpty();
        // The header offers a way back here from every other page
        Resumption.Target resume = resumption.of(clientId).orElse(null);
        return PageModel.view("index", new HomePage(resume, groups, anyMatches,
                anyMatches || singleMatches.enabled(), unsaved, true, resume != null && resume.career()), model);
    }

    /**
     * Carries on with the career, or its match if it's waiting on one ({@link Resumption}). Where to go is decided
     * when Resume is pressed rather than when the menu was shown, as the career may have moved on in another tab.
     * With nothing in progress it's the main menu again.
     */
    @GetMapping("/resume")
    public ModelAndView resume(HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        return new ModelAndView("redirect:" + resumption.of(clientId).map(Resumption.Target::href).orElse("/"));
    }

    /**
     * A match the main menu warns about, as it isn't being saved.
     */
    public record Unsaved(long matchId, String teams, String warning) {
    }

    private static Unsaved unsaved(MatchDto match, String warning) {
        return warning == null ? null
                : new Unsaved(match.matchId, sides(match), warning);
    }

    /**
     * The format choice for an innings of as many overs as the user says.
     */
    private static final String SET_OVERS = "OVERS";

    /**
     * The teams, match types and grounds to choose from.
     */
    record TeamsPage(List<Squad> teams, MatchType[] matchTypes, int fewestOvers, int mostOvers,
                     List<StandaloneGrounds.Choice> grounds) {
    }

    @GetMapping("/teams")
    public ModelAndView getTeams(HttpServletRequest request, HttpServletResponse response, Map<String, Object> model) {
        singleMatches.require();
        // Nothing here depends on who's asking, but the forms that follow need the browser to have an id
        clientSession.clientId(request, response);
        return PageModel.view("teams", new TeamsPage(teamRepository.getAllSquads(), MatchType.values(),
                MatchType.FEWEST_SET_OVERS, MatchType.MOST_SET_OVERS, grounds.choices()), model);
    }

    /**
     * Shows the player's squad so they can pick an XI. The opposition plays its default XI.
     */
    @PostMapping("/teams")
    public ModelAndView chooseXi(@ModelAttribute TeamsForm body, HttpServletRequest request,
                                 HttpServletResponse response, Map<String, Object> model) {
        singleMatches.require();
        clientSession.renew(request, response);
        Fixture fixture = getFixture(body);
        Squad squad = fixture.player();
        return selectXi(fixture, UUID.randomUUID(), squad.defaultTeam().players().stream().map(Player::name).toList(),
                null, null, model);
    }

    /**
     * Starts a match with the picked XI, then sends the browser on to the match by its address, so that refreshing
     * that page doesn't post this form again. The form's token stops a second submission starting a second match.
     */
    @PostMapping("/selectXI")
    public ModelAndView startMatch(@ModelAttribute TeamsForm body, @RequestParam(name = "players", required = false) List<String> players,
                                   @RequestParam(name = "keeper", required = false) String keeper,
                                   @RequestParam(name = "token", required = false) UUID token,
                                   HttpServletRequest request, HttpServletResponse response,
                                   Map<String, Object> model) {
        singleMatches.require();
        Fixture fixture = getFixture(body);
        Squad playerSquad = fixture.player();
        Squad oppositionSquad = fixture.opposition();
        MatchType type = fixture.type();
        List<String> picked = players == null ? List.of() : players;
        Team playerTeam;
        try {
            playerTeam = playerSquad.pick(picked, keeper);
        } catch (IllegalArgumentException e) {
            // The same form again, so that it shows, and starts, the match with the conditions it showed before
            return selectXi(fixture, token == null ? UUID.randomUUID() : token, picked, keeper, e.getMessage(), model);
        }
        UUID clientId = clientSession.clientId(request, response);
        Team oppositionTeam = oppositionSquad.defaultTeam();
        Match match = matchSetup.createMatch(clientId, token, playerTeam, oppositionTeam, type, fixture.venue(),
                fixture.category());
        matchSetup.setTieBreak(clientId, match.id(), TieBreak.Rule.MAY_BE_SETTLED);
        match = matchSetup.setDifficulty(clientId, match.id(), fixture.difficulty());
        // A match that has been tossed for keeps its teams, so the page says if they aren't the ones just submitted
        String kept = MatchSetup.sameFixture(match, playerTeam, oppositionTeam, type, fixture.venue(),
                fixture.category()) && match.difficulty() == fixture.difficulty() ? ""
                : "&kept=true";
        return new ModelAndView("redirect:/match?matchId=" + match.id() + kept);
    }

    /**
     * Shows a match wherever it has got to: the toss, the innings in play, or the page after the latest innings.
     */
    @GetMapping("/match")
    public ModelAndView showMatch(@RequestParam("matchId") long matchId,
                                  @RequestParam(name = "kept", defaultValue = "false") boolean kept,
                                  @RequestParam(name = "elsewhere", defaultValue = "false") boolean elsewhere,
                                  HttpServletRequest request, HttpServletResponse response,
                                  Map<String, Object> model) {
        UUID clientId = clientSession.clientId(request, response);
        // An innings in play is looked for first, as reading one means holding its lock, which only the service does
        InningsView inPlay = refusalAsHttpError(() -> matchService.inningsInPlay(clientId, matchId));
        if (inPlay != null) {
            return PageModel.view("innings", InningsPage.of(inPlay, elsewhere), model);
        }
        Match match = refusalAsHttpError(() -> matchService.match(clientId, matchId));
        if (match.isSuperOver() && match.inningses().isEmpty()) {
            matchService.retryFailedSave(clientId, matchId);
            return PageModel.view("superOver", SuperOverPage.of(match, List.of(), null,
                    matchService.saveWarning(clientId, matchId)), model);
        }
        Optional<Match> superOver = match.isSuperOver() || !match.isComplete() ? Optional.empty()
                : matchService.superOvers(clientId, matchId).underWay();
        if (superOver.isPresent()) {
            // Whatever leads to the tied match, such as the career's hub, carries on with what settles it
            model.clear();
            return new ModelAndView("redirect:/match?matchId=" + superOver.get().id());
        }
        if (match.inningses().isEmpty()) {
            matchService.retryFailedSave(clientId, matchId);
            return PageModel.view("newMatch", TossPage.of(match, kept, matchService.saveWarning(clientId, matchId),
                    elsewhere), model);
        }
        // Emptied so nothing in it is added to the redirect's address, which carries the notice on by itself
        model.clear();
        return new ModelAndView("redirect:/afterInnings?matchId=" + matchId + (elsewhere ? "&elsewhere=true" : ""));
    }

    /**
     * The XI selection page.
     *
     * @param token     identifies the form, so that submitting it twice starts one match
     * @param groundKey the key of the ground chosen, which the form sends on
     * @param outlook   the ground, pitch and weather the match will start in, which the ground and token decide
     * @param error     why the XI submitted was refused, if it was
     * @param dayNight  whether it will be a day-night match
     */
    record SelectXiPage(Squad squad, UUID token, List<SquadPlayer> players, Squad opposition,
                        List<Player> oppositionXi, MatchType type, String groundKey, Category category,
                        Outlook outlook, String error, Difficulty difficulty, boolean dayNight) {
    }

    private ModelAndView selectXi(Fixture fixture, UUID token, List<String> selected, String keeper, String error,
                                  Map<String, Object> model) {
        Squad squad = fixture.player();
        Squad opposition = fixture.opposition();
        MatchType type = fixture.type();
        // The picked players come first, in batting order, then the rest of the squad
        Map<String, Player> byName = squad.players().stream().collect(Collectors.toMap(Player::name, p -> p, (a, b) -> a));
        List<Player> xi = selected.stream().distinct().map(byName::get).filter(Objects::nonNull).toList();
        List<String> keepers = xi.stream().filter(Player::wicketkeeper).map(Player::name).toList();
        // The chosen keeper stays chosen if they can keep; otherwise it's the first keeper in the order
        String keeping = keeper != null && keepers.contains(keeper) ? keeper : keepers.stream().findFirst().orElse(null);
        List<SquadPlayer> rows = new ArrayList<>(xi.stream()
                .map(p -> new SquadPlayer(p, true, p.name().equals(keeping))).toList());
        squad.players().stream().filter(p -> !selected.contains(p.name()))
                .forEach(p -> rows.add(new SquadPlayer(p, false, false)));
        MatchSetup.Conditions conditions = matchSetup.conditions(token, type, fixture.venue());
        return PageModel.view("selectXI", new SelectXiPage(squad, token, rows, opposition,
                opposition.defaultTeam().players(), type, fixture.ground(), fixture.category(),
                Outlook.of(type, conditions.weather(), conditions.surface()).at(fixture.venue().ground())
                        .dayNight(fixture.venue().dayNight()), error,
                fixture.difficulty(), fixture.venue().dayNight()), model);
    }

    private Fixture getFixture(TeamsForm form) {
        Category category;
        try {
            category = form.category() == null ? Category.MEN : Category.valueOf(form.category());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No category " + form.category());
        }
        Squad player = getSquad(form.team1(), category);
        Squad opposition = getSquad(form.team2(), category);
        if (player.id() == opposition.id()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A team can't play itself");
        }
        MatchType type;
        try {
            // The user's own number of overs is asked for beside the format, then carried in its name
            type = SET_OVERS.equals(form.type()) ? MatchType.limitedOvers(Integer.parseInt(String.valueOf(form.overs())))
                    : MatchType.valueOf(String.valueOf(form.type()));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No match type " + form.type());
        }
        String ground = form.ground() == null ? StandaloneGrounds.NEUTRAL : form.ground();
        Venue venue = grounds.venue(ground)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "No ground " + ground));
        // Only a multi-day match has a day-night kind, as the form says, so it means nothing for any other
        if (form.dayNight() != null && type.isMultiDay()) {
            venue = venue.underLights();
        }
        Difficulty difficulty;
        try {
            difficulty = form.difficulty() == null ? Difficulty.NORMAL : Difficulty.valueOf(form.difficulty());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No difficulty " + form.difficulty());
        }
        return new Fixture(player, opposition, type, ground, category == Category.WOMEN ? venue.forWomen() : venue,
                category, difficulty);
    }

    /**
     * @return the national squad with this id, or in a women's match its women's counterpart
     */
    private Squad getSquad(String id, Category category) {
        long squadId;
        try {
            squadId = Long.parseLong(String.valueOf(id));
        } catch (NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No team " + id);
        }
        Squad squad = category == Category.WOMEN ? womensSquads.squad(squadId) : teamRepository.getSquadById(squadId);
        if (squad == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No team " + id);
        }
        return squad;
    }

    /**
     * Tosses the coin with the user's call. The match start page asks for this in the background while the coin
     * spins, so the answer is data for it to show rather than a page.
     */
    @PostMapping("/toss")
    public TossResult toss(@ModelAttribute TossForm form, HttpServletRequest request,
                           HttpServletResponse response) {
        Toss.Coin call;
        try {
            call = Toss.Coin.valueOf(String.valueOf(form.call()).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please call heads or tails");
        }
        UUID clientId = clientSession.clientId(request, response);
        Match match = refusalAsHttpError(() -> matchSetup.toss(clientId, form.matchId(), call));
        return TossResult.of(match, matchService.saveWarning(clientId, match.id()));
    }

    /**
     * How the toss went, for the match start page.
     *
     * @param won           whether the user won the toss, so chooses whether to bat or bowl
     * @param battingTeamId the side the opposition chose to bat first, or {@code null} if the user won
     * @param bowlingTeamId the other side, or {@code null} if the user won
     * @param saveWarning   what to tell the user if the match isn't being saved, otherwise {@code null}
     */
    public record TossResult(String landed, boolean won, String message, Long battingTeamId, Long bowlingTeamId,
                             String saveWarning) {

        static TossResult of(Match match, String saveWarning) {
            Toss toss = match.toss();
            String landed = "It's " + toss.landed().label() + ". ";
            if (toss.winner().equals(match.playerTeam())) {
                return new TossResult(toss.landed().label(), true,
                        landed + "You won the toss! Do you want to bat or bowl first?", null, null, saveWarning);
            }
            Team batting = toss.battingFirst();
            Team bowling = batting.equals(match.playerTeam()) ? match.opposingTeam() : match.playerTeam();
            return new TossResult(toss.landed().label(), false, landed + toss.summary() + " first.",
                    batting.id(), bowling.id(), saveWarning);
        }
    }

    /**
     * Starts the next innings and shows it in play. Whichever side the user's team is on, they play it over by over:
     * choosing their bowlers, or batting against bowlers chosen for the opposition.
     * <p>
     * If that innings has already started, e.g. because the page was refreshed, which posts the form again, it's shown
     * where it has got to instead.
     */
    @PostMapping("/startInnings")
    public ModelAndView startInnings(@ModelAttribute StartInningsForm form, HttpServletRequest request,
                                     HttpServletResponse response, Map<String, Object> model) {
        UUID clientId = clientSession.clientId(request, response);
        InningsView view = refusalAsHttpError(() -> matchSetup.startInnings(clientId, form.matchId(),
                form.battingTeamId(), form.bowlingTeamId(), form.roller()));
        // The opposition's captain gave the innings up, so there's nothing to play before the next one
        return view == null ? afterInningsByAddress(form.matchId(), model)
                : PageModel.view("innings", InningsPage.of(view, false), model);
    }

    /**
     * Forfeits the user's side's next innings, and sends the browser back to the page between innings by address, so
     * that refreshing it doesn't post this again.
     */
    @PostMapping("/forfeitInnings")
    public ModelAndView forfeitInnings(@ModelAttribute MatchIdForm form, HttpServletRequest request,
                                       HttpServletResponse response, Map<String, Object> model) {
        UUID clientId = clientSession.clientId(request, response);
        refusalAsHttpError(() -> matchSetup.forfeit(clientId, form.matchId()));
        return afterInningsByAddress(form.matchId(), model);
    }

    private static ModelAndView afterInningsByAddress(long matchId, Map<String, Object> model) {
        // Emptied so nothing in it is added to the redirect's address
        model.clear();
        return new ModelAndView("redirect:/afterInnings?matchId=" + matchId);
    }

    /**
     * Scorecards for each innings, each with the lead its batting side held once that innings was over, and for a
     * fourth innings the target it was set.
     *
     * @param decided whether the match has been won or tied, when the result says how it ended and a lead after the last
     *                innings would only muddle it
     */
    static List<Scorecard> scorecardsWithLeads(List<Innings> innings, boolean decided) {
        Map<String, Integer> runsByTeam = new LinkedHashMap<>();
        List<Scorecard> cards = new ArrayList<>();
        String target = "";
        for (Innings inningsDone : innings) {
            String batting = inningsDone.getBattingTeam().name();
            if (cards.size() == FOURTH_INNINGS_INDEX) {
                target = "Target " + target(runsByTeam, batting);
            }
            runsByTeam.merge(batting, inningsDone.getRuns(), Integer::sum);
            cards.add(Scorecard.of(inningsDone).withLead(lead(runsByTeam)));
        }
        if (decided) {
            cards.set(cards.size() - 1, cards.getLast().withLead(""));
        }
        if (!target.isEmpty()) {
            String lead = cards.getLast().lead();
            cards.set(cards.size() - 1, cards.getLast().withLead(lead.isEmpty() ? target : target + ". " + lead));
        }
        return cards;
    }

    /**
     * @return what the chasing side needed to win: one more than the other side's runs beyond its own
     */
    private static int target(Map<String, Integer> runsByTeam, String chasing) {
        int own = runsByTeam.getOrDefault(chasing, 0);
        return runsByTeam.values().stream().mapToInt(Integer::intValue).sum() - 2 * own + 1;
    }

    private static String lead(Map<String, Integer> runsByTeam) {
        if (runsByTeam.size() < 2) {
            return "";
        }
        Iterator<Map.Entry<String, Integer>> teams = runsByTeam.entrySet().iterator();
        Map.Entry<String, Integer> first = teams.next();
        Map.Entry<String, Integer> second = teams.next();
        int difference = first.getValue() - second.getValue();
        if (difference == 0) {
            return "Scores are level";
        }
        Map.Entry<String, Integer> leader = difference > 0 ? first : second;
        return leader.getKey() + " lead by " + Math.abs(difference);
    }

    /**
     * The break in play the match has reached, if it has.
     *
     * @param breakDetail more about it, if there is more to say
     */
    record Interval(BreakInPlay interval, String breakDetail) implements PageModel.Part {
    }

    /**
     * Who bats next. Only the follow-on leaves the choice open once the match has begun, and then the user's side
     * has it.
     */
    sealed interface NextInnings extends PageModel.Part {
    }

    /**
     * The user's side may enforce the follow-on, so chooses who bats next.
     */
    record FollowOnChoice(boolean followOnChoice, long playerTeamId, long oppositionTeamId) implements NextInnings {
    }

    /**
     * The side that bats next and the side that bowls.
     */
    record NextSides(long nextBattingTeamId, long nextBowlingTeamId) implements NextInnings {
    }

    /**
     * The page between innings.
     *
     * @param saveWarning what to tell the user if the match isn't being saved, if it isn't
     * @param followOnReason why the computer has enforced the follow-on or not, or what the user's captain advises, if
     *                       it's available
     * @param interval    the break in play the match has reached, if it has
     * @param forfeit     what forfeiting the user's side's next innings would do, if it could
     * @param elsewhere   whether the page was sent here because the match was played on without it
     * @param roller      the rollers the user may choose from if their side bats next, if it may use one
     */
    record BetweenInningsPage(List<Scorecard> innings, long matchId, String saveWarning,
                              AfterInningsPage.Break headline, NextInnings next, String summary, String followOnReason,
                              Interval interval, AfterInningsPage.Forfeit forfeit, boolean elsewhere,
                              PlayControls.RollerOffer roller) {
    }

    /**
     * The page at the end of a match.
     *
     * @param saveWarning what to tell the user if the match isn't being saved, if it isn't
     * @param elsewhere   whether the page was sent here because the match was played on without it
     * @param reel        the match's moments to watch again, if it has any
     * @param superOvers  what follows a tie, or how the super overs that did came out, if there's any of either
     */
    record EndMatchPage(List<Scorecard> innings, long matchId, String saveWarning, AfterInningsPage.Result result,
                        boolean elsewhere, HighlightsPanel reel, SuperOverPage.Panel superOvers) {
    }

    /**
     * A finished match's highlights, at the default choice, with what else the user may choose to see. The page asks
     * again if its user watches more than that or chooses otherwise ({@code highlights.js}).
     *
     * @param highlights the moments in the order they happened, each without its script. It's never empty
     * @param setting    the setting they were chosen at, as the innings page names it
     * @param thresholds how big the moments shown are, but never off, as a reel is only played when it's asked for
     * @param kinds      what kind of moments are shown
     * @param innings    which innings they're from, besides every innings, which is the default
     * @param sides      whose moments they are, by side, besides everyone's, which is the default
     * @param lengths    how many moments the reel may have
     */
    record HighlightsPanel(List<Highlight> highlights, String setting, List<Choice> thresholds, List<Choice> kinds,
                           List<Choice> innings, List<SideChoice> sides, List<Choice> lengths) {

        /**
         * One option of a choice of highlights.
         *
         * @param value    what the page tells the server
         * @param label    what the user reads it as
         * @param standard whether it's the default
         */
        record Choice(String value, String label, boolean standard) {
        }

        /**
         * A side's players to choose from, as a group of the list.
         *
         * @param team    the side's name
         * @param players each player, whose name is both what the page tells the server and what the user reads
         */
        record SideChoice(String team, List<Choice> players) {
        }

        static HighlightsPanel of(Highlights.Offer offer, Match match) {
            if (offer.reel().isEmpty()) {
                return null;
            }
            HighlightChoice standard = HighlightChoice.DEFAULT;
            List<Choice> thresholds = Arrays.stream(HighlightChoice.Size.values())
                    .map(s -> new Choice(s.name(), s.label(), s == standard.size())).toList();
            List<Choice> kinds = Arrays.stream(HighlightChoice.Kinds.values())
                    .map(k -> new Choice(k.name(), k.label(), k == standard.kinds())).toList();
            List<Choice> innings = new ArrayList<>();
            for (int i = 0; i < match.inningses().size(); i++) {
                innings.add(new Choice(Integer.toString(i + 1), Highlights.sideInnings(match, i), false));
            }
            List<SideChoice> sides = offer.sides().stream().map(side -> new SideChoice(side.team(),
                    side.players().stream().map(p -> new Choice(p, p, false)).toList())).toList();
            List<Choice> lengths = Arrays.stream(HighlightChoice.Length.values())
                    .map(l -> new Choice(l.name(), l.label(), l == standard.length())).toList();
            return new HighlightsPanel(offer.reel(), standard.size().name(), thresholds, kinds,
                    List.copyOf(innings), sides, lengths);
        }
    }

    /**
     * Plays the rest of the match out without showing it, and sends the browser on to its end by address, so that
     * refreshing the end doesn't post this again. Posting it again would do no harm, as a finished match isn't played
     * on.
     */
    @PostMapping("/playOut")
    public ModelAndView playOut(@ModelAttribute MatchIdForm form, HttpServletRequest request,
                                HttpServletResponse response, Map<String, Object> model) {
        UUID clientId = clientSession.clientId(request, response);
        refusalAsHttpError(() -> matchSetup.playOut(clientId, form.matchId()));
        return afterInningsByAddress(form.matchId(), model);
    }

    @PostMapping("/afterInnings")
    public ModelAndView afterInnings(@ModelAttribute MatchIdForm form, HttpServletRequest request,
                                     HttpServletResponse response, Map<String, Object> model) {
        return afterInnings(form.matchId(), clientSession.clientId(request, response), false, model);
    }

    /**
     * The same page by address. The innings page switches to this address while it replays an innings' last over, so a
     * refresh then lands here, rather than posting the form that started the innings again.
     */
    @GetMapping("/afterInnings")
    public ModelAndView showAfterInnings(@RequestParam("matchId") long matchId,
                                         @RequestParam(name = "elsewhere", defaultValue = "false") boolean elsewhere,
                                         HttpServletRequest request, HttpServletResponse response,
                                         Map<String, Object> model) {
        return afterInnings(matchId, clientSession.clientId(request, response), elsewhere, model);
    }

    ModelAndView afterInnings(long matchId, UUID clientId, boolean elsewhere, Map<String, Object> model) {
        Match m = refusalAsHttpError(() -> matchSetup.afterInnings(clientId, matchId));
        MatchDto match = MatchDto.fromMatch(clientId, m);
        MatchResult result = m.result();
        boolean decided = result != null && !result.drawn() && !result.noResult();
        List<Scorecard> scorecards = scorecardsWithLeads(match.innings, decided);
        String saveWarning = matchService.saveWarning(clientId, matchId);
        if (result != null) {
            SuperOvers superOvers = refusalAsHttpError(() -> matchService.superOvers(clientId, matchId));
            // A match with a result is over, so its highlights aren't refused
            return PageModel.view("endMatch", new EndMatchPage(scorecards, match.matchId, saveWarning,
                    AfterInningsPage.result(m, result, scorecards, superOvers), elsewhere,
                    HighlightsPanel.of(highlights.offer(clientId, matchId), m),
                    SuperOverPage.panel(m, superOvers)), model);
        }
        String summary = m.situation();
        FollowOn followOn = matchService.followOn(m).orElse(null);
        NextInnings sides;
        String followOnReason = null;
        if (followOn != null && followOn.usersChoice()) {
            sides = new FollowOnChoice(true, match.playerTeamId, match.oppositionTeamId);
            summary += ". You can enforce the follow-on";
            followOnReason = "Your captain would " + (followOn.judgement().enforce() ? "enforce it: " : "bat again: ")
                    + followOn.judgement().reason() + ".";
        } else {
            // Only a follow-on leaves the next innings open once one has been played, so there's always a side due
            Team next = followOn == null ? m.nextBattingTeam() : followOn.batsNext();
            Team bowling = next.equals(m.playerTeam()) ? m.opposingTeam() : m.playerTeam();
            sides = new NextSides(next.id(), bowling.id());
            if (followOn != null) {
                boolean enforced = followOn.judgement().enforce();
                summary += ". " + followOn.ahead().name()
                        + (enforced ? " enforce the follow-on" : " choose to bat again, not enforce the follow-on");
                followOnReason = "Their captain's thinking: " + followOn.judgement().reason() + ".";
            }
        }
        BreakInPlay interval = m.currentBreak();
        return PageModel.view("betweenInnings", new BetweenInningsPage(scorecards, match.matchId, saveWarning,
                AfterInningsPage.breakOf(m, scorecards), sides, summary, followOnReason,
                interval == null ? null : new Interval(interval, interval.detail()),
                AfterInningsPage.forfeit(m), elsewhere, matchSetup.rollerOffer(m)), model);
    }

    static <T> T refusalAsHttpError(Supplier<T> request) {
        try {
            return request.get();
        } catch (MatchService.RequestRefused e) {
            HttpStatus status = switch (e.reason()) {
                case NOT_FOUND -> HttpStatus.NOT_FOUND;
                case BAD_REQUEST -> HttpStatus.BAD_REQUEST;
                case CONFLICT -> HttpStatus.CONFLICT;
            };
            throw new ResponseStatusException(status, e.getMessage(), e);
        }
    }

    /**
     * @param ground   the key of a ground from {@link StandaloneGrounds}; none is the neutral ground
     * @param category whose game it is, the men's if the form doesn't say
     * @param dayNight there, whatever it says, for a day-night match, as a ticked box is
     */
    private record TeamsForm(String team1, String team2, String type, String ground, String category,
                             String overs, String difficulty, String dayNight) {
    }

    /**
     * A squad member on the XI selection page.
     */
    public record SquadPlayer(Player player, boolean selected, boolean keeping) {
    }

    /**
     * @param ground the key the form named the ground by
     */
    private record Fixture(Squad player, Squad opposition, MatchType type, String ground, Venue venue,
                           Category category, Difficulty difficulty) {
    }

    private record TossForm(long matchId, String call) {
    }

    /**
     * @param roller what the user chose to have on the pitch before their side's innings, or {@code null} if they
     *               weren't asked
     */
    private record StartInningsForm(long matchId, long battingTeamId, long bowlingTeamId, Roller roller) {
    }

    private record MatchIdForm(long matchId) {
    }

}
