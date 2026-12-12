package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.engine.moment.MomentThreshold;

import java.util.ArrayList;
import java.util.List;

/**
 * Decides which of an over's moments are sent with their scripts. A script is by far the biggest thing in a reply, and
 * the over's balls are sent again from the first with every reply, so a page is only sent the scripts it could play:
 * those its user's setting lets through, of balls it hasn't been sent before.
 */
final class MomentScripts {

    private MomentScripts() {
    }

    /**
     * @param balls     the balls of one over, from its first
     * @param shown     how many of them the page had been sent before it asked, which it never replays
     * @param threshold the user's setting
     * @return the balls, with a script only on those still to be shown whose moment the setting lets through
     */
    static List<MatchState.Ball> wanted(List<MatchState.Ball> balls, int shown, MomentThreshold threshold) {
        List<MatchState.Ball> wanted = new ArrayList<>(balls.size());
        for (int i = 0; i < balls.size(); i++) {
            MatchState.Ball ball = balls.get(i);
            MatchState.Moment moment = ball.moment();
            boolean unwanted = moment != null && moment.script() != null
                    && (i < shown || !threshold.lets(moment.weight()));
            wanted.add(unwanted ? ball.withMoment(moment.withScript(null)) : ball);
        }
        return List.copyOf(wanted);
    }
}
