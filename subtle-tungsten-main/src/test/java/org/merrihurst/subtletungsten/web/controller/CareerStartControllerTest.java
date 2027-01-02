package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.Beginning;
import org.merrihurst.career.Beginnings;
import org.merrihurst.career.model.Club;
import org.merrihurst.career.model.ClubKind;
import org.merrihurst.career.model.Difficulty;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Region;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.service.CareerService;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * What starting a career says when the service refuses, without founding a world.
 */
class CareerStartControllerTest {

    private static final Club KENT = new Club(18, "Kent", "KEN", ClubKind.COUNTY, Region.SOUTH, 1, 1850, "#fff", "#000");
    private static final Club BORDER = new Club(19, "Border", "BOR", ClubKind.COUNTY, Region.NORTH, 1, 1850, "#fff",
            "#000");

    private final CareerService careers = mock(CareerService.class);
    private final ClubRepository clubs = mock(ClubRepository.class);
    private final Beginnings beginnings = mock(Beginnings.class);
    private final CareerStartController controller = new CareerStartController(new ClientSession(), careers, clubs,
            beginnings);
    private final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/career/new");

    CareerStartControllerTest() {
        request.setCookies(new Cookie(ClientSession.CLIENT_ID_COOKIE, UUID.randomUUID().toString()));
    }

    private HttpStatus start() {
        try {
            controller.start("Sam", "unknown", 1, Difficulty.NORMAL, request, new MockHttpServletResponse());
            return HttpStatus.OK;
        } catch (ResponseStatusException e) {
            return HttpStatus.valueOf(e.getStatusCode().value());
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void thePickerShowsTheDivisionTheSeedStartsEachClubIn() {
        Map<Integer, Division> staticData = Map.of(18, CountyPyramid.ONE, 19, CountyPyramid.TWO);
        when(clubs.clubs()).thenReturn(List.of(KENT, BORDER));
        when(clubs.startingDivisions()).thenReturn(staticData);
        when(beginnings.begin(List.of(KENT, BORDER), 42L)).thenReturn(new Beginning(1990,
                Map.of(18, CountyPyramid.THREE, 19, CountyPyramid.TWO), Map.of(), Map.of(), Map.of(), List.of(), null));
        when(beginnings.women(42L, 1990)).thenReturn(new Beginnings.Women(Map.of(), List.of()));
        Map<String, Object> model = controller.form(42L, request, new MockHttpServletResponse()).getModel();
        List<CareerStartController.ClubOption> options = (List<CareerStartController.ClubOption>) model.get("clubs");
        assertEquals(42L, model.get("seed"));
        assertEquals(CountyPyramid.THREE.label(), options.stream().filter(o -> o.id() == 18).findFirst().orElseThrow()
                .division(), "the career starts where the history leaves the club, not where the static data has it");
    }

    @Test
    void tooManyFoundingAtOnceIsServiceUnavailable() {
        doThrow(new CareerService.Busy()).when(careers).start(any(), any(), any(), anyLong(), any());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, start());
    }

    @Test
    void oneMoreThanTheClientMayKeepIsAConflict() {
        doThrow(new CareerRepository.TooManyCareers()).when(careers).start(any(), any(), any(), anyLong(), any());
        assertEquals(HttpStatus.CONFLICT, start());
    }

    @Test
    void aCareerThatCantBeLeftUnsavedIsServiceUnavailable() {
        doThrow(new CareerRepository.CurrentUnsaved()).when(careers).start(any(), any(), any(), anyLong(), any());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, start());
    }

    @Test
    void theCareerIsStartedAsTheFormAsks() {
        assertEquals(HttpStatus.OK, start());
        verify(careers).start(any(), eq("Sam"), eq(OptionalInt.empty()), eq(1L), eq(Difficulty.NORMAL));
    }
}
