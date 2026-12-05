package org.merrihurst.subtletungsten.web;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Each browser is its own client. The client id is held in a long-lived cookie rather than the HTTP session, so a
 * browser keeps its identity when it's closed or the app restarts. The WebSocket handshake copies the id into the
 * WebSocket session attributes, so both controllers see the same id.
 * <p>
 * The cookie is the only credential: whoever holds an id can play that browser's matches. Ids are random UUIDs, which
 * can't practically be guessed.
 */
@Component
public class ClientSession {
    public static final String CLIENT_ID_COOKIE = "subtle-tungsten-client";
    public static final String CLIENT_ID_ATTRIBUTE = "clientId";
    private static final Duration COOKIE_LIFETIME = Duration.ofDays(365);

    /**
     * Identifies the browser making a page request, and renews its cookie. Only a request for a page by its address
     * gives a browser without a usable cookie a new id. A form posted from another site arrives without the cookie,
     * as it's {@code SameSite=Lax}, so answering it with a new id would replace the browser's own and lose its
     * matches.
     *
     * @throws ResponseStatusException if the request needs an id the browser already has, but it sent none
     */
    public UUID clientId(HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = cookieClientId(request).orElseGet(() -> newClientId(request));
        sendCookie(clientId, request, response);
        return clientId;
    }

    /**
     * Renews the browser's cookie if it sent a usable one, for pages that don't need to know who's asking.
     */
    public void renew(HttpServletRequest request, HttpServletResponse response) {
        cookieClientId(request).ifPresent(clientId -> sendCookie(clientId, request, response));
    }

    private static UUID newClientId(HttpServletRequest request) {
        HttpMethod method = HttpMethod.valueOf(request.getMethod());
        if (!HttpMethod.GET.equals(method) && !HttpMethod.HEAD.equals(method)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Your browser didn't send this app's cookie. Go back to the start and try again");
        }
        return UUID.randomUUID();
    }

    // The cookie is sent every time, so its lifetime runs from the latest visit rather than the first
    private static void sendCookie(UUID clientId, HttpServletRequest request, HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(CLIENT_ID_COOKIE, clientId.toString())
                .path(request.getContextPath() + "/")
                .maxAge(COOKIE_LIFETIME)
                .httpOnly(true)
                .sameSite("Lax")
                // Only over HTTPS, as a browser wouldn't send a Secure cookie back over plain HTTP
                .secure(request.isSecure())
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    /**
     * @return the id in the request's cookie, or empty if there's no cookie or its value isn't an id
     */
    public Optional<UUID> cookieClientId(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        return Arrays.stream(cookies)
                .filter(cookie -> CLIENT_ID_COOKIE.equals(cookie.getName()))
                .map(cookie -> parse(cookie.getValue()))
                .filter(Objects::nonNull)
                .findFirst();
    }

    public static UUID clientId(Map<String, Object> webSocketSessionAttributes) {
        return webSocketSessionAttributes == null ? null : (UUID) webSocketSessionAttributes.get(CLIENT_ID_ATTRIBUTE);
    }

    private static UUID parse(String value) {
        try {
            UUID id = UUID.fromString(value);
            // fromString also accepts shortened forms, e.g. 1-2-3-4-5, which the app never hands out
            return id.toString().equals(value) ? id : null;
        } catch (IllegalArgumentException _) {
            return null;
        }
    }
}
