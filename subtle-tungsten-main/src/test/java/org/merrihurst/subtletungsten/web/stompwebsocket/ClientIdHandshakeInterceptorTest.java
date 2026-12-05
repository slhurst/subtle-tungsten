package org.merrihurst.subtletungsten.web.stompwebsocket;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ClientIdHandshakeInterceptorTest {

    private final ClientIdHandshakeInterceptor interceptor = new ClientIdHandshakeInterceptor(new ClientSession());

    private Map<String, Object> handshake(Cookie... cookies) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (cookies.length > 0) {
            request.setCookies(cookies);
        }
        Map<String, Object> attributes = new HashMap<>();
        assertTrue(interceptor.beforeHandshake(new ServletServerHttpRequest(request), null, null, attributes));
        return attributes;
    }

    @Test
    void theCookiesIdIsCopiedToTheWebSocketSession() {
        UUID id = UUID.randomUUID();

        Map<String, Object> attributes = handshake(new Cookie(ClientSession.CLIENT_ID_COOKIE, id.toString()));

        assertEquals(id, ClientSession.clientId(attributes));
    }

    @Test
    void aHandshakeWithoutAUsableCookieHasNoId() {
        assertEquals(Map.of(), handshake());
        assertEquals(Map.of(), handshake(new Cookie(ClientSession.CLIENT_ID_COOKIE, "nonsense")));
    }
}
