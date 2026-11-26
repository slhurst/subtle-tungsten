package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.BasedOnPreviousSpellBowlerChooser;
import org.merrihurst.subtletungsten.BowlerChooser;
import org.merrihurst.subtletungsten.InningsCalculator;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchStarted;
import org.merrihurst.subtletungsten.api.dto.toserver.MatchDto;
import org.merrihurst.subtletungsten.api.dto.toserver.StartInnings;
import org.merrihurst.subtletungsten.api.dto.toserver.StartMatch;
import org.merrihurst.subtletungsten.model.Interval;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import jakarta.servlet.http.HttpSession;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.merrihurst.subtletungsten.repository.TeamRepository;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.merrihurst.subtletungsten.web.Scorecard;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus.COMPLETE;

@RestController
public class MainController {

    private final ClientSession clientSession;
    private final TeamRepository teamRepository;
    private final MatchRepository matchRepository;
    private final InningsCalculator inningsCalculator;

    public MainController(ClientSession clientSession, TeamRepository teamRepository, MatchRepository matchRepository, InningsCalculator inningsCalculator) {
        this.clientSession = clientSession;
        this.teamRepository = teamRepository;
        this.matchRepository = matchRepository;
        this.inningsCalculator = inningsCalculator;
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
        List<Team> teams = teamRepository.getAllTeams();

        model.put("teams", teams);
        model.put("matchTypes", MatchType.values());

        return new ModelAndView("teams", model);
    }

    @PostMapping("/teams")
    public ModelAndView startMatch(@ModelAttribute TeamsForm body, HttpSession session, Map<String, Object> model) {
        StartMatch m = new StartMatch(clientSession.clientId(session), Long.parseLong(body.team1()), Long.parseLong(body.team2()), MatchType.valueOf(body.type()));
        MatchStarted matchStarted = this.startMatch(m);
        model.put("playerTeam", matchStarted.playerTeam.name());
        model.put("oppositionTeam", matchStarted.oppositionTeam.name());
        model.put("playerTeamId", matchStarted.playerTeam.id());
        model.put("oppositionTeamId", matchStarted.oppositionTeam.id());
        model.put("matchId", matchStarted.matchId);

        return new ModelAndView("newMatch", model);
    }

    private MatchStarted startMatch(StartMatch startMatch) {
        Team playerTeam = teamRepository.getTeamById(startMatch.playerTeamId);
        Team oppositionTeam = teamRepository.getTeamById(startMatch.oppositionTeamId);
        //TODO: somewhere, validate that the client exists - document imagined handshake contract with clients
        Match match = matchRepository.createMatch(startMatch.clientId, playerTeam, oppositionTeam, startMatch.type);
        return new MatchStarted(match.id(), match.playerTeam(), match.opposingTeam());
    }

    @PostMapping("/startInnings")
    public ModelAndView startInnings(@ModelAttribute StartInningsForm form, HttpSession session, Map<String, Object> model) {
        UUID clientId = clientSession.clientId(session);
        Team battingTeam = getTeam(form.battingTeamId());

        StartInnings body = new StartInnings();
        body.clientId = clientId;
        body.matchId = form.matchId();
        body.battingTeamId = form.battingTeamId();
        body.bowlingTeamId = form.bowlingTeamId();
        body.autoBowler = form.autoBowler();
        this.startInnings(body);
        if (form.autoBowler()) {
            return playAutoInnings(clientId, form.matchId(), model);
        } else {
            Match match = findMatch(clientId, form.matchId());
            model.put("matchId", form.matchId());
            model.put("battingTeam", battingTeam.name());
            Player striker = battingTeam.players().getFirst();
            Player nonStriker = battingTeam.players().get(1);
            model.put("striker", striker.name());
            model.put("strikerHand", striker.battingAttributes().hand().description());
            model.put("nonStriker", nonStriker.name());
            model.put("nonStrikerHand", nonStriker.battingAttributes().hand().description());
            Team bowlingTeam = getTeam(form.bowlingTeamId());
            model.put("bowlingTeam", bowlingTeam.name());
            model.put("bowlers", bowlingTeam.players().stream().filter(p -> !p.wicketkeeper()).toList());
            model.put("runs", 0);
            model.put("wickets", 0);
            model.put("overs", 0);
            model.put("summary", match.situation());
            model.put("strikerScore", 0);
            model.put("nonStrikerScore", 0);
            model.put("multiDay", match.type().isMultiDay());
            model.put("day", match.day());
            return new ModelAndView("blah", model);
        }
    }

