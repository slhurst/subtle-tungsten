package org.merrihurst.subtletungsten.league.cricket;

/**
 * What one side scored over the whole fixture.
 *
 * @param netRunRateBalls the balls its runs count over for net run rate: the balls it faced, or its full allocation if
 *                        it was bowled out
 */
public record SideScore(int runs, int wickets, int netRunRateBalls) {
    public static final SideScore NONE = new SideScore(0, 0, 0);
}
