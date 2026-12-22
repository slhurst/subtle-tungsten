package org.merrihurst.subtletungsten.league.cricket.rules;

import org.merrihurst.career.extension.Extension;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Every change the League has made to its rules in a career, from which any season's rules follow
 * ({@link #rules}). Only the changes are kept, so a career whose rules have never changed holds nothing, and an old
 * save without the slot reads as one.
 *
 * @param changes in the order they were made, which is the order of their seasons, as they're kept whatever order
 *                they're given in, so that a season's rules never depend on how a save listed them
 */
public record Rulebook(List<RuleChange> changes) {

    public static final Rulebook EMPTY = new Rulebook(List.of());

    /**
     * The rulebook's slot on a career, which only cricket's careers have.
     */
    public static final Extension<Rulebook> EXTENSION = new Extension<>("rulebook", Rulebook.class, EMPTY);

    public Rulebook {
        changes = changes == null ? List.of()
                : changes.stream().sorted(Comparator.comparingInt(RuleChange::season)).toList();
    }

    /**
     * @return the rules of the season: the standard ones, with every change made for it or before
     */
    public SeasonRules rules(int season) {
        SeasonRules rules = SeasonRules.STANDARD;
        for (RuleChange change : changes) {
            if (change.season() <= season) {
                rules = rules.with(change.rule(), change.to());
            }
        }
        return rules;
    }

    /**
     * @return the changes that came in in the season or before it, the latest first
     */
    public List<RuleChange> madeBy(int season) {
        return changes.stream().filter(c -> c.season() <= season)
                .sorted(Comparator.comparingInt(RuleChange::season).reversed()).toList();
    }

    /**
     * @return the rulebook with the change made too
     */
    public Rulebook with(RuleChange change) {
        List<RuleChange> more = new ArrayList<>(changes);
        more.add(change);
        return new Rulebook(more);
    }
}
