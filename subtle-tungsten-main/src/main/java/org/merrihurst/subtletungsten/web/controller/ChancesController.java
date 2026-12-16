package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.api.dto.toclient.ChanceReport;
import org.merrihurst.subtletungsten.match.MatchService;
import org.merrihurst.subtletungsten.match.WinChances;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The chances of each result over a match, as data for the innings and end pages ({@code winChance.js}). The pages ask
 * for them apart from their replies, as working them out takes a moment the play needn't wait for.
 */
@RestController
public class ChancesController {

    private final ClientSession clientSession;
    private final MatchService matches;
    private final WinChances chances;

    public ChancesController(ClientSession clientSession, MatchService matches, WinChances chances) {
        this.clientSession = clientSession;
        this.matches = matches;
        this.chances = chances;
    }

    @GetMapping("/match/chances")
    public ChanceReport chances(@RequestParam("matchId") long matchId, HttpServletRequest request,
                                HttpServletResponse response) {
        return MainController.refusalAsHttpError(() -> chances.report(
                matches.match(clientSession.clientId(request, response), matchId)));
    }
}