    private void startInnings(StartInnings startInnings) {
        Match match = findMatch(startInnings.clientId, startInnings.matchId);
        if (match.isComplete()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Match " + startInnings.matchId + " is over");
        }
        requireLatestInningsComplete(match);

        Team bowlingTeam = teamRepository.getTeamById(startInnings.bowlingTeamId);
        Team battingTeam = teamRepository.getTeamById(startInnings.battingTeamId);
        Innings innings = new Innings(bowlingTeam, battingTeam, overs -> false, match.type());
        if (match.isFinalInningsNext()) {
            // Only the last innings of a match can end early, as soon as the batting side has passed the target
            innings.setRunsToWin(match.runsFor(bowlingTeam) - match.runsFor(battingTeam) + 1);
        }
        // The innings can't outlast the match
        innings.setMaxOvers(match.maxOversForNextInnings());
        matchRepository.addInnings(startInnings.clientId, startInnings.matchId, innings);
    }

    /**
     * Resumes the automatically bowled innings after a break in play. The form says which break it's resuming from, so
     * a repeated request (a double click, or a refresh resending the form) shows where play has got to rather than
     * playing on through the next break.
     */
    @PostMapping("/continueInnings")
    public ModelAndView continueInnings(@ModelAttribute ContinueInningsForm form, HttpSession session, Map<String, Object> model) {
        UUID clientId = clientSession.clientId(session);
        Match match = findMatch(clientId, form.matchId());
        Innings innings = match.getLatestInnings();
        if (innings == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No innings in progress for match " + form.matchId());
        }
        synchronized (innings) {
            boolean atThisBreak = match.currentInterval() != null && match.oversElapsed() == form.oversElapsed();
            if (atThisBreak) {
                return playAutoInnings(clientId, form.matchId(), model);
            }
            if (COMPLETE.equals(innings.getStatus())) {
                return afterInnings(form.matchId(), clientId, model);
            }
            if (match.currentInterval() != null) {
                return showInterval(match, model);
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Play isn't stopped for a break in match " + form.matchId());
        }
    }

    /**
     * Bowls the latest innings automatically until it ends or there's a break in play, then shows where the match stands.
     */
    private ModelAndView playAutoInnings(UUID clientId, long matchId, Map<String, Object> model) {
        Match match = findMatch(clientId, matchId);
        Innings innings = match.getLatestInnings();
        BowlerChooser bowlerChooser = new BasedOnPreviousSpellBowlerChooser();
        // Requests for the same innings take turns, so each one sees where the last left off
        synchronized (innings) {
            while (!COMPLETE.equals(innings.getStatus())) {
                Player bowler = bowlerChooser.apply(innings.getBowlingTeam(), innings.getOvers());
                inningsCalculator.calculateNextOver(innings, bowler);
                if (match.currentInterval() != null) {
                    break;
                }
            }
        }
        if (COMPLETE.equals(innings.getStatus())) {
            return afterInnings(matchId, clientId, model);
        }
        return showInterval(match, model);
    }

    private static ModelAndView showInterval(Match match, Map<String, Object> model) {
        putInterval(match, model);
        model.put("innings", match.inningses().stream().map(Scorecard::of).toList());
        model.put("matchId", match.id());
        model.put("oversElapsed", match.oversElapsed());
        model.put("summary", match.situation());
        return new ModelAndView("interval", model);
    }

    private static void requireLatestInningsComplete(Match match) {
        Innings latest = match.getLatestInnings();
        if (latest != null && !COMPLETE.equals(latest.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An innings is still in progress in match " + match.id());
        }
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
        model.put("innings", innings.stream().map(Scorecard::of).toList());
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
            model.put("autoBowler", false);
        } else {
            model.put("nextBattingTeamId", playerTeamId);
            model.put("nextBowlingTeamId", match.oppositionTeamId);
            model.put("autoBowler", true);
        }
        model.put("summary", m.situation());
        putInterval(m, model);
        return new ModelAndView("betweenInnings", model);
    }

    private Team getTeam(long teamId) {
        return teamRepository.getTeamById(teamId);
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

    private record StartInningsForm(long matchId, long battingTeamId, long bowlingTeamId, boolean autoBowler) {
    }

    private record MatchIdForm(long matchId) {
    }

    private record ContinueInningsForm(long matchId, int oversElapsed) {
    }
}
