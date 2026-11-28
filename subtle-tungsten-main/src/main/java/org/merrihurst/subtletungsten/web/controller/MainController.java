package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.BasedOnPreviousSpellBowlerChooser;
import org.merrihurst.subtletungsten.api.dto.toclient.InningsState;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchStarted;
import org.merrihurst.subtletungsten.api.dto.toserver.MatchDto;
import org.merrihurst.subtletungsten.api.dto.toserver.StartInnings;
import org.merrihurst.subtletungsten.model.Interval;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Squad;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import jakarta.servlet.http.HttpSession;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.merrihurst.subtletungsten.repository.TeamRepository;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.merrihurst.subtletungsten.web.Scorecard;
import org.merrihurst.subtletungsten.web.stompwebsocket.MatchStateController;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus.COMPLETE;

@RestController
public class MainController {

    private final ClientSession clientSession;
    private final TeamRepository teamRepository;
    private final MatchRepository matchRepository;

    public MainController(ClientSession clientSession, TeamRepository teamRepository, MatchRepository matchRepository) {
        this.clientSession = clientSession;
        this.teamRepository = teamRepository;
        this.matchRepository = matchRepository;
    }

    @GetMapping("/")
    public ModelAndView home(HttpSession session, Map<String, Object> model) {
        UUID clientId = clientSession.clientId(session);
        List<MatchDto> incompleteMatches = matchRepository.getMatches(clientId).stream()
                .filter(m -> !m.isComplete())
                .map(m -> MatchDto.fromMatch(clientId, m))
                .toList();
        model.put("matches", incompleteMatches);
        return new ModelAndView("index", model);
    }

    @GetMapping("/teams")
    public ModelAndView getTeams(Map<String, Object> model) {
        model.put("teams", teamRepository.getAllSquads());
        model.put("matchTypes", MatchType.values());

        return new ModelAndView("teams", model);
    }

    /**
     * Shows the player's squad so they can pick an XI. The opposition plays its default XI.
     */
    @PostMapping("/teams")
    public ModelAndView chooseXi(@ModelAttribute TeamsForm body, Map<String, Object> model) {
        Fixture fixture = getFixture(body);
        Squad squad = fixture.player();
        return selectXi(squad, fixture.opposition(), fixture.type(), squad.defaultTeam().players().stream().map(Player::name).toList(), null, model);
    }

    @PostMapping("/selectXI")
    public ModelAndView startMatch(@ModelAttribute TeamsForm body, @RequestParam(name = "players", required = false) List<String> players,
                                   HttpSession session, Map<String, Object> model) {
        Fixture fixture = getFixture(body);
        Squad playerSquad = fixture.player();
        Squad oppositionSquad = fixture.opposition();
        MatchType type = fixture.type();
        List<String> picked = players == null ? List.of() : players;
        Team playerTeam;
        try {
            playerTeam = playerSquad.pick(picked);
        } catch (IllegalArgumentException e) {
            return selectXi(playerSquad, oppositionSquad, type, picked, e.getMessage(), model);
        }
        UUID clientId = clientSession.clientId(session);
        Match match = matchRepository.createMatch(clientId, playerTeam, oppositionSquad.defaultTeam(), type);
        model.put("playerTeam", match.playerTeam().name());
        model.put("oppositionTeam", match.opposingTeam().name());
        model.put("playerTeamId", match.playerTeam().id());
        model.put("oppositionTeamId", match.opposingTeam().id());
        model.put("matchId", match.id());

        return new ModelAndView("newMatch", model);
    }

