package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.match.MatchService;
import org.merrihurst.subtletungsten.match.MatchSetup;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.ModelAndView;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Takes a tied match on to its super overs (docs/super-overs.md). Each is a match of its own, which the ordinary match
 * pages show and play once its batters are named.
 */
@RestController
public class SuperOverController {

    private final ClientSession clientSession;
    private final MatchService matches;
    private final MatchSetup setup;

    public SuperOverController(ClientSession clientSession, MatchService matches, MatchSetup setup) {
        this.clientSession = clientSession;
        this.matches = matches;
        this.setup = setup;
    }

    /**
     * Goes to the match's next super over, or the one under way. Posting it again finds the same one.
     */
    @PostMapping("/superOver")
    public ModelAndView play(@RequestParam("matchId") long matchId, HttpServletRequest request,
                             HttpServletResponse response, Map<String, Object> model) {
        UUID clientId = clientSession.clientId(request, response);
        Match superOver = MainController.refusalAsHttpError(() -> setup.superOver(clientId, matchId));
        return redirect("/match?matchId=" + superOver.id(), model);
    }

    /**
     * Starts a super over with the batters named, or shows the choice again, saying why, if they can't be the three.
     */
    @PostMapping("/superOver/start")
    public ModelAndView start(@RequestParam("matchId") long matchId,
                              @RequestParam(name = "batters", defaultValue = "") List<String> batters,
                              HttpServletRequest request, HttpServletResponse response, Map<String, Object> model) {
        UUID clientId = clientSession.clientId(request, response);
        try {
            setup.startSuperOver(clientId, matchId, batters);
        } catch (MatchService.RequestRefused e) {
            if (e.reason() != MatchService.RequestRefused.Reason.BAD_REQUEST) {
                return MainController.refusalAsHttpError(() -> {
                    throw e;
                });
            }
            Match superOver = MainController.refusalAsHttpError(() -> matches.match(clientId, matchId));
            return PageModel.view("superOver", SuperOverPage.of(superOver, batters, e.getMessage(),
                    matches.saveWarning(clientId, matchId)), model);
        }
        return redirect("/match?matchId=" + matchId, model);
    }

    /**
     * Has the super overs played out, and shows the match they settle.
     */
    @PostMapping("/superOver/simulate")
    public ModelAndView simulate(@RequestParam("matchId") long matchId, HttpServletRequest request,
                                 HttpServletResponse response, Map<String, Object> model) {
        UUID clientId = clientSession.clientId(request, response);
        long tied = MainController.refusalAsHttpError(() -> setup.playSuperOversOut(clientId, matchId)).match().id();
        return redirect("/afterInnings?matchId=" + tied, model);
    }

    private static ModelAndView redirect(String to, Map<String, Object> model) {
        // Emptied so nothing in it is added to the redirect's address
        model.clear();
        return new ModelAndView("redirect:" + to);
    }
}
