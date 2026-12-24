package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.players.Team;

/**
 * When the computer's captain forfeits its side's second innings: when {@link DeclarationRule} would close it before a
 * ball was bowled, as the lead is already a target the other side can't expect to reach in the time left, and there's
 * still time to bowl them out. That takes a match that has lost most of its time, nearly always to rain. In a day-night
 * match an evening to bowl in under the lights makes a little less of a lead enough, as it does for a declaration.
 * <p>
 * It never forfeits a first innings. That only makes sense by agreement with the other captain, who would otherwise
 * bat on, or make the side follow on, with nothing given in return.
 */
public final class ForfeitureRule {

    private ForfeitureRule() {
    }

    /**
     * @param match the match between innings
     * @param side  the side about to bat
     * @return whether it should forfeit the innings instead
     */
    public static boolean shouldForfeit(Match match, Team side) {
        if (match.inningses().size() != 2 || !match.canForfeit(side)) {
            return false;
        }
        int oversLeft = match.maxOversForNextInnings();
        double progress = match.progress();
        return DeclarationRule.shouldDeclare(match.type(),
                new DeclarationRule.Situation(3, 0, match.leadOf(side), oversLeft, progress, 0,
                        UnderLights.eveningToBowlIn(match, match.oversElapsed())));
    }
}
