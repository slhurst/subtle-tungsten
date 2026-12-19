package org.merrihurst.subtletungsten.league.squad;

import org.merrihurst.subtletungsten.league.cricket.CricketLine;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TemperamentTest {

    private static LeaguePlayer aged(int id, int age) {
        Player player = Players.player("Player " + id);
        return new LeaguePlayer(id, new Cricketer(player), age, "English", false, 60);
    }

    @Test
    void aPlayersTemperamentIsTheSameEveryTime() {
        assertEquals(Temperament.susceptibility(aged(7, 25)), Temperament.susceptibility(aged(7, 25)));
    }

    @Test
    void experienceSteadiesAPlayer() {
        for (int id = 1; id < 50; id++) {
            assertTrue(Temperament.susceptibility(aged(id, 19)) > Temperament.susceptibility(aged(id, 35)));
            double susceptibility = Temperament.susceptibility(aged(id, 27));
            assertTrue(susceptibility >= 0 && susceptibility <= 1);
        }
    }

    @Test
    void longServiceMakesADerbyMeanMore() {
        assertEquals(Temperament.NEWCOMER, Temperament.loyalty(0));
        assertTrue(Temperament.loyalty(2) > Temperament.loyalty(1));
        assertEquals(1, Temperament.loyalty(5));
        assertEquals(1, Temperament.loyalty(12));
    }

    @Test
    void onlyARivalryWeighsOnAnyone() {
        assertEquals(0, Temperament.nerves(0, 1, 1));
        assertEquals(Temperament.MOST_NERVES, Temperament.nerves(10, 1, 1), 1e-12);
        assertEquals(Temperament.MOST_NERVES / 4, Temperament.nerves(5, 0.5, 1), 1e-12);
    }

    @Test
    void seasonsAtAClubAreCountedOnce() {
        CareerLine line = new CricketLine(1, 1, 0, 10, 12, 0, 0, 0, 0, 0, 0, 0);
        CareerRecord record = new CareerRecord(List.of(
                new CareerRecord.Entry(2027, 5, CountyPyramid.TWO, CricketFormats.T20, line),
                new CareerRecord.Entry(2027, 5, CountyPyramid.TWO, CricketFormats.FOUR_DAY, line),
                new CareerRecord.Entry(2028, 5, CountyPyramid.TWO, CricketFormats.T20, line),
                new CareerRecord.Entry(2029, 6, CountyPyramid.ONE, CricketFormats.T20, line),
                new CareerRecord.Entry(0, 5, CountyPyramid.TWO, CricketFormats.T20, line)));
        assertEquals(2, Temperament.seasonsAt(record, 5));
        assertEquals(1, Temperament.seasonsAt(record, 6));
        assertEquals(0, Temperament.seasonsAt(CareerRecord.NONE, 5));
    }

    @Test
    void aPlayerOfTheClubsOwnFeelsItsDerbiesMore() {
        assertEquals(Temperament.loyalty(0), Temperament.loyalty(0, false));
        assertEquals(Temperament.loyalty(2), Temperament.loyalty(0, true), 1e-9);
        assertEquals(1, Temperament.loyalty(5, true));
    }
}
