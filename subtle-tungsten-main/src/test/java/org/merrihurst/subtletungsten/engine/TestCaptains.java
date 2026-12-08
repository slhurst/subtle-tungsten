package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.engine.mind.UserCaptain;
import org.merrihurst.subtletungsten.model.Appeal;

/**
 * The pairs of captains tests play innings with: the computer's for both sides, or the user's for one of them, as
 * {@code MatchService} gives them.
 */
public final class TestCaptains {

    /** The computer captains both sides, as in the batch simulator, so play never stops for the user. */
    public static final InningsCalculator.Captains COMPUTER =
            InningsCalculator.Captains.both(new RulebookCaptain());

    /** The user's side is batting, so play stops for them to choose batters and to review. */
    public static final InningsCalculator.Captains USER_BATTING =
            new InningsCalculator.Captains(new UserCaptain(), new RulebookCaptain());

    /** The user's side is bowling, so play stops for them to review. */
    public static final InningsCalculator.Captains USER_BOWLING =
            new InningsCalculator.Captains(new RulebookCaptain(), new UserCaptain());

    private TestCaptains() {
    }

    /**
     * @param side the user's side, or {@code null} for the computer to captain both
     */
    public static InningsCalculator.Captains userOn(Appeal.Side side) {
        return side == null ? COMPUTER : side == Appeal.Side.BATTING ? USER_BATTING : USER_BOWLING;
    }
}