    private static ModelAndView selectXi(Squad squad, Squad opposition, MatchType type, List<String> selected, String error,
                                         Map<String, Object> model) {
        model.put("squad", squad);
        // The picked players come first, in batting order, then the rest of the squad
        Map<String, Player> byName = squad.players().stream().collect(Collectors.toMap(Player::name, p -> p, (a, b) -> a));
        List<SquadPlayer> rows = new ArrayList<>(selected.stream().distinct().map(byName::get).filter(Objects::nonNull)
                .map(p -> new SquadPlayer(p, true)).toList());
        squad.players().stream().filter(p -> !selected.contains(p.name())).forEach(p -> rows.add(new SquadPlayer(p, false)));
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
     * Starts the next innings and shows it in play. Whichever side the user's team is on, they play it over by over:
     * choosing their bowlers, or batting against bowlers chosen for the opposition.
     * <p>
     * If that innings has already started, e.g. because the page was refreshed, which posts the form again, it's shown
     * where it has got to instead.
     */
    @PostMapping("/startInnings")
    public ModelAndView startInnings(@ModelAttribute StartInningsForm form, HttpSession session, Map<String, Object> model) {
        UUID clientId = clientSession.clientId(session);
        Match match = findMatch(clientId, form.matchId());
        Innings latest = match.getLatestInnings();
        boolean alreadyStarted = latest != null && !COMPLETE.equals(latest.getStatus())
                && latest.getBattingTeam().id() == form.battingTeamId() && latest.getBowlingTeam().id() == form.bowlingTeamId();
        if (!alreadyStarted) {
            StartInnings body = new StartInnings();
            body.clientId = clientId;
            body.matchId = form.matchId();
            body.battingTeamId = form.battingTeamId();
            body.bowlingTeamId = form.bowlingTeamId();
            this.startInnings(body);
            match = findMatch(clientId, form.matchId());
        }
        Innings innings = match.getLatestInnings();
        synchronized (innings) {
            putInningsInPlay(match, innings, model);
        }
        return new ModelAndView("blah", model);
    }

    private static void putInningsInPlay(Match match, Innings innings, Map<String, Object> model) {
        Team battingTeam = innings.getBattingTeam();
        Team bowlingTeam = innings.getBowlingTeam();
        Map<String, Integer> scores = new InningsState(innings, null, null, null, false, null).getPlayerToScore();
        model.put("matchId", match.id());
        model.put("battingTeam", battingTeam.name());
        Player striker = innings.nextStriker();
        Player nonStriker = innings.nextNonStriker();
        // While a wicket waits for the next batter there's nobody on strike; the page then asks for one
        model.put("striker", striker == null ? "New batter" : striker.name());
        model.put("strikerHand", striker == null ? "" : striker.battingAttributes().hand().description());
        model.put("strikerScore", striker == null ? "" : scores.get(striker.name()));
        model.put("nonStriker", nonStriker.name());
        model.put("nonStrikerHand", nonStriker.battingAttributes().hand().description());
        model.put("nonStrikerScore", scores.get(nonStriker.name()));
        model.put("bowlingTeam", bowlingTeam.name());
        if (battingTeam.equals(match.playerTeam())) {
            Player bowler = innings.getPartOver() != null ? innings.getPartOver().bowler()
                    : new BasedOnPreviousSpellBowlerChooser().apply(bowlingTeam, innings.getOvers());
            model.put("playerBatting", true);
            model.put("nextBowler", bowler.name());
            model.put("nextBowlerType", bowler.bowlingAttributes().bowlingType());
            model.put("canDeclare", innings.canDeclare());
            String warning = innings.canDeclare() ? MatchStateController.declareWarning(match) : null;
            if (warning != null) {
                model.put("declareWarning", warning);
            }
        } else {
            model.put("bowlers", bowlingTeam.players().stream().filter(p -> !p.equals(bowlingTeam.wicketkeeper())).toList());
        }
        model.put("runs", innings.getRuns());
        model.put("wickets", innings.getWickets());
        model.put("overs", Scorecard.of(innings).overs());
        model.put("summary", match.situation());
        model.put("multiDay", match.type().isMultiDay());
        model.put("day", match.day());
        model.put("nextBreak", match.nextBreakSummary());
    }

    private void startInnings(StartInnings startInnings) {
        Match match = findMatch(startInnings.clientId, startInnings.matchId);
        if (match.isComplete()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Match " + startInnings.matchId + " is over");
        }
        requireLatestInningsComplete(match);

        Team bowlingTeam = teamInMatch(match, startInnings.bowlingTeamId);
        Team battingTeam = teamInMatch(match, startInnings.battingTeamId);
        if (bowlingTeam.equals(battingTeam)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A team can't bowl to itself");
        }
        Team due = match.nextBattingTeam();
        if (due != null && !due.equals(battingTeam)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, battingTeam.name() + " batted last; it's " + due.name() + "'s turn");
        }
        Innings innings = new Innings(bowlingTeam, battingTeam, overs -> false, match.type());
        if (match.isFinalInningsNext()) {
            // Only the last innings of a match can end early, as soon as the batting side has passed the target
            innings.setRunsToWin(match.runsFor(bowlingTeam) - match.runsFor(battingTeam) + 1);
        }
        // The innings can't outlast the match
        innings.setMaxOvers(match.maxOversForNextInnings());
        matchRepository.addInnings(startInnings.clientId, startInnings.matchId, innings);
    }

