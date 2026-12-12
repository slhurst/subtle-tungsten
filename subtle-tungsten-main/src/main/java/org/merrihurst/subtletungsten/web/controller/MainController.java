package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.web.MatchDto;
import org.merrihurst.subtletungsten.model.BreakInPlay;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchResult;
import org.merrihurst.subtletungsten.model.MatchType;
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
import org.merrihurst.subtletungsten.match.InningsView;
import org.merrihurst.subtletungsten.match.MatchService;
import org.merrihurst.subtletungsten.match.MatchSetup;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@RestController
public class MainController {

    private final ClientSession clientSession;
    private final TeamRepository teamRepository;
    private final MatchService matchService;
    private final MatchSetup matchSetup;

    public MainController(ClientSession clientSession, TeamRepository teamRepository, MatchService matchService,
                          MatchSetup matchSetup) {
        this.clientSession = clientSession;
        this.teamRepository = teamRepository;
        this.matchService = matchService;
        this.matchSetup = matchSetup;
    }

    @GetMapping("/")
    public ModelAndView home(HttpServletRequest request, HttpServletResponse response, Map<String, Object> model) {
        UUID clientId = clientSession.clientId(request, response);
        matchService.matches(clientId).forEach(m -> matchService.retryFailedSave(clientId, m.id()));
        // Newest first, as that's the one most likely to be wanted
        Map<Boolean, List<MatchDto>> matches = matchService.matches(clientId).stream()
                .sorted(Comparator.comparingLong(Match::id).reversed())
                .map(m -> MatchDto.fromMatch(clientId, m))
                .collect(Collectors.partitioningBy(m -> m.complete));
        model.put("inProgress", matches.get(false));
        model.put("finished", matches.get(true));
        model.put("anyInProgress", !matches.get(false).isEmpty());
        model.put("anyFinished", !matches.get(true).isEmpty());
        model.put("anyMatches", !matches.get(false).isEmpty() || !matches.get(true).isEmpty());
        model.put("unsaved", Stream.concat(matches.get(false).stream(), matches.get(true).stream())
                .map(m -> unsaved(m, matchService.saveWarning(clientId, m.matchId)))
                .filter(Objects::nonNull)
                .toList());
        // The header offers a way back here from every other page
        model.put("home", true);
        return new ModelAndView("index", model);
    }

    /**
     * A match the main menu warns about, as it isn't being saved.
     */
    public record Unsaved(long matchId, String teams, String warning) {
    }

    private static Unsaved unsaved(MatchDto match, String warning) {
        return warning == null ? null
                : new Unsaved(match.matchId, match.playerTeamName + " v " + match.oppositionTeamName, warning);
    }

    @GetMapping("/teams")
    public ModelAndView getTeams(HttpServletRequest request, HttpServletResponse response, Map<String, Object> model) {
        // Nothing here depends on who's asking, but the forms that follow need the browser to have an id
        clientSession.clientId(request, response);
        model.put("teams", teamRepository.getAllSquads());
        model.put("matchTypes", MatchType.values());

        return new ModelAndView("teams", model);
    }

    /**
     * Shows the player's squad so they can pick an XI. The opposition plays its default XI.
     */
    @PostMapping("/teams")
    public ModelAndView chooseXi(@ModelAttribute TeamsForm body, HttpServletRequest request,
                                 HttpServletResponse response, Map<String, Object> model) {
        clientSession.renew(request, response);
        Fixture fixture = getFixture(body);
        Squad squad = fixture.player();
        return selectXi(squad, fixture.opposition(), fixture.type(), squad.defaultTeam().players().stream().map(Player::name).toList(), null, null, model);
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
        Fixture fixture = getFixture(body);
        Squad playerSquad = fixture.player();
        Squad oppositionSquad = fixture.opposition();
        MatchType type = fixture.type();
        List<String> picked = players == null ? List.of() : players;
        Team playerTeam;
        try {
            playerTeam = playerSquad.pick(picked, keeper);
        } catch (IllegalArgumentException e) {
            return selectXi(playerSquad, oppositionSquad, type, picked, keeper, e.getMessage(), model);
        }
        UUID clientId = clientSession.clientId(request, response);
        Team oppositionTeam = oppositionSquad.defaultTeam();
        Match match = matchSetup.createMatch(clientId, token, playerTeam, oppositionTeam, type);
        // A match that has been tossed for keeps its teams, so the page says if they aren't the ones just submitted
        String kept = MatchSetup.sameFixture(match, playerTeam, oppositionTeam, type) ? "" : "&kept=true";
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
        // Set when a page has been sent here because the match was played on without it
        model.put("elsewhere", elsewhere);
        // An innings in play is looked for first, as reading one means holding its lock, which only the service does
        InningsView inPlay = refusalAsHttpError(() -> matchService.inningsInPlay(clientId, matchId));
        if (inPlay != null) {
            putInningsInPlay(inPlay, model);
            return new ModelAndView("innings", model);
        }
        Match match = refusalAsHttpError(() -> matchService.match(clientId, matchId));
        if (match.inningses().isEmpty()) {
            matchService.retryFailedSave(clientId, matchId);
            TossPage.put(match, kept, matchService.saveWarning(clientId, matchId), model);
            return new ModelAndView("newMatch", model);
        }
        // Emptied so nothing in it is added to the redirect's address, which carries the notice on by itself
        model.clear();
        return new ModelAndView("redirect:/afterInnings?matchId=" + matchId + (elsewhere ? "&elsewhere=true" : ""));
    }

