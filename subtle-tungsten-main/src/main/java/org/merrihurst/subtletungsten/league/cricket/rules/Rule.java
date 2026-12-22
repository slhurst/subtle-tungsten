package org.merrihurst.subtletungsten.league.cricket.rules;

import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.SquadSelector;
import org.merrihurst.subtletungsten.league.cricket.groundspeople.PitchInspector;

/**
 * A rule the League may change between seasons, held as a single number, with the bounds it keeps it in. The bounds
 * are narrow on purpose: a change should be felt, as a governing body's tinkering is, without making a different game
 * of it, and none may leave a side unable to be picked or a season unable to be scheduled. The names are saved in
 * careers, so they never change.
 */
public enum Rule {

    /**
     * How many overseas players an XI may field. It never falls below the standard two, since a squad is only sure of
     * nine home players ({@code CricketSport.SQUADS}), and a lower limit could leave a club without a legal XI.
     */
    OVERSEAS(SquadSelector.MAX_OVERSEAS, 2, 3, 1, 2),
    /**
     * What the pitch inspector docks for a first poor pitch in a four-day match; a limited-overs match costs a quarter of
     * it, as it does under the standard rules.
     */
    PITCH_PENALTY(PitchInspector.FOUR_DAY_POINTS, 4, 12, 4, 2),
    /** What a drawn four-day match is worth to each side, against a win's twelve. */
    DRAW_POINTS(4, 2, 6, 1, 2),
    /**
     * How many rounds of each format a division plays: eleven is every other club once in a division of twelve, and
     * fewer means some pairs don't meet that season. A division with fewer clubs plays as many rounds as it can, up to
     * the limit. Each format is weighted a third of the others, so that the balance of the formats as a whole changes
     * about as often as any other rule.
     */
    FOUR_DAY_ROUNDS(11, 9, 11, 1, 1),
    ONE_DAY_ROUNDS(11, 9, 11, 1, 1),
    T20_ROUNDS(11, 9, 11, 1, 1);

    private final int standard;
    private final int fewest;
    private final int most;
    private final int step;
    private final int weight;

    Rule(int standard, int fewest, int most, int step, int weight) {
        this.standard = standard;
        this.fewest = fewest;
        this.most = most;
        this.step = step;
        this.weight = weight;
    }

    /** @return the value before the League has changed anything, which every career starts with */
    public int standard() {
        return standard;
    }

    public int fewest() {
        return fewest;
    }

    public int most() {
        return most;
    }

    /** @return how far one change moves the value */
    public int step() {
        return step;
    }

    /** @return how likely this rule is to be the one changed, against the others */
    int weight() {
        return weight;
    }

    /**
     * @return the rule for how many rounds of the format a division plays
     */
    public static Rule rounds(CompetitionFormat format) {
        return CricketFormats.pick(format, FOUR_DAY_ROUNDS, ONE_DAY_ROUNDS, T20_ROUNDS);
    }

    /**
     * @return the format whose rounds the rule limits, or {@code null} for a rule that isn't about rounds
     */
    CompetitionFormat format() {
        return switch (this) {
            case FOUR_DAY_ROUNDS -> CricketFormats.FOUR_DAY;
            case ONE_DAY_ROUNDS -> CricketFormats.ONE_DAY;
            case T20_ROUNDS -> CricketFormats.T20;
            default -> null;
        };
    }
}
