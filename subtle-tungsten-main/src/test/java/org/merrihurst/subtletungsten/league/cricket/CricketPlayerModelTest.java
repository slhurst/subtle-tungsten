package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.coaches.Coaching;
import org.merrihurst.subtletungsten.league.squad.PlayerModel;
import org.merrihurst.subtletungsten.league.squad.SquadFixtures;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CricketPlayerModelTest {
    private final PlayerModel model = new CricketPlayerModel();

    @Test
    void aWinterIsDevelopmentsAndDrawsAsItDoes() {
        LeaguePlayer player = SquadFixtures.player(1, 45, 50, BowlingStyle.FAST_MEDIUM, false, 21, false);
        assertEquals(Development.winter(player, 20, 6, 4, true, Coaching.STANDARD, new Random(3)),
                model.winter(player, new PlayerModel.Season(20, 6, 4, true, Coaching.STANDARD), new Random(3)));
    }

    @Test
    void anAcademyYearIsAWinterWithTheUsualCoachingAndNoCaptaincy() {
        LeaguePlayer youngster = SquadFixtures.batter(1, 30);
        assertEquals(Development.winter(youngster, 12, 2, false, new Random(4)),
                model.winter(youngster, PlayerModel.Season.of(12, 2, false), new Random(4)));
    }

    @Test
    void retiringIsDevelopmentsAndDrawsAsItDoes() {
        LeaguePlayer veteran = SquadFixtures.player(1, 60, 10, BowlingStyle.MEDIUM, false, 37, false);
        for (int seed = 0; seed < 20; seed++) {
            assertEquals(Development.retires(veteran, 1, new Random(seed)), model.retires(veteran, 1, new Random(seed)));
        }
    }

    @Test
    void quickBowlersArePastTheirPeakSoonerThanSpinners() {
        LeaguePlayer quick = SquadFixtures.player(1, 20, 70, BowlingStyle.FAST, false, 29, false);
        LeaguePlayer spinner = SquadFixtures.player(2, 20, 70, BowlingStyle.FINGER_SPIN, false, 29, false);
        assertTrue(model.pastPeak(quick));
        assertFalse(model.pastPeak(spinner));
    }

    @Test
    void aFullSeasonIsTheAppearancesARegularMakes() {
        assertEquals(Development.FULL_SEASON, model.fullSeason());
    }
}
