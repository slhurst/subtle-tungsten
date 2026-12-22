package org.merrihurst.subtletungsten.league.cricket.rules;

import org.merrihurst.career.Career;
import org.merrihurst.career.CareerHooks;
import org.merrihurst.career.NewsItem;
import org.merrihurst.career.Purpose;
import org.merrihurst.career.Streams;
import org.merrihurst.career.competition.SeasonCalendar;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.random.RandomGenerator;

/**
 * The League's rule-making over the winter: now and then it changes one of its rules for the season to come, and
 * announces it in the news. It changes at most one rule a winter, about one winter in three, and leaves a rule it has
 * just changed alone for a few winters, so that a career sees a handful of changes in a decade rather than a different
 * game every year.
 * <p>
 * It draws from a generator of its own, seeded by the career and the season the change is for, so a career's rules
 * are the same however its seasons have been played ({@code docs/rule-changes.md}).
 */
public final class RuleMaking implements CareerHooks {

    public static final RuleMaking INSTANCE = new RuleMaking();

    /** How likely the League is to change a rule in a winter. */
    static final double CHANCE = 0.35;
    /** How many winters a rule just changed is left alone for, counting the one it was changed in. */
    static final int REST = 3;

    private RuleMaking() {
    }

    @Override
    public Career winter(Career career, List<NewsItem> news) {
        // The winter is still the season just played's; what the League decides holds from the next
        int next = career.season() + 1;
        Rulebook book = career.extension(Rulebook.EXTENSION);
        Optional<RuleChange> change = decide(book, next, Streams.of(career.seed(), Purpose.RULES, next, 0));
        if (change.isEmpty()) {
            return career;
        }
        news.add(new NewsItem(career.season(), SeasonCalendar.WEEKS, "The League has changed its rules for the "
                + next + " season: " + change.get().describe() + "."));
        return career.withExtension(Rulebook.EXTENSION, book.with(change.get()));
    }

    /**
     * @param season the season a change would hold from
     * @return the change the League makes for the season, if it makes one
     */
    static Optional<RuleChange> decide(Rulebook book, int season, RandomGenerator random) {
        if (random.nextDouble() >= CHANCE) {
            return Optional.empty();
        }
        List<Rule> open = Arrays.stream(Rule.values())
                .filter(rule -> book.changes().stream()
                        .noneMatch(c -> c.rule() == rule && c.season() > season - REST))
                .toList();
        if (open.isEmpty()) {
            return Optional.empty();
        }
        int ticket = random.nextInt(open.stream().mapToInt(Rule::weight).sum());
        // The loop always picks one, as the tickets add up to the weights; the last is only for the compiler
        Rule rule = open.getLast();
        for (Rule candidate : open) {
            ticket -= candidate.weight();
            if (ticket < 0) {
                rule = candidate;
                break;
            }
        }
        // The rule as it stands before the change, which is the latest season's before the one it's for
        int value = book.rules(season - 1).get(rule);
        // Within its bounds a rule may go either way; at one of them, only back
        boolean up = value <= rule.fewest() || value < rule.most() && random.nextBoolean();
        return Optional.of(new RuleChange(season, rule, value, up ? value + rule.step() : value - rule.step()));
    }
}
