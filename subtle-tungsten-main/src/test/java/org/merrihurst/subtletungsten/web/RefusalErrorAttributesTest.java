package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.Test;
import org.springframework.boot.web.error.ErrorAttributeOptions;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class RefusalErrorAttributesTest {

    private final RefusalErrorAttributes errorAttributes = new RefusalErrorAttributes();

    /** The error page's attributes after a request failed with the given exception. */
    private Map<String, Object> afterError(Exception error) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        errorAttributes.resolveException(request, new MockHttpServletResponse(), null, error);
        return errorAttributes.getErrorAttributes(new ServletWebRequest(request), ErrorAttributeOptions.defaults());
    }

    @Test
    void aRefusalGivesItsReason() {
        assertEquals("No team 99", afterError(new ResponseStatusException(HttpStatus.BAD_REQUEST, "No team 99")).get("reason"));
    }

    @Test
    void aRefusedCareerActionLeadsBackToTheCareer() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("jakarta.servlet.error.request_uri", "/career/stadium/build");
        errorAttributes.resolveException(request, new MockHttpServletResponse(), null,
                new ResponseStatusException(HttpStatus.CONFLICT, "The club can't afford £250,000"));
        Map<String, Object> attributes = errorAttributes.getErrorAttributes(new ServletWebRequest(request),
                ErrorAttributeOptions.defaults());
        assertEquals(true, attributes.get("career"));
        assertFalse(afterError(new ResponseStatusException(HttpStatus.CONFLICT, "No team")).containsKey("career"));
    }

    @Test
    void aRefusalWithoutAReasonGivesNone() {
        assertFalse(afterError(new ResponseStatusException(HttpStatus.CONFLICT)).containsKey("reason"));
    }

    @Test
    void anyOtherErrorKeepsItsMessageHidden() {
        Map<String, Object> attributes = afterError(new IllegalStateException("connection string with a password"));
        assertFalse(attributes.containsKey("reason"));
        assertFalse(attributes.containsKey("message"));
    }
}