    private static ModelAndView selectXi(Squad squad, Squad opposition, MatchType type, List<String> selected,
                                         String keeper, String error, Map<String, Object> model) {
        model.put("squad", squad);
        model.put("token", UUID.randomUUID());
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
        model.put("players", rows);
        model.put("opposition", opposition);
        model.put("oppositionXi", opposition.defaultTeam().players());
        model.put("type", type);
        if (error != null) {
            model.put("error", error);
        }
        return new ModelAndView("selectXI", model);
    }

    private Fixture getFixture(TeamsForm form) {
        Squad player = getSquad(form.team1());
        Squad opposition = getSquad(form.team2());
        if (player.id() == opposition.id()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A team can't play itself");
        }
        MatchType type;
        try {
            type = MatchType.valueOf(String.valueOf(form.type()));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No match type " + form.type());
        }
        return new Fixture(player, opposition, type);
    }

    private Squad getSquad(String id) {
        long squadId;
        try {
            squadId = Long.parseLong(String.valueOf(id));
        } catch (NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No team " + id);
        }
        Squad squad = teamRepository.getSquadById(squadId);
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
        putInningsInPlay(refusalAsHttpError(() -> matchSetup.startInnings(clientId, form.matchId(),
                form.battingTeamId(), form.bowlingTeamId())), model);
        return new ModelAndView("innings", model);
    }

    private static void putInningsInPlay(InningsView view, Map<String, Object> model) {
        model.put("matchId", view.matchId());
        putSaveWarning(view.saveWarning(), model);
        model.put("position", view.position());
        model.put("battingTeam", view.battingTeam());
        // While a wicket waits for the next batter one end is empty; the page then asks who goes in
        putBatter(model, "striker", view.striker(), view.scorecard());
        putBatter(model, "nonStriker", view.nonStriker(), view.scorecard());
        model.put("scorecard", view.scorecard());
        // The feed reads newest first
        model.put("commentary", view.commentary().reversed());
        model.put("bowlingTeam", view.bowlingTeam());
        if (view.playerBatting()) {
            model.put("playerBatting", true);
            model.put("nextBowler", view.nextBowler().name());
            model.put("nextBowlerType", view.nextBowler().bowlingAttributes().bowlingType());
            model.put("canDeclare", view.canDeclare());
            if (view.declareWarning() != null) {
                model.put("declareWarning", view.declareWarning());
            }
        } else {
            model.put("bowlers", view.controls().bowlers());
        }
        model.put("runs", view.runs());
        model.put("wickets", view.wickets());
        model.put("overs", view.scorecard().overs());
        model.put("runsPerOver", view.scorecard().runsPerOver());
        // Empty rather than absent, so the template can always resolve it
        model.put("requiredRunRate", view.requiredRunRate() == null ? "" : view.requiredRunRate());
        model.put("summary", view.summary());
        model.put("format", view.format().getLabel());
        model.put("multiDay", view.multiDay());
        model.put("day", view.day());
        model.put("nextBreak", view.nextBreak());
    }

    /**
     * @param warning what to tell the user about a match that isn't being saved, or {@code null} if there's nothing to
     */
    static void putSaveWarning(String warning, Map<String, Object> model) {
        // Mustache treats a missing value as false, so the templates keep the warning hidden without one
        if (warning != null) {
            model.put("saveWarning", warning);
        }
    }

