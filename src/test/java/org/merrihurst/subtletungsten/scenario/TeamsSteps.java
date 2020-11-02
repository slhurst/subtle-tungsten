package org.merrihurst.subtletungsten.scenario;

import com.google.common.collect.ImmutableList;
import com.google.common.eventbus.EventBus;
import com.google.gson.Gson;
import com.mashape.unirest.http.HttpResponse;
import com.mashape.unirest.http.ObjectMapper;
import com.mashape.unirest.http.Unirest;
import com.mashape.unirest.http.exceptions.UnirestException;
import cucumber.api.java.Before;
import cucumber.api.java.en.Given;
import cucumber.api.java.en.Then;
import cucumber.api.java.en.When;
import org.junit.Assert;
import org.merrihurst.subtletungsten.*;
import org.merrihurst.subtletungsten.api.dto.toserver.RegisterClientDto;
import org.merrihurst.subtletungsten.api.dto.toserver.StartMatch;
import org.merrihurst.subtletungsten.eventbased.ShouldDeclare;
import org.merrihurst.subtletungsten.eventbased.WaitForDeclaration;
import org.merrihurst.subtletungsten.eventbased.WaitForInputBowlerChooser;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.reporting.ScorePusher;
import org.merrihurst.subtletungsten.repository.ClientRepository;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.merrihurst.subtletungsten.repository.PlayerRepository;
import org.merrihurst.subtletungsten.repository.TeamRepository;

import java.util.*;
import java.util.concurrent.ExecutionException;

public class TeamsSteps {

    private TeamRepository teamRepository;
    private Controller controller;
    private final Gson gson = new Gson();
    private HttpResponse<String> httpResponse;
    private UUID clientId;

    @Given("^a team called (.+) with players:$")
    public void setupATeam(String name, List<List<String>> playersTable) {
        ImmutableList.Builder<Player> builder = ImmutableList.builder();
        for (List<String> strings : playersTable) {
            String playerName = strings.get(0);
            BattingAttributes battingAttributes = new BattingAttributes(Integer.valueOf(strings.get(1)));
            BowlingAttributes bowlingAttributes = new BowlingAttributes(Integer.valueOf(strings.get(2)));
            builder.add(new Player(playerName, battingAttributes, bowlingAttributes));
        }

        this.teamRepository.createTeam(name, builder.build());
    }

    @Given("^standard teams are setup$")
    public void setupStandardTeam() {
        System.setProperty("DB_URL", "jdbc:sqlite:/home/sam/code/subtle-tungsten/src/test/resources/db/test-static-data.db");
        this.teamRepository.loadTeamsAndPlayers();
    }

    @Given("^the server is started$")
    public void startServerSide() throws InterruptedException {
        EventBus eventBus = new EventBus();
        ClientRepository clientRepository = new ClientRepository();
        ScorePusher scorePusher = new ScorePusher(clientRepository);
        MatchRepository matchRepository = new MatchRepository(scorePusher);
        BowlerChooser bowlerChooser = new WaitForInputBowlerChooser();
        ShouldDeclare shouldDeclare = new WaitForDeclaration();
        BallCalculator ballCalculator = new BallCalculator();
        OverCalculator overCalculator = new OverCalculator(ballCalculator);
        InningsCalculator inningsCalculator = new InningsCalculator(overCalculator, bowlerChooser, shouldDeclare, matchRepository, scorePusher);
//        controller = new Controller(teamRepository, matchRepository, clientRepository, scorePusher, bowlerChooser, shouldDeclare, inningsCalculator, playerRepository);
//        controller.init();
        Thread.sleep(200);
    }

    @Given("^a client is registered$")
    public void registerStandardClient() throws UnirestException {
        endpointRegistered("http://localhost:7654");
    }

    @When("^get teams is called$")
    public void getTeams() throws UnirestException {
        httpResponse = Unirest.get("http://localhost:4567/teams").asString();
    }

    @When("^a client with endpoint (.+) is registered$")
    public void endpointRegistered(String endpoint) throws UnirestException {
        RegisterClientDto registerClientDto = new RegisterClientDto();
        registerClientDto.clientBaseEndpoint = endpoint;
        postToEnpoint("registerclient", registerClientDto);
        clientId = UUID.fromString(httpResponse.getBody());
    }

    @When("^match for player team with ID (\\d+) and opposition team with ID (\\d+) is started")
    public void startMatch(Integer playerTeamId, Integer oppositionTeamId) throws UnirestException {
        StartMatch startMatch = new StartMatch();
        startMatch.clientId = clientId;
        startMatch.playerTeamId = playerTeamId;
        startMatch.oppositionTeamId = oppositionTeamId;
        postToEnpoint("startmatch", startMatch);
    }

    @Then("^response is (\\d+)$")
    public void checkResponse(int expectedResponse) throws ExecutionException, InterruptedException {
        Assert.assertEquals("Didn't get correct response", expectedResponse, httpResponse.getStatus());
    }

    @Then("^(\\d+) teams are returned$")
    public void checkNumberOfTeams(int expectedNumberOfTeams) throws ExecutionException, InterruptedException {
        HashMap<?,?> map = gson.fromJson(httpResponse.getBody(), HashMap.class);
        int numberOfTeams = map.size();
        Assert.assertEquals("Wrong number of teams", expectedNumberOfTeams, numberOfTeams);
    }

    @Then("^a client UUID is returned$")
    public void checkResponseIsUUID() {
        UUID uuid = UUID.fromString(httpResponse.getBody());
        Assert.assertNotNull("Didn't get a correct UUID back", uuid);
    }

    @Then("^there is a team called (.+)$")
    public void teamExists(String name) {
        HashMap<?,?> map = gson.fromJson(httpResponse.getBody(), HashMap.class);

        Assert.assertTrue("Returned team names doesn't contain expected", map.values().contains(name));
    }

    @Before
    public void initialise() {
        PlayerRepository playerRepository = new PlayerRepository();
        teamRepository = new TeamRepository(playerRepository, null);
        Unirest.setObjectMapper(new ObjectMapper() {

            public <T> T readValue(String value, Class<T> valueType) {
                return gson.fromJson(value, valueType);
            }

            public String writeValue(Object value) {
                return gson.toJson(value);
            }
        });
    }

    private void postToEnpoint(String endpoint, Object payload) throws UnirestException {
        httpResponse = Unirest.post("http://localhost:4567/"+endpoint)
                .header("Content-Type", "application/json")
                .body(payload)
                .asString();
    }

//    @After
//    public void teardown() throws IOException {
//        Unirest.shutdown();
//    }

}
