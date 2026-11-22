package org.merrihurst.subtletungsten.web;

import jakarta.servlet.http.HttpSession;
import org.merrihurst.subtletungsten.repository.ClientRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

import java.util.Map;
import java.util.UUID;

/**
 * Each browser session is its own client. The client id is held in the HTTP session and copied into the
 * WebSocket session attributes at handshake time, so both controllers see the same id.
 */
@Component
public class ClientSession {
    public static final String CLIENT_ID_ATTRIBUTE = "clientId";

    private final ClientRepository clientRepository;

    public ClientSession(ClientRepository clientRepository) {
        this.clientRepository = clientRepository;
    }

    public UUID clientId(HttpSession session) {
        synchronized (WebUtils.getSessionMutex(session)) {
            UUID clientId = (UUID) session.getAttribute(CLIENT_ID_ATTRIBUTE);
            if (clientId == null) {
                clientId = clientRepository.addClient("http://localhost:8080"); //TODO this is now obvious nonsense
                session.setAttribute(CLIENT_ID_ATTRIBUTE, clientId);
            }
            return clientId;
        }
    }

    public static UUID clientId(Map<String, Object> webSocketSessionAttributes) {
        return webSocketSessionAttributes == null ? null : (UUID) webSocketSessionAttributes.get(CLIENT_ID_ATTRIBUTE);
    }
}
