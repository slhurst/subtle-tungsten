package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.BasedOnPreviousSpellBowlerChooser;
import org.merrihurst.subtletungsten.BowlerChooser;
import org.merrihurst.subtletungsten.InningsCalculator;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchStarted;
import org.merrihurst.subtletungsten.api.dto.toserver.MatchDto;
import org.merrihurst.subtletungsten.api.dto.toserver.StartInnings;
import org.merrihurst.subtletungsten.api.dto.toserver.StartMatch;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.repository.ClientRepository;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.merrihurst.subtletungsten.repository.TeamRepository;
import org.merrihurst.subtletungsten.web.stompwebsocket.MatchStateController;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.ModelAndView;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus.COMPLETE;

@RestController
public class MainController {

    private static UUID clientId;
    private final MatchStateController matchStateController;
    private final TeamRepository teamRepository;
    private final MatchRepository matchRepository;
    private final ClientRepository clientRepository;
    private final InningsCalculator inningsCalculator;

    public MainController(MatchStateController matchStateController, TeamRepository teamRepository, MatchRepository matchRepository, ClientRepository clientRepository, InningsCalculator inningsCalculator) {
        this.matchStateController = matchStateController;
        this.teamRepository = teamRepository;
        this.matchRepository = matchRepository;
        this.clientRepository = clientRepository;
        this.inningsCalculator = inningsCalculator;
    }

    @GetMapping("/")
    public ModelAndView home(Map<String, Object> model) {
        if (clientId == null) {
            initialiseClientId();
        }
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
    public ModelAndView startMatch(@ModelAttribute TeamsForm body, Map<String, Object> model) {
        if (clientId == null) {
            initialiseClientId();
        }
        StartMatch m = new StartMatch(clientId, Long.parseLong(body.team1()), Long.parseLong(body.team2()), MatchType.valueOf(body.type()));
        MatchStarted matchStarted = this.startMatch(m);
        model.put("playerTeam", matchStarted.playerTeam.name());
        model.put("oppositionTeam", matchStarted.oppositionTeam.name());
        model.put("playerTeamId", matchStarted.playerTeam.id());
        model.put("oppositionTeamId", matchStarted.oppositionTeam.id());
        model.put("matchId", matchStarted.matchId);
        matchStateController.setMatchId(matchStarted.matchId);

        return new ModelAndView("newMatch", model);
    }

    private MatchStarted startMatch(StartMatch startMatch) {
        Team playerTeam = teamRepository.getTeamById(startMatch.playerTeamId);
        Team oppositionTeam = teamRepository.getTeamById(startMatch.oppositionTeamId);
        //TODO: somewhere, validate that the client exists - document imagined handshake contract with clients
        Match match = matchRepository.createMatch(startMatch.clientId, playerTeam, oppositionTeam, startMatch.type);
        return new MatchStarted(match.id(), match.playerTeam(), match.opposingTeam());
    }

    private void initialiseClientId() {
        clientId = clientRepository.addClient("http://localhost:8080"); //TODO this is now obvious nonsense
        matchStateController.setClientId(clientId);
    }

    @PostMapping("/startInnings")
    public ModelAndView startInnings(@ModelAttribute StartInningsForm form, Map<String, Object> model) {
        Team battingTeam = getTeam(form.battingTeamId());

        StartInnings body = new StartInnings();
        body.clientId = clientId;
        body.matchId = form.matchId();
        body.battingTeamId = form.battingTeamId();
        body.bowlingTeamId = form.bowlingTeamId();
        body.autoBowler = form.autoBowler();
        this.startInnings(body);
        if (form.autoBowler()) {
            return afterInnings(new MatchIdForm(form.matchId()), model);
        } else {
            model.put("battingTeam", battingTeam.name());
            model.put("striker", battingTeam.players().getFirst().getName());
            model.put("nonStriker", battingTeam.players().get(1).getName());
            Team bowlingTeam = getTeam(form.bowlingTeamId());
            model.put("bowlingTeam", bowlingTeam.name());
            model.put("bowlers", bowlingTeam.players());
            model.put("runs", 0);
            model.put("wickets", 0);
            model.put("overs", 0);
            model.put("strikerScore", 0);
            model.put("nonStrikerScore", 0);
            return new ModelAndView("blah", model);
        }
    }

    private void startInnings(StartInnings startInnings) {
        Match match = matchRepository.getMatch(startInnings.clientId, startInnings.matchId);

        Team bowlingTeam = teamRepository.getTeamById(startInnings.bowlingTeamId);
        Team battingTeam = teamRepository.getTeamById(startInnings.battingTeamId);
        Innings innings = new Innings(bowlingTeam, battingTeam, overs -> false, match.type());
        matchRepository.addInnings(startInnings.clientId, startInnings.matchId, innings);
        if (startInnings.autoBowler) {
            BowlerChooser bowlerChooser = new BasedOnPreviousSpellBowlerChooser();
            while (!COMPLETE.equals(innings.getStatus())) {
                Player bowler = bowlerChooser.apply(bowlingTeam, innings.getOvers());
                inningsCalculator.calculateNextOver(innings, bowler);
            }
        }
    }

    @PostMapping("/afterInnings")
    public ModelAndView afterInnings(@ModelAttribute MatchIdForm form, Map<String, Object> model) {
        MatchDto match = getMatch(form.matchId());
        List<Innings> innings = match.innings;
        model.put("innings", innings);
        model.put("matchId", match.matchId);
        Map<Team, Integer> teamToRuns = innings.stream().collect(Collectors.groupingBy(Innings::getBattingTeam, Collectors.summingInt(Innings::getRuns)));
        Team playerTeam = teamRepository.getTeamById(match.playerTeamId);
        Team oppositionTeam = teamRepository.getTeamById(match.oppositionTeamId);
        int playerTeamRuns = teamToRuns.getOrDefault(playerTeam, 0);
        int oppositionTeamRuns = teamToRuns.getOrDefault(oppositionTeam, 0);
        if (match.complete) {
            if (playerTeamRuns == oppositionTeamRuns) {
                model.put("firstTeam", playerTeam);
                model.put("secondTeam", oppositionTeam);
                model.put("runs", playerTeamRuns);
                return new ModelAndView("endMatchTie", model);
            } else if (playerTeamRuns > oppositionTeamRuns) {
                model.put("winningTeam", playerTeam);
                model.put("losingTeam", oppositionTeam);
                model.put("winningRuns", playerTeamRuns);
                model.put("losingRuns", oppositionTeamRuns);
                return new ModelAndView("endMatchWin", model);
            } else {
                model.put("winningTeam", oppositionTeam);
                model.put("losingTeam", playerTeam);
                model.put("winningRuns", oppositionTeamRuns);
                model.put("losingRuns", playerTeamRuns);
                return new ModelAndView("endMatchWin", model);
            }
        }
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
        if (playerTeamRuns > oppositionTeamRuns) {
            model.put("firstTeam", playerTeam);
            model.put("secondTeam", oppositionTeam);
            model.put("runs", playerTeamRuns - oppositionTeamRuns);
        } else {
            model.put("firstTeam", oppositionTeam);
            model.put("secondTeam", playerTeam);
            model.put("runs", oppositionTeamRuns - playerTeamRuns);
        }
        //TODO: add score summary (i.e. leads by, need x to win, won by)
        return new ModelAndView("betweenInnings", model);
    }

    private Team getTeam(long teamId) {
        return teamRepository.getTeamById(teamId);
    }

    private MatchDto getMatch(long matchId) {
        return MatchDto.fromMatch(clientId, matchRepository.getMatch(clientId, matchId));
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
}
