package org.merrihurst.nimblezinc.controller;

import kong.unirest.*;
import org.merrihurst.nimblezinc.messaging.stompwebsocket.MatchStateController;
import org.merrihurst.subtletungsten.api.dto.toclient.InningsState;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchStarted;
import org.merrihurst.subtletungsten.api.dto.toserver.StartInnings;
import org.merrihurst.subtletungsten.api.dto.toserver.StartMatch;
import org.merrihurst.subtletungsten.model.Match;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;

import org.merrihurst.subtletungsten.model.players.Team;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
public class MainController {

    private static UUID clientId;
    private static Logger logger = LoggerFactory.getLogger(MainController.class);
    private final MatchStateController matchStateController;

    @Autowired
    public MainController(MatchStateController matchStateController) {
        this.matchStateController = matchStateController;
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

        return new ModelAndView("teams", model);
    }

    @GetMapping("/index")
    public ModelAndView getMatches(Map<String, Object> model) {
        if (clientId != null) {
            GetRequest getRequest = Unirest.get("http://localhost:5000/matches/"+clientId.toString());
            HttpResponse<List<Match>> listHttpResponse = getRequest
                    .asObject(new GenericType<>() {
                    });
            List<Match> matches = listHttpResponse
                    .getBody();

            model.put("matches", matches);
            model.put("matchesExist", matches != null && !matches.isEmpty());
        } else {

            model.put("matchesExist", false);
        }

        return new ModelAndView("index", model);
    }

    @PostMapping("/existingMatch")
    public ModelAndView existingMatch(@ModelAttribute TeamsResponse body, Map<String, Object> model) {
        //curl --silent -X POST -H "Content-type:application/json" -d '{"clientBaseEndpoint":"themoon"}' localhost:5000/registerclient
        if (clientId == null) {
            HttpResponse<UUID> body1 = Unirest.post("http://localhost:5000/registerclient")
                    .header("Content-Type", "application/json")
                    .body("{\"clientBaseEndpoint\":\"http://localhost:8080\"}")
                    .asObject(UUID.class);
            clientId = body1.getBody();
            matchStateController.setClientId(clientId);
        }
        StartMatch m = new StartMatch(clientId, Long.parseLong(body.team1), Long.parseLong(body.team2));

        HttpResponse<MatchStarted> stringHttpResponse = Unirest.post("http://localhost:5000/startmatch")
                .header("Content-Type", "application/json")
                .body(m)
                .asObject(MatchStarted.class);

        MatchStarted matchStarted = stringHttpResponse.getBody();
        model.put("playerTeam", matchStarted.playerTeam.getName());
        model.put("oppositionTeam", matchStarted.oppositionTeam.getName());
        model.put("playerTeamId", matchStarted.playerTeam.getId());
        model.put("oppositionTeamId", matchStarted.oppositionTeam.getId());
        model.put("matchId", matchStarted.matchId);

        return new ModelAndView("newMatch", model);
    }

    @PostMapping("/teams")
    public ModelAndView startMatch(@ModelAttribute TeamsResponse body, Map<String, Object> model) {
        //curl --silent -X POST -H "Content-type:application/json" -d '{"clientBaseEndpoint":"themoon"}' localhost:5000/registerclient
        if (clientId == null) {
            HttpResponse<UUID> body1 = Unirest.post("http://localhost:5000/registerclient")
                    .header("Content-Type", "application/json")
                    .body("{\"clientBaseEndpoint\":\"http://localhost:8080\"}")
                    .asObject(UUID.class);
            clientId = body1.getBody();
            matchStateController.setClientId(clientId);
        }
        StartMatch m = new StartMatch(clientId, Long.parseLong(body.team1), Long.parseLong(body.team2));

        HttpResponse<MatchStarted> stringHttpResponse = Unirest.post("http://localhost:5000/startmatch")
                .header("Content-Type", "application/json")
                .body(m)
                .asObject(MatchStarted.class);

        MatchStarted matchStarted = stringHttpResponse.getBody();
        model.put("playerTeam", matchStarted.playerTeam.getName());
        model.put("oppositionTeam", matchStarted.oppositionTeam.getName());
        model.put("playerTeamId", matchStarted.playerTeam.getId());
        model.put("oppositionTeamId", matchStarted.oppositionTeam.getId());
        model.put("matchId", matchStarted.matchId);

        return new ModelAndView("newMatch", model);
    }

    @PostMapping("/startInnings")
    public ModelAndView startInnings(@ModelAttribute StartInnings startInnings, Map<String, Object> model) {
        Team battingTeam = getTeam(startInnings.battingTeamId);
        model.put("battingTeam", battingTeam.getName());
        model.put("striker", battingTeam.getPlayers().get(0).getName());
        model.put("nonStriker", battingTeam.getPlayers().get(1).getName());
        Team bowlingTeam = getTeam(startInnings.bowlingTeamId);
        model.put("bowlingTeam", bowlingTeam.getName());
        model.put("bowlers", bowlingTeam.getPlayers());
        model.put("runs", 0);
        model.put("wickets", 0);
        model.put("overs", 0);
        model.put("strikerScore", 0);
        model.put("nonStrikerScore", 0);

        org.merrihurst.subtletungsten.api.dto.toserver.StartInnings body = new org.merrihurst.subtletungsten.api.dto.toserver.StartInnings();
        body.clientId = clientId;
        body.matchId = startInnings.matchId;
        body.battingTeamId = startInnings.getBattingTeamId();
        body.bowlingTeamId = startInnings.getBowlingTeamId();
        HttpResponse<String> stringHttpResponse = Unirest.post("http://localhost:5000/startinnings")
                .header("Content-Type", "application/json")
                .body(body)
                .asString();
        logger.info("Started innings with response {} and status {}", stringHttpResponse.getBody(), stringHttpResponse.getStatus());
        return new ModelAndView("blah", model);
    }

    private Team getTeam(long teamId) {
        GetRequest getRequest = Unirest.get("http://localhost:5000/teams/"+ teamId +"");
        return getRequest.asObject(Team.class).getBody();
    }

    @PostMapping("/newmatch")
    public String newMatchConfirmed(@ModelAttribute MatchStarted matchStarted) {
        return Long.toString(matchStarted.matchId);
    }

    private static final class TeamsResponse {
        private String team1;
        private String team2;

        private TeamsResponse() {
        }

        public void setTeam1(String team1) {
            this.team1 = team1;
        }

        public void setTeam2(String team2) {
            this.team2 = team2;
        }
    }

    private static final class StartInnings {
        private long matchId;
        private long battingTeamId;
        private long bowlingTeamId;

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
    }

}