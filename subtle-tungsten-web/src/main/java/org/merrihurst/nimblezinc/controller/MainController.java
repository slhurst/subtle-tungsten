package org.merrihurst.nimblezinc.controller;

import kong.unirest.*;
import org.merrihurst.nimblezinc.messaging.stompwebsocket.MatchStateController;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchStarted;
import org.merrihurst.subtletungsten.api.dto.toserver.MatchDto;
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

@RestController
public class MainController {

    private static UUID clientId;
    private static final Logger logger = LoggerFactory.getLogger(MainController.class);
    private final MatchStateController matchStateController;

    @Autowired
    public MainController(MatchStateController matchStateController) {
        this.matchStateController = matchStateController;
    }

    @GetMapping("/")
    public ModelAndView home(Map<String, Object> model) {
        if (clientId == null) {
            initialiseClientId();
        }
        GetRequest getRequest = Unirest.get("http://localhost:5000/matches/"+clientId.toString());
        HttpResponse<List<MatchDto>> listHttpResponse = getRequest
                .asObject(new GenericType<>() {
                });
        List<MatchDto> matches = listHttpResponse
                .getBody();
        List<MatchDto> incompleteMatches = matches.stream().filter(m -> m.complete).toList();
        model.put("matches", incompleteMatches);
        return new ModelAndView("index", model);
    }

    @GetMapping("/teams")
    public ModelAndView getTeams(Map<String, Object> model) {
        GetRequest getRequest = Unirest.get("http://localhost:5000/teams");
        HttpResponse<List<Team>> listHttpResponse = getRequest
                .asObject(new GenericType<>() {
                });
        List<Team> teams = listHttpResponse
                            .getBody();

        model.put("teams", teams);
        Set<String> types = Arrays.stream(MatchType.values()).map(Enum::name).collect(Collectors.toSet());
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

        HttpResponse<MatchStarted> stringHttpResponse = Unirest.post("http://localhost:5000/startmatch")
                .header("Content-Type", "application/json")
                .body(m)
                .asObject(MatchStarted.class);

        MatchStarted matchStarted = stringHttpResponse.getBody();
        model.put("playerTeam", matchStarted.playerTeam.name());
        model.put("oppositionTeam", matchStarted.oppositionTeam.name());
        model.put("playerTeamId", matchStarted.playerTeam.id());
        model.put("oppositionTeamId", matchStarted.oppositionTeam.id());
        model.put("matchId", matchStarted.matchId);
        matchStateController.setMatchId(matchStarted.matchId);

        return new ModelAndView("newMatch", model);
    }

    private void initialiseClientId() {
        HttpResponse<UUID> body1 = Unirest.post("http://localhost:5000/registerclient")
                .header("Content-Type", "application/json")
                .body("{\"clientBaseEndpoint\":\"http://localhost:8080\"}")
                .asObject(UUID.class);
        clientId = body1.getBody();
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
        HttpResponse<String> stringHttpResponse = Unirest.post("http://localhost:5000/startinnings")
                .header("Content-Type", "application/json")
                .body(body)
                .asString();
        logger.info("Started innings with response {} and status {}", stringHttpResponse.getBody(), stringHttpResponse.getStatus());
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

    @PostMapping("/afterInnings")
    public ModelAndView afterInnings(@ModelAttribute MatchIdWrapper wrapper, Map<String, Object> model) {
        MatchDto match = getMatch(wrapper.matchId);
        List<Innings> innings = match.innings;
        model.put("innings", innings);
        model.put("matchId", match.matchId);
        if (match.complete) {
            Map<Team, Integer> teamToRuns = innings.stream().collect(Collectors.groupingBy(Innings::getBattingTeam, Collectors.summingInt(Innings::getRuns)));
            Team winningTeam = Collections.max(teamToRuns.entrySet(), Comparator.comparingInt(Map.Entry::getValue)).getKey();
            Team losingTeam = Collections.min(teamToRuns.entrySet(), Comparator.comparingInt(Map.Entry::getValue)).getKey(); //TODO: tie
            Integer winningTeamRuns = teamToRuns.get(winningTeam);
            Integer losingTeamRuns = teamToRuns.get(losingTeam);
            if (Objects.equals(winningTeamRuns, losingTeamRuns)) {
                //TODO something about a tie
                throw new UnsupportedOperationException("Matches can never end in a tie, sorry");
            }
            model.put("winningTeam", winningTeam);
            model.put("losingTeam", losingTeam);
            model.put("winningRuns", winningTeamRuns);
            model.put("losingRuns", losingTeamRuns);
            return new ModelAndView("endMatch", model);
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
        //TODO: add score summary (i.e. leads by, need x to win, won by)
        return new ModelAndView("betweenInnings", model);
    }

    private Team getTeam(long teamId) {
        GetRequest getRequest = Unirest.get("http://localhost:5000/teams/"+ teamId +"");
        return getRequest.asObject(Team.class).getBody();
    }

    private MatchDto getMatch(long matchId) {
        GetRequest getRequest = Unirest.get("http://localhost:5000/match/"+ clientId +"/" + matchId);
        return getRequest.asObject(MatchDto.class).getBody();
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
        public MatchIdWrapper() {}

        public long getMatchId() {
            return matchId;
        }

        public void setMatchId(long matchId) {
            this.matchId = matchId;
        }
    }

}