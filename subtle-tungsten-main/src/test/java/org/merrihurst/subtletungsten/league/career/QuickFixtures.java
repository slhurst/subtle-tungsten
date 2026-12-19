package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.cricket.CricketFigures;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.FixtureSetup;
import org.merrihurst.subtletungsten.league.cricket.FixtureSide;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.merrihurst.subtletungsten.league.cricket.SideScore;
import org.merrihurst.subtletungsten.league.cricket.FixturePlayer;
import org.merrihurst.subtletungsten.league.event.PlayedFixture;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.PlayerPerformance;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;

/**
 * A stand-in for the cricket, for tests of what a season does to the world (tables, promotion, money, contracts) rather
 * than of how a match is played: a full season of real matches takes minutes, and this takes milliseconds. Results are
 * a function of the setup's seed, so they're as repeatable as the real thing.
 */
final class QuickFixtures implements FixturePlayer {

    @Override
    public PlayedFixture play(FixtureSetup setup) {
        SplittableRandom random = new SplittableRandom(setup.seed());
        boolean fourDay = CricketFormats.FOUR_DAY.equals(setup.fixture().format());
        double roll = random.nextDouble();
        Outcome outcome;
        if (roll < 0.45) {
            outcome = Outcome.HOME_WIN;
        } else if (roll < 0.9 || setup.fixture().isCup()) {
            outcome = Outcome.AWAY_WIN;
        } else {
            outcome = fourDay ? Outcome.DRAW : Outcome.TIE;
        }
        int overs = fourDay ? 360 : 120;
        SideScore home = new SideScore(100 + random.nextInt(200), random.nextInt(11), overs);
        SideScore away = new SideScore(100 + random.nextInt(200), random.nextInt(11), overs);
        List<PlayerPerformance> performances = new ArrayList<>();
        performances.addAll(performances(setup.home(), random));
        performances.addAll(performances(setup.away(), random));
        FixtureResult result = new FixtureResult(setup.fixture().id(), outcome.classify(setup.fixture()), performances,
                outcome.name(), fourDay ? 3 : 1, new ScoreSummary(home, away));
        return new PlayedFixture(result, Set.of());
    }

    private static List<PlayerPerformance> performances(FixtureSide side, SplittableRandom random) {
        List<PlayerPerformance> list = new ArrayList<>();
        for (LeaguePlayer player : side.xi()) {
            int runs = random.nextInt(60);
            int balls = random.nextInt(2) * 6 * random.nextInt(8);
            list.add(new PlayerPerformance(player.id(), side.clubId(), new CricketFigures(1, random.nextInt(2), runs,
                    runs + 5, runs, balls, balls, random.nextInt(3), random.nextInt(3), random.nextInt(2), 0)));
        }
        return list;
    }
}