    private static void requireLatestInningsComplete(Match match) {
        Innings latest = match.getLatestInnings();
        if (latest != null && !COMPLETE.equals(latest.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An innings is still in progress in match " + match.id());
        }
    }

    /**
     * Scorecards for each innings, each with the lead its batting side held once that innings was over.
     */
    static List<Scorecard> scorecardsWithLeads(List<Innings> innings) {
        Map<String, Integer> runsByTeam = new LinkedHashMap<>();
        List<Scorecard> cards = new ArrayList<>();
        for (Innings inningsDone : innings) {
            runsByTeam.merge(inningsDone.getBattingTeam().name(), inningsDone.getRuns(), Integer::sum);
            cards.add(Scorecard.of(inningsDone).withLead(lead(runsByTeam)));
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
        Interval interval = match.currentInterval();
        if (interval != null) {
            model.put("interval", interval);
        }
    }

    @PostMapping("/afterInnings")
    public ModelAndView afterInnings(@ModelAttribute MatchIdForm form, HttpSession session, Map<String, Object> model) {
        return afterInnings(form.matchId(), clientSession.clientId(session), model);
    }

    private ModelAndView afterInnings(long matchId, UUID clientId, Map<String, Object> model) {
        Match m = findMatch(clientId, matchId);
        if (m.getLatestInnings() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No innings has been played in match " + matchId);
        }
        requireLatestInningsComplete(m);
        MatchDto match = MatchDto.fromMatch(clientId, m);
        List<Innings> innings = match.innings;
        model.put("innings", scorecardsWithLeads(innings));
        model.put("matchId", match.matchId);
        MatchResult result = m.result();
        if (result != null) {
            if (result.drawn()) {
                model.put("firstTeam", m.playerTeam());
                model.put("secondTeam", m.opposingTeam());
                model.put("firstRuns", result.winnerRuns());
                model.put("secondRuns", result.loserRuns());
                model.put("days", m.type().getDays());
                return new ModelAndView("endMatchDraw", model);
            }
            if (result.isTie()) {
                model.put("firstTeam", m.playerTeam());
                model.put("secondTeam", m.opposingTeam());
                model.put("runs", result.winnerRuns());
                return new ModelAndView("endMatchTie", model);
            }
            model.put("winningTeam", result.winner());
            model.put("losingTeam", result.loser());
            model.put("winningRuns", result.winnerRuns());
            model.put("losingRuns", result.loserRuns());
            model.put("margin", result.margin());
            return new ModelAndView("endMatchWin", model);
        }
        Team playerTeam = m.playerTeam();
        Team oppositionTeam = m.opposingTeam();
        // We should never get here with an empty list
        long lastBattingTeamId = innings.getLast().getBattingTeam().id();
        long playerTeamId = match.playerTeamId;
        if (lastBattingTeamId == playerTeamId) {
            model.put("nextBattingTeamId", match.oppositionTeamId);
            model.put("nextBowlingTeamId", playerTeamId);
        } else {
            model.put("nextBattingTeamId", playerTeamId);
            model.put("nextBowlingTeamId", match.oppositionTeamId);
        }
        model.put("summary", m.situation());
        putInterval(m, model);
        return new ModelAndView("betweenInnings", model);
    }

    /**
     * @return the XI the side is playing in this match, which can differ from the squad's default XI
     */
    private static Team teamInMatch(Match match, long teamId) {
        if (match.playerTeam().id() == teamId) {
            return match.playerTeam();
        }
        if (match.opposingTeam().id() == teamId) {
            return match.opposingTeam();
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Team " + teamId + " isn't playing in match " + match.id());
    }

    private Match findMatch(UUID clientId, long matchId) {
        Match match = matchRepository.getMatch(clientId, matchId);
        if (match == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No match " + matchId + " for this session");
        }
        return match;
    }

    @PostMapping("/newmatch")
    public String newMatchConfirmed(@ModelAttribute MatchStarted matchStarted) {
        return Long.toString(matchStarted.matchId);
    }

    private record TeamsForm(String team1, String team2, String type) {
    }

    /**
     * A squad member on the XI selection page.
     */
    public record SquadPlayer(Player player, boolean selected) {
    }

    private record Fixture(Squad player, Squad opposition, MatchType type) {
    }

    private record StartInningsForm(long matchId, long battingTeamId, long bowlingTeamId) {
    }

    private record MatchIdForm(long matchId) {
    }

}
