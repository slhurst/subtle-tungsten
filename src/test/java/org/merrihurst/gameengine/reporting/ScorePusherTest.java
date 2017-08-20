package org.merrihurst.gameengine.reporting;

import com.github.tomakehurst.wiremock.junit.WireMockRule;
import com.google.gson.Gson;
import com.mashape.unirest.http.ObjectMapper;
import com.mashape.unirest.http.Unirest;
import org.easymock.EasyMock;
import org.easymock.IMocksControl;
import org.easymock.internal.MocksControl;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.merrihurst.gameengine.eventbased.event.NewMatchCreatedEvent;
import org.merrihurst.gameengine.repository.ClientRepository;

import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.easymock.EasyMock.anyObject;
import static org.easymock.EasyMock.createControl;
import static org.easymock.EasyMock.expect;
import static org.junit.Assert.*;

public class ScorePusherTest {

    @Rule
    public WireMockRule wireMockRule = new WireMockRule(options().port(7654));

    private ScorePusher objUnderTest;
    private final IMocksControl mocksControl = createControl();

    @BeforeClass
    public static void classSetup() {
        Gson gson = new Gson();

        Unirest.setObjectMapper(new ObjectMapper() {
            public <T> T readValue(String value, Class<T> valueType) {
                return gson.fromJson(value, valueType);
            }
            public String writeValue(Object value) {
                return gson.toJson(value);
            }
        });
    }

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

        NewMatchCreatedEvent event = new NewMatchCreatedEvent(UUID.randomUUID(), 1);
        objUnderTest.newMatch(event);

        wireMockRule.verify(postRequestedFor(urlPathEqualTo("/newmatch"))
                .withRequestBody(matching("\\{\"matchId\":(\\d+)\\}"))
                .withHeader("Content-Type", matching("application/json")));
    }

}