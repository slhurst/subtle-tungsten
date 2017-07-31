package org.merrihurst.gameengine;

import com.google.common.eventbus.AsyncEventBus;
import com.google.common.eventbus.EventBus;
import com.google.gson.Gson;
import org.merrihurst.gameengine.api.dto.PlayerDto;
import org.merrihurst.gameengine.api.dto.StartInnings;
import org.merrihurst.gameengine.api.dto.StartMatch;
import org.merrihurst.gameengine.eventbased.WaitForDeclaration;
import org.merrihurst.gameengine.eventbased.WaitForInputBowlerChooser;
import org.merrihurst.gameengine.eventbased.event.ChooseBowlerEvent;
import org.merrihurst.gameengine.eventbased.event.NewInningsEvent;
import org.merrihurst.gameengine.eventbased.event.NewMatchEvent;
import org.merrihurst.gameengine.model.Match;
import org.merrihurst.gameengine.model.players.Player;
import org.merrihurst.gameengine.model.players.Team;
import org.merrihurst.gameengine.reporting.ScorePusher;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import static spark.Spark.get;
import static spark.Spark.post;

public class Controller {

    public static void main(String[] args) {
        Gson gson = new Gson();
        Executor controlExecutor = Executors.newFixedThreadPool(5);
        EventBus controlBus = new AsyncEventBus("control", controlExecutor);
        Executor reportingExecutor = Executors.newFixedThreadPool(5);
        EventBus reportingBus = new AsyncEventBus("reporting", reportingExecutor);
        ScorePusher scorePusher = new ScorePusher();
        reportingBus.register(scorePusher);

        final TeamRepository teamRepository = new TeamRepository();
        teamRepository.loadTeamsAndPlayers();
        final MatchRepository matchRepository = new MatchRepository();
        BallCalculator ballCalculator = new BallCalculator();
        OverCalculator overCalculator = new OverCalculator(ballCalculator);

        WaitForInputBowlerChooser bowlerChooser = new WaitForInputBowlerChooser();
        controlBus.register(bowlerChooser);
        WaitForDeclaration shouldDeclare = new WaitForDeclaration();
        controlBus.register(shouldDeclare);
        InningsCalculator inningsCalculator =  new InningsCalculator(overCalculator, bowlerChooser, shouldDeclare, matchRepository, reportingBus);
        controlBus.register(inningsCalculator);

        get("/teams", "application/json", (req, res) -> teamRepository.getAllTeams(), gson::toJson);

        post("/startmatch", (req, res) -> {
            StartMatch startMatch = gson.fromJson(req.body(), StartMatch.class);
            Team playerTeam = teamRepository.getTeamById(startMatch.playerTeamId);
            Team oppositionTeam = teamRepository.getTeamById(startMatch.oppositionTeamId);
            controlBus.post(new NewMatchEvent(startMatch.clientId, playerTeam, oppositionTeam));
            //TODO: add post to client to tell it about the created match
            // the url could include the client uuid by default #security
            return "Received new match request";
        });

        post("/startinnings", (req, res) -> {
            StartInnings startInnings = gson.fromJson(req.body(), StartInnings.class);
            Match match = matchRepository.getMatch(startInnings.clientId, startInnings.matchId);

            Team bowlingTeam = teamRepository.getTeamById(startInnings.bowlingTeamId);
            Team battingTeam = teamRepository.getTeamById(startInnings.battingTeamId);
            controlBus.post(new NewInningsEvent(startInnings.clientId, match.getId(), bowlingTeam, battingTeam));
            //TODO: do this async and return
            return "Success";
        });

        post("/choosebowler", (req, res) -> {
            PlayerDto playerDto = gson.fromJson(req.body(), PlayerDto.class);
            Player player = teamRepository.getPlayerRepository().getPlayerByName(playerDto.name);
            controlBus.post(new ChooseBowlerEvent(playerDto.clientId, player));
            return "Sam rules";
        });


    }
}
