package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.model.Match;

import java.util.Map;

/**
 * What the match start page shows: who's playing, and how the toss went if the coin has been tossed.
 */
final class TossPage {

    private TossPage() {
    }

    /**
     * @param kept whether the XI selection was resubmitted with changes the match is too far along to take
     */
    static void put(Match match, boolean kept, Map<String, Object> model) {
        model.put("playerTeam", match.playerTeam().name());
        model.put("oppositionTeam", match.opposingTeam().name());
        model.put("playerTeamId", match.playerTeam().id());
        model.put("oppositionTeamId", match.opposingTeam().id());
        model.put("matchId", match.id());
        // Only a tossed match keeps its XIs, whatever the address says
        model.put("kept", kept && match.toss() != null);
        if (match.toss() != null) {
            model.put("toss", MainController.TossResult.of(match));
        }
    }
}
