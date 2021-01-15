package org.merrihurst.subtletungsten.reporting;

import com.github.tomakehurst.wiremock.junit.WireMockRule;
import com.google.gson.Gson;
import org.easymock.IMocksControl;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.merrihurst.subtletungsten.repository.ClientRepository;

import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.easymock.EasyMock.anyObject;
import static org.easymock.EasyMock.createControl;
import static org.easymock.EasyMock.expect;

public class ScorePusherTest {

    @Rule
    public WireMockRule wireMockRule = new WireMockRule(options().port(7654));

    private ScorePusher objUnderTest;
    private final IMocksControl mocksControl = createControl();

    @Before
    public void setup() {
        ClientRepository clientRepository = mocksControl.createMock(ClientRepository.class);
        expect(clientRepository.getEndpoint(anyObject(UUID.class))).andReturn("http://localhost:7654").anyTimes();
        objUnderTest = new ScorePusher(clientRepository);
    }

    @Test
    public void newMatch() throws Exception {
//        configureFor("localhost", 7654);
        wireMockRule.stubFor(post(urlPathEqualTo("/newmatch"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("Joy")));

        mocksControl.replay();

        objUnderTest.newMatch(UUID.randomUUID(), 1);

        wireMockRule.verify(postRequestedFor(urlPathEqualTo("/newmatch"))
                .withRequestBody(matching("\\{\"matchId\":(\\d+)\\}"))
                .withHeader("Content-Type", matching("application/json")));
    }

}