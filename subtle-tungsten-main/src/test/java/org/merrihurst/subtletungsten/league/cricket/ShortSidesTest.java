package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.event.PlayedFixture;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.versus.Outcome;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Matches in which Kent have fewer than eleven, for want of players who are fit and free.
 */
class ShortSidesTest {

    private final FixtureSimulator simulator = new FixtureSimulator(new RainForecast());

    /**
     * Kent without batters from the middle of the order, so that they still have a keeper and their bowlers.
     */
    private static FixtureSetup setup(long id, CompetitionFormat format, int kent) {
        FixtureSetup full = LeagueFixtures.setup(id, format, PitchType.BALANCED, 0);
        List<LeaguePlayer> xi = full.home().xi();
        List<LeaguePlayer> left = IntStream.range(0, xi.size()).filter(i -> i < 2 || i >= 2 + xi.size() - kent)
                .mapToObj(xi::get).toList();
        return FixtureSetup.of(full.fixture(), new FixtureSide(LeagueFixtures.KENT, "Kent", left, null), full.away(),
                PitchType.BALANCED, full.seed());
    }

    @Test
    void aSideOfEightIsAllOutForSevenAndOnlyItsEightPlay() {
        boolean bowledOut = false;
        for (CompetitionFormat format : CricketFormats.ALL) {
            for (int id = 1; id <= 6; id++) {
                PlayedFixture played = simulator.play(setup(id, format, 8));
                assertEquals(19, played.result().performances().size());
                for (InningsScore innings : ScoreSummary.of(played.result()).innings()) {
                    int most = innings.clubId() == LeagueFixtures.KENT ? 7 : 10;
                    assertTrue(innings.wickets() <= most, innings.toString());
                    assertEquals(innings.wickets() == most, innings.allOut());
                    bowledOut |= innings.clubId() == LeagueFixtures.KENT && innings.allOut();
                }
            }
        }
        assertTrue(bowledOut);
    }

    @Test
    void aShortSideLosesFarMoreOften() {
        int full = 0;
        int eight = 0;
        for (int id = 1; id <= 60; id++) {
            full += wins(setup(id, CricketFormats.T20, 11));
            eight += wins(setup(id, CricketFormats.T20, 8));
        }
        assertTrue(eight < full - 5, "eight won " + eight + " and eleven " + full);
    }

    @Test
    void theOtherSideScoresMoreAgainstFewerFielders() {
        int full = 0;
        int eight = 0;
        for (int id = 1; id <= 60; id++) {
            full += against(setup(id, CricketFormats.T20, 11));
            eight += against(setup(id, CricketFormats.T20, 8));
        }
        assertTrue(eight > full, "against eight " + eight + " and against eleven " + full);
    }

    /**
     * @return Essex's runs in proportion to the balls they faced, so that a short chase doesn't count for less
     */
    private int against(FixtureSetup setup) {
        InningsScore essex = ScoreSummary.of(simulator.play(setup).result()).innings().stream()
                .filter(i -> i.clubId() == LeagueFixtures.ESSEX).findFirst().orElse(null);
        return essex == null ? 0 : essex.runs() * 120 / Math.max(1, essex.balls());
    }

    private int wins(FixtureSetup setup) {
        return Outcome.of(setup.fixture(), simulator.play(setup).result()) == Outcome.HOME_WIN ? 1 : 0;
    }
}
