package org.merrihurst.subtletungsten.web.stompwebsocket;

import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final ClientSession clientSession;

    public WebSocketConfig(ClientSession clientSession) {
        this.clientSession = clientSession;
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry config) {
        config.enableSimpleBroker("/queue");
        config.setApplicationDestinationPrefixes("/match");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/match-websocket")
                .addInterceptors(new ClientIdHandshakeInterceptor(clientSession));
        // handle each session's frames in order, so a SUBSCRIBE is in place before a following SEND is answered
        registry.setPreserveReceiveOrder(true);
    }
}
