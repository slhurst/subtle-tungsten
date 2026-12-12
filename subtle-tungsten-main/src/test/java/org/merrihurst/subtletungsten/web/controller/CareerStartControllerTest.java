package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.server.ResponseStatusException;

import java.util.OptionalInt;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * What starting a career says when the service refuses, without founding a world.
 */
class CareerStartControllerTest {

    private final CareerService careers = mock(CareerService.class);
    private final CareerStartController controller = new CareerStartController(new ClientSession(), careers, null);
    private final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/career/new");

    CareerStartControllerTest() {
        request.setCookies(new Cookie(ClientSession.CLIENT_ID_COOKIE, UUID.randomUUID().toString()));
    }

    private HttpStatus start(String replace) {
        try {
            controller.start("Sam", "unknown", 1, replace, request, new MockHttpServletResponse());
            return HttpStatus.OK;
        } catch (ResponseStatusException e) {
            return HttpStatus.valueOf(e.getStatusCode().value());
        }
    }

    @Test
    void tooManyFoundingAtOnceIsServiceUnavailable() {
        doThrow(new CareerService.Busy()).when(careers).start(any(), any(), any(), anyLong(), anyBoolean());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, start("no"));
    }

    @Test
    void aCareerThatIsntConfirmedAsReplaceableIsAConflict() {
        doThrow(new CareerService.CareerExists()).when(careers).start(any(), any(), any(), anyLong(), eq(false));
        assertEquals(HttpStatus.CONFLICT, start("no"));
        assertEquals(HttpStatus.OK, start("yes"));
        verify(careers).start(any(), eq("Sam"), eq(OptionalInt.empty()), eq(1L), eq(true));
    }
}
