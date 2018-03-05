package org.merrihurst.gameengine.scenario;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import com.google.common.collect.ImmutableList;
import com.google.gson.Gson;
import com.mashape.unirest.http.HttpResponse;
import com.mashape.unirest.http.ObjectMapper;
import com.mashape.unirest.http.Unirest;
import com.mashape.unirest.http.exceptions.UnirestException;
import cucumber.api.java.After;
import cucumber.api.java.Before;
import cucumber.api.java.en.Given;
import cucumber.api.java.en.Then;
import cucumber.api.java.en.When;
import org.junit.Assert;
import org.merrihurst.gameengine.*;
import org.merrihurst.gameengine.api.dto.toserver.RegisterClientDto;
import org.merrihurst.gameengine.api.dto.toserver.StartInnings;
import org.merrihurst.gameengine.api.dto.toserver.StartMatch;
import org.merrihurst.gameengine.eventbased.ShouldDeclare;
import org.merrihurst.gameengine.eventbased.WaitForDeclaration;
import org.merrihurst.gameengine.eventbased.WaitForInputBowlerChooser;
import org.merrihurst.gameengine.model.players.BattingAttributes;
import org.merrihurst.gameengine.model.players.BowlingAttributes;
import org.merrihurst.gameengine.model.players.Player;
import org.merrihurst.gameengine.db.PersistenceHandler;
import org.merrihurst.gameengine.reporting.ScorePusher;
import org.merrihurst.gameengine.repository.ClientRepository;
import org.merrihurst.gameengine.repository.MatchRepository;
import org.merrihurst.gameengine.repository.TeamRepository;

import java.io.IOException;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicLong;

import static com.github.tomakehurst.wiremock.client.WireMock.*;

public class TeamsSteps {

    private TeamRepository teamRepository;
    private Controller controller;
    private final Gson gson = new Gson();
    private HttpResponse<String> httpResponse;
    private UUID clientId;
    private WireMockServer wireMockServer;
    private final AtomicLong idGenerator = new AtomicLong();

    @Given("^a team called (.+) with players:$")
    public void setupATeam(String name, List<List<String>> playersTable) {
        ImmutableList.Builder<Player> builder = ImmutableList.builder();
        for (List<String> strings : playersTable) {
            String playerName = strings.get(0);
            BattingAttributes battingAttributes = new BattingAttributes(Integer.valueOf(strings.get(1)));
            BowlingAttributes bowlingAttributes = new BowlingAttributes(Integer.valueOf(strings.get(2)));
            builder.add(new Player(playerName, battingAttributes, bowlingAttributes));
        }

        this.teamRepository.createTeam(idGenerator.getAndIncrement(), name, builder.build());
    }

    @Given("^standard teams are setup$")
    public void setupStandardTeam() {
        String dbUrl = "jdbc:sqlite:/home/sam/IdeaProjects/untitled/subtle-tungsten/src/test/resources/db/test-static-data.db";
        this.teamRepository.loadTeamsAndPlayers();
    }

    @Given("^the server is started$")
    public void startServerSide() throws InterruptedException, SQLException {
        MatchRepository matchRepository = MatchRepository.createAndInitialise(teamRepository);
        BowlerChooser bowlerChooser = new WaitForInputBowlerChooser();
        ShouldDeclare shouldDeclare = new WaitForDeclaration();
        BallCalculator ballCalculator = new BallCalculator();
        OverCalculator overCalculator = new OverCalculator(ballCalculator);
        InningsCalculator inningsCalculator = new InningsCalculator(overCalculator, bowlerChooser, shouldDeclare, matchRepository);
        ClientRepository clientRepository = new ClientRepository();
        ScorePusher scorePusher = new ScorePusher(clientRepository);
        PersistenceHandler persistenceHandler = new PersistenceHandler();
        controller = new Controller(teamRepository, matchRepository, clientRepository, scorePusher, bowlerChooser, shouldDeclare, inningsCalculator, persistenceHandler);
        controller.setupRoutes();
        Thread.sleep(200);
    }

    @Given("^a client is registered$")
    public void registerStandardClient() throws UnirestException {
        endpointRegistered("http://localhost:7654");
    }

    @Given("^a match is started$")
    public void startAMatchAnyMatch() throws InterruptedException, UnirestException, SQLException {
        setupStandardTeam();
        startServerSide();
        List<LoggedRequest> loggedRequests = findAll(postRequestedFor(urlEqualTo("/newmatch")));
        System.out.println("Woo "+loggedRequests);
        registerStandardClient();
        loggedRequests = findAll(postRequestedFor(urlEqualTo("/newmatch")));
        System.out.println("Woo "+loggedRequests);
        newMatchPosted();
        loggedRequests = findAll(postRequestedFor(urlEqualTo("/newmatch")));
        System.out.println("Woo "+loggedRequests);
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
    public void startMatch(Long playerTeamId, Long oppositionTeamId) throws UnirestException {
        StartMatch startMatch = new StartMatch(clientId, playerTeamId, oppositionTeamId);
        postToEnpoint("startmatch", startMatch);
    }

    @When("^an innings is started for the match created with batting team (\\d+) and bowling team (\\d+)")
    public void startInnings(Long matchId, Long battingTeamId, Long bowlingTeamId) throws UnirestException {
        StartInnings startInnings = new StartInnings(clientId, matchId, battingTeamId, bowlingTeamId);
        postToEnpoint("startinnings", startInnings);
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

    @Then("^the new match ID is posted to the standard client$")
    public void newMatchPosted() throws InterruptedException {
        Thread.sleep(500);
        wireMockServer.verify(postRequestedFor(urlPathEqualTo("/newmatch"))
                .withRequestBody(matching("\\{\"matchId\":(\\d+)\\}"))
                .withHeader("Content-Type", matching("application/json")));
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

        wireMockServer = new WireMockServer(7654);
        wireMockServer.start();
        setupClientEndpoints();
    }

    private void setupClientEndpoints() {
        wireMockServer.stubFor(post(urlPathEqualTo("/newmatch"))
                .withHeader("Accept", equalTo("application/json"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("Joy")));
        wireMockServer.stubFor(post(urlPathEqualTo("/newmatch"))
                .withHeader("Accept", equalTo("application/json"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("Joy")));
    }

    private void postToEnpoint(String endpoint, Object payload) throws UnirestException {
        httpResponse = Unirest.post("http://localhost:4567/"+endpoint)
                .header("Content-Type", "application/json")
                .body(payload)
                .asString();
    }

    @After
    public void teardown() throws IOException {
//        Unirest.shutdown();
        if (wireMockServer != null)
            wireMockServer.stop();
    }

}
