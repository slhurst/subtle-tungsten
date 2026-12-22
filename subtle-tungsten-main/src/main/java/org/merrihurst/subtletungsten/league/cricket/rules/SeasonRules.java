package org.merrihurst.subtletungsten.league.cricket.rules;

import org.merrihurst.career.Career;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.PointsSystem;
import org.merrihurst.subtletungsten.league.cricket.groundspeople.PitchInspector;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The League's rules for one season, as its {@link Rulebook} has them: the value of each {@link Rule}. They're worked
 * out from the rulebook whenever they're wanted, never saved.
 *
 * @param values each rule's value, every rule among them
 */
public record SeasonRules(Map<Rule, Integer> values) {

    /** The rules a career starts with, and that every match outside a career plays to. */
    public static final SeasonRules STANDARD = standard();

    public SeasonRules {
        EnumMap<Rule, Integer> copy = new EnumMap<>(Rule.class);
        copy.putAll(values);
        for (Rule rule : Rule.values()) {
            Integer value = copy.get(rule);
            if (value == null || value < rule.fewest() || value > rule.most()) {
                throw new IllegalArgumentException(rule + " can't be " + value);
            }
        }
        values = Map.copyOf(copy);
    }

    private static SeasonRules standard() {
        Map<Rule, Integer> values = new EnumMap<>(Rule.class);
        for (Rule rule : Rule.values()) {
            values.put(rule, rule.standard());
        }
        return new SeasonRules(values);
    }

    /**
     * @return the rules of the season the career is in
     */
    public static SeasonRules of(Career career) {
        return career.extension(Rulebook.EXTENSION).rules(career.season());
    }

    public int get(Rule rule) {
        return values.get(rule);
    }

    /**
     * @return these rules with the one changed
     */
    public SeasonRules with(Rule rule, int value) {
        Map<Rule, Integer> changed = new EnumMap<>(values);
        changed.put(rule, value);
        return new SeasonRules(changed);
    }

    /** @return the most overseas players an XI may field */
    public int maxOverseas() {
        return get(Rule.OVERSEAS);
    }

    /**
     * @param base the points the sport pays when the League has changed nothing
     * @return what each result is worth this season: the base, with a four-day draw worth what the rules say once
     * they've changed it
     */
    public PointsSystem points(PointsSystem base) {
        int draw = get(Rule.DRAW_POINTS);
        if (draw == Rule.DRAW_POINTS.standard()) {
            return base;
        }
        PointsSystem.FormatPoints fourDay = base.fourDay();
        return new PointsSystem(new PointsSystem.FormatPoints(fourDay.win(), fourDay.tie(), draw, fourDay.washedOut()),
                base.oneDay(), base.t20());
    }

    /**
     * @return the points docked for a first poor pitch in a match of the format, twice as many for a second offence
     */
    public int pitchPenalty(CompetitionFormat format) {
        int fourDay = get(Rule.PITCH_PENALTY);
        return CricketFormats.FOUR_DAY.equals(format) ? fourDay
                : fourDay * PitchInspector.LIMITED_OVERS_POINTS / PitchInspector.FOUR_DAY_POINTS;
    }

    /**
     * @return the most rounds of the format a division plays
     */
    public int rounds(CompetitionFormat format) {
        return get(Rule.rounds(format));
    }

    /**
     * @return whether a division plays as many rounds of each format under these rules as under the others
     */
    public boolean sameRounds(SeasonRules other) {
        return CricketFormats.ALL.stream().allMatch(f -> rounds(f) == other.rounds(f));
    }

    /**
     * @return the rules in sentences, for the page that shows them; what each result is worth is shown in a table of
     * its own
     */
    public List<String> describe() {
        List<String> lines = new ArrayList<>();
        lines.add("An XI may field no more than " + RuleChange.words(maxOverseas()) + " overseas players.");
        lines.add("A poor pitch costs the home side " + pitchPenalty(CricketFormats.FOUR_DAY)
                + " points in a four-day match and " + pitchPenalty(CricketFormats.ONE_DAY)
                + " in a limited-overs match, and twice as many for a second offence in the season.");
        for (CompetitionFormat format : CricketFormats.ALL) {
            int rounds = rounds(format);
            String label = capitalised(RuleChange.label(format));
            lines.add(rounds == Rule.rounds(format).most()
                    ? label + " matches: each club meets every other in its division once."
                    : label + " matches: no more than " + rounds
                            + " rounds, so in a full division not every club meets every other.");
        }
        return lines;
    }

    /**
     * @return the words with a capital letter, as a sentence starts
     */
    public static String capitalised(String words) {
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }
}
