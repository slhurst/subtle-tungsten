package org.merrihurst.subtletungsten.model.league;

import java.util.List;

/**
 * One innings of a played fixture, as a summary scorecard has it: the total, and the best of its batting and bowling.
 * A career's snapshot keeps only the totals ({@link #totalOnly}), which is all a fixture list needs; the figures are
 * kept with the fixture's full result, which is read back only to show its scorecard.
 *
 * @param clubId  the batting side's club
 * @param balls   the legal balls the innings lasted
 * @param batters the innings' leading run scorers, best first
 * @param bowlers its leading wicket takers, best first
 */
public record InningsScore(int clubId, int runs, int wickets, int balls, boolean declared, List<Batting> batters,
                           List<Bowling> bowlers) {

    public InningsScore {
        // An older save, or a snapshot's copy, may have no figures
        batters = batters == null ? List.of() : List.copyOf(batters);
        bowlers = bowlers == null ? List.of() : List.copyOf(bowlers);
    }

    /**
     * One batter's innings. The name is kept as well as the id so that the card can still be shown once the player
     * has left the game.
     */
    public record Batting(int playerId, String name, int runs, int balls, boolean notOut) {
    }

    /**
     * One bowler's figures in the innings.
     *
     * @param balls legal balls
     */
    public record Bowling(int playerId, String name, int balls, int runs, int wickets) {
    }

    /**
     * @return the innings without its batting and bowling
     */
    public InningsScore totalOnly() {
        return new InningsScore(clubId, runs, wickets, balls, declared, List.of(), List.of());
    }
}
