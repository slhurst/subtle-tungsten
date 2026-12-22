package org.merrihurst.subtletungsten.league.cricket.rules;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.Career;
import org.merrihurst.career.NewsItem;
import org.merrihurst.career.Worlds;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RuleMakingTest {

    /** A century of winters' decisions, each made on the rulebook the ones before it left. */
    private static Rulebook century(long seed) {
        Random random = new Random(seed);
        Rulebook book = Rulebook.EMPTY;
        for (int season = 2028; season < 2128; season++) {
            Optional<RuleChange> change = RuleMaking.decide(book, season, random);
            if (change.isPresent()) {
                book = book.with(change.get());
            }
        }
        return book;
    }

    @Test
    void aboutOneWinterInThreeChangesARule() {
        int changes = century(1).changes().size() + century(2).changes().size();
        assertTrue(changes > 45 && changes < 95, changes + " changes in two centuries");
    }

    @Test
    void aRuleJustChangedIsLeftAloneForAFewWinters() {
        List<RuleChange> changes = century(3).changes();
        for (int i = 0; i < changes.size(); i++) {
            for (int j = i + 1; j < changes.size(); j++) {
                if (changes.get(i).rule() == changes.get(j).rule()) {
                    assertTrue(changes.get(j).season() - changes.get(i).season() >= RuleMaking.REST,
                            changes.get(i) + " then " + changes.get(j));
                }
            }
        }
    }

    @Test
    void eachChangeIsOneStepFromTheRuleAsItStoodAndWithinItsBounds() {
        Rulebook book = century(4);
        for (RuleChange change : book.changes()) {
            assertEquals(book.rules(change.season() - 1).get(change.rule()), change.from());
            assertEquals(change.rule().step(), Math.abs(change.to() - change.from()));
            assertTrue(change.to() >= change.rule().fewest() && change.to() <= change.rule().most(), change::toString);
        }
        assertTrue(book.changes().stream().map(RuleChange::rule).distinct().count() > 3,
                "a century sees most rules changed");
    }

    @Test
    void theWinterAnnouncesAChangeForTheNextSeasonAndLeavesThisOnesRules() {
        Career founded = Worlds.founded();
        for (int season = founded.season(); season < founded.season() + 30; season++) {
            Career career = founded.at(season, 0);
            List<NewsItem> news = new ArrayList<>();
            Career after = RuleMaking.INSTANCE.winter(career, news);
            if (after == career) {
                assertEquals(List.of(), news);
                continue;
            }
            RuleChange change = after.extension(Rulebook.EXTENSION).changes().getFirst();
            assertEquals(season + 1, change.season());
            assertEquals(SeasonRules.STANDARD, SeasonRules.of(after));
            assertEquals(change.to(), SeasonRules.of(after.at(season + 1, 0)).get(change.rule()));
            assertEquals(1, news.size());
            assertTrue(news.getFirst().text().startsWith("The League has changed its rules for the " + (season + 1)
                    + " season: "), news.getFirst().text());
            // Decided from the career and the season alone, so it's the same each time it's worked out
            assertEquals(after, RuleMaking.INSTANCE.winter(career, new ArrayList<>()));
            return;
        }
        throw new AssertionError("Thirty winters and no change");
    }

    @Test
    void aSeasonWhoseRulesAreAllRestingKeepsThem() {
        Rulebook book = Rulebook.EMPTY;
        for (Rule rule : Rule.values()) {
            book = book.with(new RuleChange(2030, rule, rule.standard(),
                    rule.standard() == rule.most() ? rule.standard() - rule.step() : rule.standard() + rule.step()));
        }
        Random random = new Random(5);
        for (int i = 0; i < 50; i++) {
            assertEquals(Optional.empty(), RuleMaking.decide(book, 2031, random));
        }
    }

    @Test
    void theHookIsCricketsOwn() {
        assertSame(RuleMaking.INSTANCE, org.merrihurst.subtletungsten.league.cricket.CricketSport.SPORT.hooks()
                .stream().filter(RuleMaking.class::isInstance).findFirst().orElseThrow());
    }
}
