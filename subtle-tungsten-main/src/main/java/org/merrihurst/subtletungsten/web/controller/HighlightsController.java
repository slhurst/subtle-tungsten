package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.api.dto.toclient.Highlight;
import org.merrihurst.subtletungsten.match.HighlightChoice;
import org.merrihurst.subtletungsten.match.Highlights;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * A finished match's highlights, as data for its end page ({@code highlights.js}). The page carries the default
 * reel already, in words; it asks here for the reel with its setting when one is to be played or its user watches
 * more than the default, and for each moment's script as it comes to play it.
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
     * The match's reel.
     *
     * @param highlights each highlight without its script
     * @param stage      where they're played and what the sides wear, for the stage, as {@code MatchState.setting}
     *                   is in play
     */
    public record Reel(List<Highlight> highlights, Highlights.Stage stage) {
    }

    /**
     * @param moments the user's setting on the innings page, as its {@code moments} header names it, or the one they
     *                chose for the reel
     * @param kinds   what kind of moments to show, a {@link HighlightChoice.Kinds}' name
     * @param innings the only innings to show moments from, counting from 1, or nothing for every innings
     * @param player  the only player whose moments to show, by name, or nothing for everyone's
     * @param length  how many moments the reel may have, a {@link HighlightChoice.Length}'s name. What a browser
     *                sends is never trusted, so anything that isn't one of these gets the default
     */
    @GetMapping("/match/highlights")
    public Reel reel(@RequestParam("matchId") long matchId,
                     @RequestParam(name = "moments", required = false) String moments,
                     @RequestParam(name = "kinds", required = false) String kinds,
                     @RequestParam(name = "innings", required = false) String innings,
                     @RequestParam(name = "player", required = false) String player,
                     @RequestParam(name = "length", required = false) String length,
                     HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        return MainController.refusalAsHttpError(() -> new Reel(
                highlights.reel(clientId, matchId, HighlightChoice.parse(moments, kinds, innings, player, length)),
                highlights.stage(clientId, matchId)));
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
