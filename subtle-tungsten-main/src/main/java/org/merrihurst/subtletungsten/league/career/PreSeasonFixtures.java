package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.world.ClubDirectory;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.Fixture;

import java.util.List;

/**
 * The season's fixture list.
 */
final class PreSeasonFixtures implements PreSeasonStep {

    private final ClubDirectory repository;

    PreSeasonFixtures(ClubDirectory repository) {
        this.repository = repository;
    }

    @Override
    public Career apply(Career career, List<NewsItem> news) {
        int season = career.season();
        Competition competition = career.competition();
        List<Fixture> fixtures = career.sport().structure().schedule(Category.MEN, season,
                competition.members(career.sport().pyramid()), new Clubs(repository, career).rivalries(),
                competition.carried(), List.of(), competition.nextFixtureId(),
                Streams.of(career.seed(), Purpose.SCHEDULE, season, 0));
        return career.withCompetition(competition.withFixtures(fixtures)
                .withNextFixtureId(competition.nextFixtureId() + fixtures.size()));
    }
}
