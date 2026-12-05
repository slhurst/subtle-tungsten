package org.merrihurst.subtletungsten.web.stompwebsocket;

import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;

/**
 * Copies the client id from the handshake's cookie into the WebSocket session attributes. A tab left open reconnects
 * by itself, possibly before it has made any other request, so the cookie is all there is to recognise it by.
 * <p>
 * A handshake without a usable cookie is let through with no id, so every match is refused to it. No id is made up
 * here, as the browser only gets one from a page.
 */
class ClientIdHandshakeInterceptor implements HandshakeInterceptor {

    private final ClientSession clientSession;

    ClientIdHandshakeInterceptor(ClientSession clientSession) {
        this.clientSession = clientSession;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler,
                                   Map<String, Object> attributes) {
        // The app only runs in a servlet container
        clientSession.cookieClientId(((ServletServerHttpRequest) request).getServletRequest())
                .ifPresent(id -> attributes.put(ClientSession.CLIENT_ID_ATTRIBUTE, id));
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler,
                               Exception exception) {
        // Nothing to tidy up
    }
}