    /**
     * Puts one end's batter on the page, e.g. as {@code striker}, {@code strikerHand}, {@code strikerScore} and
     * {@code strikerBalls}, or "New batter" with the rest blank if the end is waiting for one.
     */
    private static void putBatter(Map<String, Object> model, String end, InningsView.Batter batter,
                                  Scorecard scorecard) {
        model.put(end, batter == null ? "New batter" : batter.name());
        model.put(end + "Hand", batter == null ? "" : batter.hand());
        model.put(end + "Score", batter == null ? "" : batter.score());
        model.put(end + "Balls", batter == null ? "" : ballsFaced(scorecard, batter.name()));
    }

    /**
     * @return the balls a batter has faced, in brackets as they follow the runs, e.g. {@code (12)}
     */
    static String ballsFaced(Scorecard scorecard, String batter) {
        int balls = scorecard.batters().stream().filter(b -> b.name().equals(batter))
                .mapToInt(Scorecard.Batter::balls).findFirst().orElse(0);
        return "(" + balls + ")";
    }

    /**
     * Scorecards for each innings, each with the lead its batting side held once that innings was over.
     *
     * @param decided whether the match has been won or tied, when the result says how it ended and a lead after the last
     *                innings would only muddle it
     */
    static List<Scorecard> scorecardsWithLeads(List<Innings> innings, boolean decided) {
        Map<String, Integer> runsByTeam = new LinkedHashMap<>();
        List<Scorecard> cards = new ArrayList<>();
        for (Innings inningsDone : innings) {
            runsByTeam.merge(inningsDone.getBattingTeam().name(), inningsDone.getRuns(), Integer::sum);
            cards.add(Scorecard.of(inningsDone).withLead(lead(runsByTeam)));
        }
        if (decided) {
            cards.set(cards.size() - 1, cards.getLast().withLead(""));
        }
        return cards;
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

    private static void putInterval(Match match, Map<String, Object> model) {
        // Mustache treats a missing value as false, so the templates can test for the break with {{#interval}}
        BreakInPlay interval = match.currentBreak();
        if (interval != null) {
            model.put("interval", interval);
            if (interval.detail() != null) {
                model.put("breakDetail", interval.detail());
            }
        }
    }

    @PostMapping("/afterInnings")
    public ModelAndView afterInnings(@ModelAttribute MatchIdForm form, HttpServletRequest request,
                                     HttpServletResponse response, Map<String, Object> model) {
        return afterInnings(form.matchId(), clientSession.clientId(request, response), model);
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
        model.put("elsewhere", elsewhere);
        return afterInnings(matchId, clientSession.clientId(request, response), model);
    }

    ModelAndView afterInnings(long matchId, UUID clientId, Map<String, Object> model) {
        Match m = refusalAsHttpError(() -> matchSetup.afterInnings(clientId, matchId));
        MatchDto match = MatchDto.fromMatch(clientId, m);
        MatchResult result = m.result();
        boolean decided = result != null && !result.drawn();
        List<Scorecard> scorecards = scorecardsWithLeads(match.innings, decided);
        model.put("innings", scorecards);
        model.put("matchId", match.matchId);
        putSaveWarning(matchService.saveWarning(clientId, matchId), model);
        if (result != null) {
            AfterInningsPage.putResult(m, result, scorecards, model);
            return new ModelAndView("endMatch", model);
        }
        AfterInningsPage.putBreak(m, scorecards, model);
        String summary = m.situation();
        Team next = m.nextBattingTeam();
        if (next == null) {
            // Only the follow-on leaves the choice open once the match has begun, and the user's side has it
            model.put("followOnChoice", true);
            model.put("playerTeamId", match.playerTeamId);
            model.put("oppositionTeamId", match.oppositionTeamId);
            summary += ". You can enforce the follow-on";
        } else {
            Team bowling = next.equals(m.playerTeam()) ? m.opposingTeam() : m.playerTeam();
            model.put("nextBattingTeamId", next.id());
            model.put("nextBowlingTeamId", bowling.id());
            if (m.isFollowOnAvailable()) {
                summary += ". " + bowling.name() + " enforce the follow-on";
            }
        }
        model.put("summary", summary);
        putInterval(m, model);
        return new ModelAndView("betweenInnings", model);
    }

    private static <T> T refusalAsHttpError(Supplier<T> request) {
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

    private record TeamsForm(String team1, String team2, String type) {
    }

    /**
     * A squad member on the XI selection page.
     */
    public record SquadPlayer(Player player, boolean selected, boolean keeping) {
    }

    private record Fixture(Squad player, Squad opposition, MatchType type) {
    }

    private record TossForm(long matchId, String call) {
    }

    private record StartInningsForm(long matchId, long battingTeamId, long bowlingTeamId) {
    }

    private record MatchIdForm(long matchId) {
    }

}
