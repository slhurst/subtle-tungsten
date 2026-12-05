package org.merrihurst.subtletungsten.web;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ClientSessionTest {

    private final ClientSession clientSession = new ClientSession();
    private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/");
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    private String setCookie() {
        return response.getHeader(HttpHeaders.SET_COOKIE);
    }

    private static Cookie cookie(String value) {
        return new Cookie(ClientSession.CLIENT_ID_COOKIE, value);
    }

    @Test
    void aNewBrowserIsGivenAnIdForAYear() {
        UUID id = clientSession.clientId(request, response);

        assertTrue(setCookie().startsWith(ClientSession.CLIENT_ID_COOKIE + "=" + id + ";"), setCookie());
        assertTrue(setCookie().contains("; Path=/;"), setCookie());
        assertTrue(setCookie().contains("; Max-Age=31536000;"), setCookie());
        assertTrue(setCookie().contains("; HttpOnly"), setCookie());
        assertTrue(setCookie().contains("; SameSite=Lax"), setCookie());
        assertFalse(setCookie().contains("Secure"), setCookie());
        assertNull(request.getSession(false), "the HTTP session isn't needed");
    }

    @Test
    void aReturningBrowserKeepsItsIdAndHasTheCookieRenewed() {
        UUID id = UUID.randomUUID();
        request.setCookies(new Cookie("other", "x"), cookie(id.toString()));

        assertEquals(id, clientSession.clientId(request, response));
        assertTrue(setCookie().startsWith(ClientSession.CLIENT_ID_COOKIE + "=" + id + ";"), setCookie());
        assertTrue(setCookie().contains("; Max-Age=31536000;"), setCookie());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "nonsense", "1-2-3-4-5", "123e4567-e89b-12d3-a456-42661417400g"})
    void aMalformedIdIsReplaced(String value) {
        request.setCookies(cookie(value));

        assertEquals(Optional.empty(), clientSession.cookieClientId(request));
        UUID id = clientSession.clientId(request, response);
        assertTrue(setCookie().startsWith(ClientSession.CLIENT_ID_COOKIE + "=" + id + ";"), setCookie());
    }

    @Test
    void aUsableCookieIsFoundBehindAMalformedOneOfTheSameName() {
        UUID id = UUID.randomUUID();
        request.setCookies(cookie("nonsense"), cookie(id.toString()));

        assertEquals(Optional.of(id), clientSession.cookieClientId(request));
    }

    @Test
    void theCookieIsKeptToTheAppsPathAndToHttpsIfServedThatWay() {
        request.setContextPath("/cricket");
        request.setSecure(true);

        clientSession.clientId(request, response);

        assertTrue(setCookie().contains("; Path=/cricket/;"), setCookie());
        assertTrue(setCookie().contains("; Secure"), setCookie());
    }

    @Test
    void aPostWithoutACookieIsRefusedRatherThanGivenANewId() {
        request.setMethod("POST");

        ResponseStatusException refused = assertThrows(ResponseStatusException.class,
                () -> clientSession.clientId(request, response));
        assertEquals(HttpStatus.FORBIDDEN, refused.getStatusCode());
        assertNull(setCookie(), "the browser's own cookie mustn't be replaced");
    }

    @Test
    void aPostWithACookieKeepsItsId() {
        UUID id = UUID.randomUUID();
        request.setMethod("POST");
        request.setCookies(cookie(id.toString()));

        assertEquals(id, clientSession.clientId(request, response));
        assertNotNull(setCookie());
    }

    @Test
    void aHeadRequestCountsAsAskingForThePage() {
        request.setMethod("HEAD");

        assertNotNull(clientSession.clientId(request, response));
    }

    @Test
    void renewingNeverGivesOutAnId() {
        clientSession.renew(request, response);

        assertNull(setCookie());
    }

    @Test
    void aWebSocketSessionWithoutAttributesHasNoId() {
        assertNull(ClientSession.clientId((Map<String, Object>) null));
    }
}
