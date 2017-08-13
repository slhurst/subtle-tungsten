package org.merrihurst.gameengine.scenario.teams;

import cucumber.api.java.en.Given;
import cucumber.api.java8.En;
import cucumber.api.java8.StepdefBody;
import sun.net.www.http.HttpClient;

import java.util.List;

public class TeamsSteps implements En {

    public TeamsSteps() {

        Given("^a team called (.+) with players:$", (StepdefBody.A1<String>) System.out::println);
        When("^a request is made to get all teams$", Unirest)

    }

}
