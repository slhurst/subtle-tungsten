package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.career.Career;
import org.merrihurst.subtletungsten.service.CareerService;
import org.merrihurst.subtletungsten.web.ClientSession;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.UUID;

/**
 * Tells the match pages whether the match belongs to the client's career, so that the page at its end can lead back to
 * the career. It's here rather than in {@link MainController} so that the match pages needn't know about careers.
 */
@ControllerAdvice(assignableTypes = {MainController.class, SuperOverController.class})
public class CareerMatchAdvice {
    private final ClientSession clientSession;
    private final CareerService careers;

    public CareerMatchAdvice(ClientSession clientSession, CareerService careers) {
        this.clientSession = clientSession;
        this.careers = careers;
    }

    @ModelAttribute("careerMatch")
    public boolean careerMatch(@RequestParam(name = "matchId", required = false) Long matchId,
                               HttpServletRequest request) {
        return matchId != null && clientSession.cookieClientId(request)
                .map(client -> careers.playsInCareer(client, matchId)).orElse(false);
    }

    /**
     * @return the career the match is played for, for the form back to it to say which it means, or {@code null} if it
     * isn't a career match
     */
    @ModelAttribute("careerId")
    public UUID careerId(@RequestParam(name = "matchId", required = false) Long matchId, HttpServletRequest request) {
        return matchId == null ? null : clientSession.cookieClientId(request)
                .filter(client -> careers.playsInCareer(client, matchId))
                .flatMap(careers::career).map(Career::id).orElse(null);
    }

    /**
     * @return what the match is in the career (its competition, and what rides on it), for the scoreboard to say, or
     * {@code null} if it isn't a career match
     */
    @ModelAttribute("careerContext")
    public String careerContext(@RequestParam(name = "matchId", required = false) Long matchId,
                                HttpServletRequest request) {
        return matchId == null ? null : clientSession.cookieClientId(request)
                .flatMap(client -> careers.matchContext(client, matchId)).orElse(null);
    }
}
