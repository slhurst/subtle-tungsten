package org.merrihurst.gameengine.scenario;

import com.github.tomakehurst.wiremock.junit.WireMockRule;
import cucumber.api.java.Before;
import cucumber.api.junit.Cucumber;
import org.junit.Rule;
import org.junit.runner.RunWith;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

@RunWith(Cucumber.class)
public class GetTeamsScenario {

    @Rule
    public WireMockRule wireMockRule = new WireMockRule(options().port(7654));
}
