package org.merrihurst.subtletungsten.scenario;

import io.cucumber.spring.ScenarioScope;
import org.merrihurst.subtletungsten.api.dto.toserver.RegisterClientDto;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.client.RestTemplate;

@Component
@ScenarioScope
public class MockClient {
    private final String SERVER_URL = "http://localhost";
    private final String REGISTER_CLIENT_ENDPOINT = "/registerclient";

    @LocalServerPort
    private int port;

    private final RestTemplate restTemplate = new RestTemplate();

    private String registerClientEndpoint() {
        return SERVER_URL + ":" + port + REGISTER_CLIENT_ENDPOINT;
    }

    public int put(@RequestBody RegisterClientDto registerClientDto) {
        return restTemplate.postForEntity(registerClientEndpoint(), registerClientDto, RegisterClientDto.class).getStatusCode().value();
    }
}
