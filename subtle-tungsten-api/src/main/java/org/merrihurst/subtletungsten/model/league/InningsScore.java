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
 * @param partnerships every partnership that scored, in the order they were made; kept, like the figures, only with the
 *                     full result, and none for a fixture saved before they were
 */
public record InningsScore(int clubId, int runs, int wickets, int balls, boolean declared, List<Batting> batters,
                           List<Bowling> bowlers, List<Partnership> partnerships) {

    public InningsScore {
        // An older save, or a snapshot's copy, may have no figures
        batters = batters == null ? List.of() : List.copyOf(batters);
        bowlers = bowlers == null ? List.of() : List.copyOf(bowlers);
        partnerships = partnerships == null ? List.of() : List.copyOf(partnerships);
    }

    /**
     * An innings summed up without its partnerships.
     */
    public InningsScore(int clubId, int runs, int wickets, int balls, boolean declared, List<Batting> batters,
                        List<Bowling> bowlers) {
        this(clubId, runs, wickets, balls, declared, batters, bowlers, List.of());
    }

    /**
     * Two batters' runs together, extras included.
     *
     * @param wicket   which wicket it was for, from 1 to 10
     * @param unbroken whether no wicket ended it
     */
    public record Partnership(int wicket, int runs, int firstId, String first, int secondId, String second,
                              boolean unbroken) {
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

    public InningsScore withoutPartnerships() {
        return new InningsScore(clubId, runs, wickets, balls, declared, batters, bowlers, List.of());
    }

    /**
     * @return the innings without its batting and bowling
     */
    public InningsScore totalOnly() {
        return new InningsScore(clubId, runs, wickets, balls, declared, List.of(), List.of(), List.of());
    }
}
