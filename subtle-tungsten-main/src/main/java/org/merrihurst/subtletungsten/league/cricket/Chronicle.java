package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerHooks;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.NewsItem;
import org.merrihurst.subtletungsten.league.cricket.records.Achievements;
import org.merrihurst.subtletungsten.league.cricket.records.Records;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.List;
import java.util.Map;

/**
 * Cricket's record keeping at the points of a career's year: the record book, the matchups and the manager's feats
 * take in each day's results, the week's broken records and the season's achievements make the news, and the record
 * book remembers last season's marks into the next. It's what the engine did itself before a sport's features had
 * hooks, at the same points and in the same order.
 */
final class Chronicle implements CareerHooks {

    static final Chronicle INSTANCE = new Chronicle();

    private Chronicle() {
    }

    @Override
    public Career afterFixtures(Career career, List<Fixture> fixtures, Map<Long, FixtureResult> results) {
        return Records.after(career, fixtures, results);
    }

    @Override
    public List<NewsItem> weekNews(Career start, Career career, Clubs clubs) {
        return Records.news(start, career, clubs);
    }

    @Override
    public List<NewsItem> verdictNews(Career start, Career career, int season, int week) {
        return Records.achievementNews(Achievements.fromSeasons(start.management().seasons()),
                Achievements.fromSeasons(career.management().seasons()), season, week);
    }

    @Override
    public Career newSeason(Career ended, Career career) {
        return Records.remembering(ended, career);
    }
}
