package org.merrihurst.gameengine.scenario;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.gson.Gson;
import com.mashape.unirest.http.HttpResponse;
import com.mashape.unirest.http.JsonNode;
import com.mashape.unirest.http.ObjectMapper;
import com.mashape.unirest.http.Unirest;
import com.mashape.unirest.http.exceptions.UnirestException;
import cucumber.api.java.Before;
import cucumber.api.java.en.Given;
import cucumber.api.java.en.Then;
import cucumber.api.java.en.When;
import org.json.JSONObject;
import org.junit.Assert;
import org.merrihurst.gameengine.*;
import org.merrihurst.gameengine.api.dto.RegisterClientDto;
import org.merrihurst.gameengine.eventbased.ShouldDeclare;
import org.merrihurst.gameengine.eventbased.WaitForDeclaration;
import org.merrihurst.gameengine.eventbased.WaitForInputBowlerChooser;
import org.merrihurst.gameengine.model.players.BattingAttributes;
import org.merrihurst.gameengine.model.players.BowlingAttributes;
import org.merrihurst.gameengine.model.players.Player;
import org.merrihurst.gameengine.reporting.ScorePusher;
import org.merrihurst.gameengine.repository.ClientRepository;
import org.merrihurst.gameengine.repository.MatchRepository;
import org.merrihurst.gameengine.repository.TeamRepository;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.ExecutionException;

public class TeamsSteps {

    private TeamRepository teamRepository;
    private Controller controller;
    private Thread thread;
    private final Gson gson = new Gson();
    private HttpResponse<String> httpResponse;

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

    @Given("^the server is started$")
    public void startServerSide() throws InterruptedException {
        MatchRepository matchRepository = new MatchRepository();
        ScorePusher scorePusher = new ScorePusher();
        BowlerChooser bowlerChooser = new WaitForInputBowlerChooser();
        ShouldDeclare shouldDeclare = new WaitForDeclaration();
        BallCalculator ballCalculator = new BallCalculator();
        OverCalculator overCalculator = new OverCalculator(ballCalculator);
        InningsCalculator inningsCalculator = new InningsCalculator(overCalculator, bowlerChooser, shouldDeclare, matchRepository);
        ClientRepository clientRepository = new ClientRepository();
        controller = new Controller(teamRepository, matchRepository, clientRepository, scorePusher, bowlerChooser, shouldDeclare, inningsCalculator);
        controller.setupRoutes();
        Thread.sleep(100);
    }

    @When("^get teams is called$")
    public void getTeams() throws UnirestException {
        httpResponse = Unirest.get("http://localhost:4567/teams").asString();
    }

    @When("a client with endpoint (.+) is registered")
    public void endpointRegistered(String endpoint) throws UnirestException {
        RegisterClientDto registerClientDto = new RegisterClientDto();
        registerClientDto.clientBaseEndpoint = endpoint;
        httpResponse = Unirest.post("http://localhost:4567/registerclient")
                .header("Content-Type", "application/json")
                .body(registerClientDto)
                .asString();
    }

    @Then("^team response is (\\d+)$")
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
        teamRepository = new TeamRepository();
        Unirest.setObjectMapper(new ObjectMapper() {

            public <T> T readValue(String value, Class<T> valueType) {
                return gson.fromJson(value, valueType);
            }

            public String writeValue(Object value) {
                return gson.toJson(value);
            }
        });
    }

//    @After
//    public void teardown() throws IOException {
//        Unirest.shutdown();
//    }

}
