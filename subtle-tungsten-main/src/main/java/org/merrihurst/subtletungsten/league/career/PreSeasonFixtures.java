package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.versus.SeasonScheduler;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.List;

/**
 * The season's fixture list.
 */
final class PreSeasonFixtures implements PreSeasonStep {

    private final ClubRepository repository;
    private final SeasonScheduler scheduler = new SeasonScheduler();

    PreSeasonFixtures(ClubRepository repository) {
        this.repository = repository;
    }

    @Override
    public Career apply(Career career, List<NewsItem> news) {
        int season = career.season();
        Competition competition = career.competition();
        List<Fixture> fixtures = scheduler.schedule(season, competition.members(career.sport().pyramid()),
                new Clubs(repository, career).rivalries(),
                competition.lastFourDay(), competition.nextFixtureId(),
                Streams.of(career.seed(), Purpose.SCHEDULE, season, 0));
        return career.withCompetition(competition.withFixtures(fixtures)
                .withNextFixtureId(competition.nextFixtureId() + fixtures.size()));
    }
}
