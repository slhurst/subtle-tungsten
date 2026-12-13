package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.api.dto.toclient.Highlight;
import org.merrihurst.subtletungsten.engine.moment.MomentThreshold;
import org.merrihurst.subtletungsten.match.Highlights;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * A finished match's highlights, as data for its end page ({@code highlights.js}). The page carries the default
 * reel already; it asks here for the reel of a user who watches more than the default, and for each moment's script
 * as it comes to play it.
 */
@RestController
public class HighlightsController {

    private final ClientSession clientSession;
    private final Highlights highlights;

    public HighlightsController(ClientSession clientSession, Highlights highlights) {
        this.clientSession = clientSession;
        this.highlights = highlights;
    }

    /**
     * The match's reel, each highlight without its script.
     */
    public record Reel(List<Highlight> highlights) {
    }

    /**
     * @param moments the user's setting on the innings page, as its {@code moments} header names it. What a browser
     *                sends is never trusted to be one, so anything else gets the default
     */
    @GetMapping("/match/highlights")
    public Reel reel(@RequestParam("matchId") long matchId,
                     @RequestParam(name = "moments", required = false) String moments,
                     HttpServletRequest request, HttpServletResponse response) {
        return new Reel(MainController.refusalAsHttpError(() -> highlights.reel(
                clientSession.clientId(request, response), matchId, MomentThreshold.parse(moments))));
    }

    /**
     * One highlight with its script, by its ball's address in the match, each number counting from 1.
     */
    @GetMapping("/match/highlight")
    public Highlight one(@RequestParam("matchId") long matchId, @RequestParam("innings") int innings,
                         @RequestParam("over") int over, @RequestParam("delivery") int delivery,
                         HttpServletRequest request, HttpServletResponse response) {
        return MainController.refusalAsHttpError(() -> highlights.one(clientSession.clientId(request, response),
                matchId, innings, over, delivery));
    }
}
