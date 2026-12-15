package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.engine.ball.KeeperStance;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;

/**
 * Where the keeper chooses to stand. It's the keeper's own decision, as where to aim is the bowler's, and it draws
 * nothing.
 */
public final class StandingUp {

    /**
     * The keeping rating at which a keeper trusts their hands to stand up to a medium pacer even in a long match,
     * where a batter has no reason to charge and every bye counts.
     */
    static final int UP_IN_A_LONG_MATCH = 80;

    private StandingUp() {
    }

    /**
     * A keeper stands up to a medium pacer in limited-overs cricket, to stop the batter walking down the pitch to
     * them, and in a long match only if they're good enough to take the ball cleanly. Anyone quicker is kept to from
     * well back. A spinner always has the keeper up, which is their usual odds.
     *
     * @return where the keeper stands to this bowler
     */
    public static KeeperStance stance(Player keeper, Player bowler, MatchType matchType) {
        BowlingStyle style = bowler.bowlingAttributes().style();
        if (style.isSpin()) {
            return KeeperStance.USUAL;
        }
        if (style != BowlingStyle.MEDIUM) {
            return KeeperStance.BACK;
        }
        return !matchType.isMultiDay() || keeper.fielding().keeping() >= UP_IN_A_LONG_MATCH
                ? KeeperStance.UP : KeeperStance.BACK;
    }
}
