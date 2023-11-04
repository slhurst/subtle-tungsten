package org.merrihurst.subtletungsten.scenario;

import com.google.common.collect.ImmutableList;
import com.google.gson.Gson;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import kong.unirest.UnirestException;
import org.junit.Assert;
import org.merrihurst.subtletungsten.*;
import org.merrihurst.subtletungsten.api.dto.toserver.RegisterClientDto;
import org.merrihurst.subtletungsten.api.dto.toserver.StartMatch;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.repository.TeamRepository;

import java.util.*;

public class TeamsSteps {

    private TeamRepository teamRepository;
    private ControllerForwarder controllerForwarder;
    private final Gson gson = new Gson();
    private HttpResponse<String> httpResponse;
    private UUID clientId;

    @Given("^a team called (.+) with players:$")
    public void setupATeam(String name, List<List<String>> playersTable) {
        ImmutableList.Builder<Player> builder = ImmutableList.builder();
        for (List<String> strings : playersTable) {
            String playerName = strings.get(0);
            BattingAttributes battingAttributes = new BattingAttributes(Integer.parseInt(strings.get(1)));
            BowlingAttributes bowlingAttributes = new BowlingAttributes(Integer.parseInt(strings.get(2)));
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
    public void checkResponse(int expectedResponse) {
        Assert.assertEquals("Didn't get correct response", expectedResponse, httpResponse.getStatus());
    }

    @Then("^(\\d+) teams are returned$")
    public void checkNumberOfTeams(int expectedNumberOfTeams) {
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

        Assert.assertTrue("Returned team names doesn't contain expected", map.containsValue(name));
    }

    private void postToEnpoint(String endpoint, Object payload) throws UnirestException {
        httpResponse = Unirest.post("http://localhost:4567/"+endpoint)
                .header("Content-Type", "application/json")
                .body(payload)
                .asString();
    }

}
