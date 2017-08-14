package org.merrihurst.gameengine.scenario.teams;

import com.google.common.collect.ImmutableList;
import com.google.gson.Gson;
import com.mashape.unirest.http.HttpResponse;
import com.mashape.unirest.http.JsonNode;
import com.mashape.unirest.http.Unirest;
import com.mashape.unirest.http.exceptions.UnirestException;
import cucumber.api.DataTable;
import cucumber.api.java.After;
import cucumber.api.java.Before;
import cucumber.api.java.en.Given;
import cucumber.api.java.en.Then;
import cucumber.api.java.en.When;
import org.json.JSONObject;
import org.junit.Assert;
import org.merrihurst.gameengine.*;
import org.merrihurst.gameengine.eventbased.ShouldDeclare;
import org.merrihurst.gameengine.eventbased.WaitForDeclaration;
import org.merrihurst.gameengine.eventbased.WaitForInputBowlerChooser;
import org.merrihurst.gameengine.model.players.Batter;
import org.merrihurst.gameengine.model.players.BattingAttributes;
import org.merrihurst.gameengine.model.players.BowlingAttributes;
import org.merrihurst.gameengine.model.players.Player;
import org.merrihurst.gameengine.reporting.ScorePusher;
import sun.net.www.http.HttpClient;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;

public class TeamsSteps {

    private TeamRepository teamRepository;
    private Controller controller;
    private Thread thread;
    private final Gson gson = new Gson();
    private HttpResponse<JsonNode> getTeamsResponse;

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
    public void startServerSide() {
        MatchRepository matchRepository = new MatchRepository();
        ScorePusher scorePusher = new ScorePusher();
        BowlerChooser bowlerChooser = new WaitForInputBowlerChooser();
        ShouldDeclare shouldDeclare = new WaitForDeclaration();
        BallCalculator ballCalculator = new BallCalculator();
        OverCalculator overCalculator = new OverCalculator(ballCalculator);
        InningsCalculator inningsCalculator = new InningsCalculator(overCalculator, bowlerChooser, shouldDeclare, matchRepository);
        controller = new Controller(teamRepository, matchRepository, scorePusher, bowlerChooser, shouldDeclare, inningsCalculator);
        controller.setupRoutes();

    }

    @When("^get teams is called$")
    public void getTeams() throws UnirestException {
        getTeamsResponse = Unirest.get("http://localhost:4567/teams").asJson();
    }

    @Then("^response is (\\d+)$")
    public void checkResponse(int expectedResponse) throws ExecutionException, InterruptedException {
        Assert.assertEquals("Didn't get correct response", expectedResponse, getTeamsResponse.getStatus());
    }

    @Then("^(\\d+) teams are returned$")
    public void checkNumberOfTeams(int expectedNumberOfTeams) throws ExecutionException, InterruptedException {
        int numberOfTeams = getTeamsResponse.getBody().getObject().length();
        Assert.assertEquals("Wrong number of teams", expectedNumberOfTeams, numberOfTeams);
    }

    @Then("^there is a team called (.+)$")
    public void teamExists(String name) {
        JSONObject jsonObject = getTeamsResponse.getBody().getObject();
        Iterator<String> keys = jsonObject.keys();
        List<String> values = new ArrayList<>();
        while(keys.hasNext()) {
            String key = keys.next();
            values.add(jsonObject.getString(key));
        }
        Assert.assertTrue("Returned team names doesn't contain expected", values.contains(name));
    }

    @Before
    public void initialise() {
        teamRepository = new TeamRepository();
    }

    @After
    public void teardown() throws IOException {
        Unirest.shutdown();
    }

}
