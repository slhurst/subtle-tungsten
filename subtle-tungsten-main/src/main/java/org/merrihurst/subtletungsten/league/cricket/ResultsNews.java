package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.WeeklyStep;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.WomensSeason;
import org.merrihurst.subtletungsten.league.career.NewsItem;
import org.merrihurst.subtletungsten.league.cricket.Press;
import org.merrihurst.subtletungsten.league.cricket.SeasonDays;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.OptionalInt;

/**
 * Tells the user how their club's matches went, and what the press made of them ({@link Press}).
 */
public final class ResultsNews implements WeeklyStep {

    @Override
    public Career apply(Career career, Week week) {
        OptionalInt user = career.userClub();
        if (user.isEmpty()) {
            return career;
        }
        // A women's side plays in a competition of its own, which the week's fixtures and results aren't of
        Career seen = WomensSeason.forUser(career);
        Clubs clubs = new Clubs(week.clubs().repository(), seen);
        Map<Long, FixtureResult> results = new HashMap<>();
        seen.competition().results().forEach(r -> results.put(r.fixtureId(), r));
        seen.competition().fixtures().stream()
                .filter(f -> f.week() == week.week() && f.involves(user.getAsInt()) && results.containsKey(f.id()))
                .sorted(Comparator.comparingInt((Fixture f) -> SeasonDays.start(f)).thenComparingLong(Fixture::id))
                .forEach(fixture -> {
                    FixtureResult result = results.get(fixture.id());
                    String reaction = Press.reaction(seen, clubs, fixture, result, user.getAsInt());
                    week.news().add(new NewsItem(career.season(), career.week(), clubs.describe(fixture) + ": "
                            + withReaction(result.summary(), reaction)));
                });
        return career;
    }

    private static String withReaction(String summary, String reaction) {
        if (reaction.isEmpty()) {
            return summary;
        }
        return summary + (summary.endsWith(".") ? " " : ". ") + reaction;
    }
}
