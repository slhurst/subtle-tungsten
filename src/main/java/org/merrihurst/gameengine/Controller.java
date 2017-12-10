package org.merrihurst.gameengine;

import com.google.common.eventbus.AsyncEventBus;
import com.google.common.eventbus.EventBus;
import com.google.gson.Gson;
import com.mashape.unirest.http.ObjectMapper;
import com.mashape.unirest.http.Unirest;
import org.merrihurst.gameengine.api.dto.toserver.PlayerDto;
import org.merrihurst.gameengine.api.dto.toserver.RegisterClientDto;
import org.merrihurst.gameengine.api.dto.toserver.StartInnings;
import org.merrihurst.gameengine.eventbased.ShouldDeclare;
import org.merrihurst.gameengine.eventbased.WaitForDeclaration;
import org.merrihurst.gameengine.eventbased.WaitForInputBowlerChooser;
import org.merrihurst.gameengine.eventbased.event.ChooseBowlerEvent;
import org.merrihurst.gameengine.eventbased.event.ClientRegisteredEvent;
import org.merrihurst.gameengine.eventbased.event.NewInningsEvent;
import org.merrihurst.gameengine.model.Match;
import org.merrihurst.gameengine.model.players.Player;
import org.merrihurst.gameengine.model.players.Team;
import org.merrihurst.gameengine.persistence.PersistenceHandler;
import org.merrihurst.gameengine.reporting.ScorePusher;
import org.merrihurst.gameengine.repository.ClientRepository;
import org.merrihurst.gameengine.repository.MatchRepository;
import org.merrihurst.gameengine.repository.TeamRepository;
import spark.Request;
import spark.Response;

import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.Executors;

import static spark.Spark.get;
import static spark.Spark.post;

public class Controller {

    private final TeamRepository teamRepository;
    private final MatchRepository matchRepository;
    private final ClientRepository clientRepository;
    private final Gson gson;
    private final EventBus controlBus;
    private final EventBus reportingBus;
    private final EventBus persistenceBus;
    private StartMatchHandler startMatchHandler;

    public Controller(TeamRepository teamRepository, MatchRepository matchRepository, ClientRepository clientRepository, ScorePusher scorePusher, BowlerChooser bowlerChooser, ShouldDeclare shouldDeclare, InningsCalculator inningsCalculator, PersistenceHandler persistenceHandler) {
        this.teamRepository = teamRepository;
        this.matchRepository = matchRepository;
        this.clientRepository = clientRepository;

        gson = new Gson();
        controlBus = new AsyncEventBus("control", Executors.newFixedThreadPool(5));
        reportingBus = new AsyncEventBus("reporting", Executors.newFixedThreadPool(5));
        persistenceBus = new AsyncEventBus("persistence", Executors.newFixedThreadPool(5));

        reportingBus.register(scorePusher);
        controlBus.register(teamRepository);
        controlBus.register(matchRepository);
        controlBus.register(bowlerChooser);
        controlBus.register(shouldDeclare);
        controlBus.register(inningsCalculator);
        inningsCalculator.setReportingBus(reportingBus);
        matchRepository.setReportingBus(reportingBus);
        matchRepository.setPersistenceBus(persistenceBus);
        persistenceBus.register(persistenceHandler);


        startMatchHandler = new StartMatchHandler(gson, teamRepository, controlBus);


        Unirest.setObjectMapper(new ObjectMapper() {

            public <T> T readValue(String value, Class<T> valueType) {
                return gson.fromJson(value, valueType);
            }

            public String writeValue(Object value) {
                return gson.toJson(value);
            }
        });

    }

    public static void main(String[] args) throws SQLException {

        final TeamRepository teamRepository = new TeamRepository();
        String dbUrl = System.getProperty("db.url");
        teamRepository.loadTeamsAndPlayers(dbUrl);
        final MatchRepository matchRepository = new MatchRepository();
        BallCalculator ballCalculator = new BallCalculator();
        OverCalculator overCalculator = new OverCalculator(ballCalculator);

        BowlerChooser bowlerChooser = new WaitForInputBowlerChooser();
        ShouldDeclare shouldDeclare = new WaitForDeclaration();
        InningsCalculator inningsCalculator =  new InningsCalculator(overCalculator, bowlerChooser, shouldDeclare, matchRepository);

        ClientRepository clientRepository = new ClientRepository();
        ScorePusher scorePusher = new ScorePusher(clientRepository);
        PersistenceHandler persistenceHandler = new PersistenceHandler(dbUrl);
        Controller controller = new Controller(teamRepository, matchRepository, clientRepository, scorePusher, bowlerChooser, shouldDeclare, inningsCalculator, persistenceHandler);

        controller.setupRoutes();
    }

    //TODO: decouple this, might have to remove Spark
    public void setupRoutes() {
        get("/teams", "application/json", (req, res) -> teamRepository.getAllTeams(), gson::toJson);

        post("/startmatch", (Request req, Response res) -> {
            return startMatchHandler.handle(req);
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

        post("/registerclient", (req, res) -> {
            RegisterClientDto registerClientDto = gson.fromJson(req.body(), RegisterClientDto.class);
            UUID clientId = clientRepository.addClient(registerClientDto.clientBaseEndpoint);
            persistenceBus.post(new ClientRegisteredEvent(clientId, registerClientDto.clientBaseEndpoint));
            return clientId;
        });
    }

}
