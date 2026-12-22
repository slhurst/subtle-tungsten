package org.merrihurst.subtletungsten.league.cricket.rules;

import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;

import java.util.Objects;

/**
 * A change the League made to one of its rules over a winter, which holds from the season named on.
 *
 * @param season the first season it holds in
 * @param from   the rule's value before
 * @param to     its value from the season on
 */
public record RuleChange(int season, Rule rule, int from, int to) {

    private static final String[] WORDS = {"no", "one", "two", "three", "four", "five", "six", "seven", "eight",
            "nine", "ten", "eleven", "twelve"};

    public RuleChange {
        Objects.requireNonNull(rule, "rule");
        if (from == to || to < rule.fewest() || to > rule.most()) {
            throw new IllegalArgumentException(rule + " can't change from " + from + " to " + to);
        }
    }

    /**
     * @return what the change means, as the clause of a sentence: "an XI may field three overseas players, not two"
     */
    public String describe() {
        boolean up = to > from;
        return switch (rule) {
            case OVERSEAS -> "an XI may field " + words(to) + " overseas players, not " + words(from);
            case PITCH_PENALTY -> "a poor pitch costs " + to + " points in a four-day match, "
                    + (up ? "up" : "down") + " from " + from + ", and "
                    + SeasonRules.STANDARD.with(rule, to).pitchPenalty(CricketFormats.ONE_DAY)
                    + " in a limited-overs match";
            case DRAW_POINTS -> "a drawn four-day match is worth " + to + " points, not " + from;
            case FOUR_DAY_ROUNDS, ONE_DAY_ROUNDS, T20_ROUNDS -> up && to == rule.most()
                    ? "every club meets every other in its division in the " + label(rule.format())
                            + " league again"
                    : "the " + label(rule.format()) + " league " + (up ? "goes back up" : "is cut") + " to " + to
                            + " rounds, from " + from;
        };
    }

    /**
     * @return the number in words, as a sentence would have a small one
     */
    static String words(int number) {
        return number >= 0 && number < WORDS.length ? WORDS[number] : String.valueOf(number);
    }

    /**
     * @return the format as a sentence names it: "four-day", "one-day" or "T20"
     */
    static String label(CompetitionFormat format) {
        return CricketFormats.pick(format, "four-day", "one-day", "T20");
    }
}
