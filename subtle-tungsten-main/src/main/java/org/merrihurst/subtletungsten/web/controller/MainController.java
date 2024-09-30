package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.BasedOnPreviousSpellBowlerChooser;
import org.merrihurst.subtletungsten.BowlerChooser;
import org.merrihurst.subtletungsten.InningsCalculator;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.repository.ClientRepository;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.merrihurst.subtletungsten.repository.TeamRepository;
import org.merrihurst.subtletungsten.web.stompwebsocket.MatchStateController;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchStarted;
import org.merrihurst.subtletungsten.api.dto.toserver.MatchDto;
import org.merrihurst.subtletungsten.api.dto.toserver.RegisterClientDto;
import org.merrihurst.subtletungsten.api.dto.toserver.StartMatch;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;

import org.merrihurst.subtletungsten.model.players.Team;

import java.util.*;
import java.util.stream.Collectors;

import static org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus.COMPLETE;

@RestController
public class MainController {

    private static UUID clientId;
    private static final Logger logger = LoggerFactory.getLogger(MainController.class);
    private final MatchStateController matchStateController;
    private final TeamRepository teamRepository;
    private final MatchRepository matchRepository;
    private final ClientRepository clientRepository;
    private final InningsCalculator inningsCalculator;

    @Autowired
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
                .filter(Match::isComplete)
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
    public ModelAndView startMatch(@ModelAttribute TeamsResponse body, Map<String, Object> model) {
        //curl --silent -X POST -H "Content-type:application/json" -d '{"clientBaseEndpoint":"themoon"}' localhost:5000/registerclient
        if (clientId == null) {
            initialiseClientId();
        }
        StartMatch m = new StartMatch(clientId, Long.parseLong(body.team1), Long.parseLong(body.team2), MatchType.valueOf(body.type));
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
        RegisterClientDto registerClientDto = new RegisterClientDto();
        registerClientDto.clientBaseEndpoint = "http://localhost:8080"; //TODO this is now obvious nonsense
        clientId = clientRepository.addClient(registerClientDto.clientBaseEndpoint);
        matchStateController.setClientId(clientId);
    }

    @PostMapping("/startInnings")
    public ModelAndView startInnings(@ModelAttribute StartInnings startInnings, Map<String, Object> model) {
        Team battingTeam = getTeam(startInnings.battingTeamId);

        org.merrihurst.subtletungsten.api.dto.toserver.StartInnings body = new org.merrihurst.subtletungsten.api.dto.toserver.StartInnings();
        body.clientId = clientId;
        body.matchId = startInnings.matchId;
        body.battingTeamId = startInnings.getBattingTeamId();
        body.bowlingTeamId = startInnings.getBowlingTeamId();
        body.autoBowler = startInnings.isAutoBowler();
        this.startInnings(body);
        if (startInnings.isAutoBowler()) {
            MatchIdWrapper wrapper = new MatchIdWrapper();
            wrapper.matchId = startInnings.matchId;
            return afterInnings(wrapper, model);
        } else {
            model.put("battingTeam", battingTeam.name());
            model.put("striker", battingTeam.players().get(0).getName());
            model.put("nonStriker", battingTeam.players().get(1).getName());
            Team bowlingTeam = getTeam(startInnings.bowlingTeamId);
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

    private void startInnings(org.merrihurst.subtletungsten.api.dto.toserver.StartInnings startInnings) {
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
    public ModelAndView afterInnings(@ModelAttribute MatchIdWrapper wrapper, Map<String, Object> model) {
        MatchDto match = getMatch(wrapper.matchId);
        List<Innings> innings = match.innings;
        model.put("innings", innings);
        model.put("matchId", match.matchId);
        Map<Team, Integer> teamToRuns = innings.stream().collect(Collectors.groupingBy(Innings::getBattingTeam, Collectors.summingInt(Innings::getRuns)));
        Team playerTeam = teamRepository.getTeamById(match.playerTeamId);
        Team oppositionTeam = teamRepository.getTeamById(match.oppositionTeamId);
        int playerTeamRuns = teamToRuns.getOrDefault(playerTeam, 0);
        int oppositionTeamRuns = teamToRuns.getOrDefault(oppositionTeam, 0);
        if (match.complete) {
            if (Objects.equals(playerTeamRuns, oppositionTeamRuns)) {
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
        long lastBattingTeamId = innings.get(innings.size() - 1).getBattingTeam().id();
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

    private static final class TeamsResponse {
        private String team1;
        private String team2;
        private String type;

        private TeamsResponse() {
        }

        public void setTeam1(String team1) {
            this.team1 = team1;
        }

        public void setTeam2(String team2) {
            this.team2 = team2;
        }

        public void setType(String type) {
            this.type = type;
        }
    }

    private static final class StartInnings {
        private long matchId;
        private long battingTeamId;
        private long bowlingTeamId;
        private boolean autoBowler;

        public StartInnings() {
        }

        public long getMatchId() {
            return matchId;
        }

        public void setMatchId(long matchId) {
            this.matchId = matchId;
        }

        public long getBattingTeamId() {
            return battingTeamId;
        }

        public void setBattingTeamId(long battingTeamId) {
            this.battingTeamId = battingTeamId;
        }

        public long getBowlingTeamId() {
            return bowlingTeamId;
        }

        public void setBowlingTeamId(long bowlingTeamId) {
            this.bowlingTeamId = bowlingTeamId;
        }

        public boolean isAutoBowler() {
            return autoBowler;
        }

        public void setAutoBowler(boolean autoBowler) {
            this.autoBowler = autoBowler;
        }
    }

    private static final class MatchIdWrapper {
        private long matchId;

        public MatchIdWrapper() {
        }

        public long getMatchId() {
            return matchId;
        }

        public void setMatchId(long matchId) {
            this.matchId = matchId;
        }
    }

}