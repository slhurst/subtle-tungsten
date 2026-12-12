package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.mock.web.MockHttpServletRequest;
import jakarta.servlet.http.Cookie;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CareerMatchAdviceTest {
    private final CareerService careers = mock(CareerService.class);
    private final CareerMatchAdvice advice = new CareerMatchAdvice(new ClientSession(), careers);
    private final MockHttpServletRequest browser = new MockHttpServletRequest();

    CareerMatchAdviceTest() {
        browser.setCookies(new Cookie(ClientSession.CLIENT_ID_COOKIE, UUID.randomUUID().toString()));
    }

    @Test
    void aMatchOfTheCareerIsSaidToBeOne() {
        when(careers.playsInCareer(any(), anyLong())).thenReturn(true);
        assertTrue(advice.careerMatch(5L, browser));
    }

    @Test
    void aFriendlyIsNot() {
        assertFalse(advice.careerMatch(5L, browser));
        assertFalse(advice.careerMatch(null, browser));
    }
}
