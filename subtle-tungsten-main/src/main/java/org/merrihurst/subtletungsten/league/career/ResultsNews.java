package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

/**
 * Tells the user how their club's matches went.
 */
final class ResultsNews implements WeeklyStep {

    @Override
    public Career apply(Career career, Week week) {
        Clubs clubs = week.clubs();
        List<NewsItem> news = week.news();
        Map<Long, FixtureResult> results = week.results();
        List<Fixture> fixtures = week.fixtures();
        OptionalInt user = career.userClub();
        if (user.isEmpty()) {
            return career;
        }
        for (Fixture fixture : fixtures) {
            if (fixture.involves(user.getAsInt())) {
                FixtureResult result = results.get(fixture.id());
                news.add(new NewsItem(career.season(), career.week(), clubs.describe(fixture) + ": "
                        + result.summary()));
            }
        }
        return career;
    }
}
