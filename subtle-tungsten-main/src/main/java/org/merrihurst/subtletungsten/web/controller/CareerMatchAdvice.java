package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.web.ClientSession;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Tells the match pages whether the match belongs to the client's career, so that the page at its end can lead back to
 * the career. It's here rather than in {@link MainController} so that the match pages needn't know about careers.
 */
@ControllerAdvice(assignableTypes = MainController.class)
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
}
