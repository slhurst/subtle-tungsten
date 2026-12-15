package org.merrihurst.subtletungsten.engine.ball;

/**
 * Where the wicketkeeper stands to a pace bowler. Against spin the keeper is always up at the stumps, so the stance
 * only changes anything against pace.
 */
public enum KeeperStance {
    /**
     * Wherever keepers usually stand to this bowler, which is how the engine was calibrated: back to pace, but now and
     * then up to a medium pacer, so a medium pacer gets the odd stumping.
     */
    USUAL,
    /**
     * Up at the stumps, which keeps the batter in their crease, so a pace bowler can get a stumping. Taking a seamer up
     * close is harder, so more byes get through.
     */
    UP,
    /**
     * Back from the stumps, where no stumping is possible against pace.
     */
    BACK
}
