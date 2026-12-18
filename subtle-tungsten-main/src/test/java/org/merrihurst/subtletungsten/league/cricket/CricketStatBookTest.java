package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.sport.StatBook.Rated;
import org.merrihurst.subtletungsten.league.squad.SquadFixtures;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CricketStatBookTest {

    @Test
    void aCricketerIsRatedForBattingThenBowling() {
        assertEquals(List.of("BATTING", "BOWLING"),
                CricketStatBook.INSTANCE.ratings().stream().map(r -> r.key()).toList());
        LeaguePlayer player = SquadFixtures.player(1, 45, 50, BowlingStyle.FAST_MEDIUM, false, 21, false);
        Player cricketer = Cricketer.player(player);
        assertEquals(List.of(new Rated(CricketStatBook.BATTING, cricketer.battingAttributes().overallRating()),
                        new Rated(CricketStatBook.BOWLING, cricketer.bowlingAttributes().overallRating())),
                CricketStatBook.INSTANCE.rate(player));
    }

    @Test
    void aWicketkeeperIsSaidToBeOneAndTheirKeepingCounts() {
        LeaguePlayer keeper = SquadFixtures.player(2, 50, 10, BowlingStyle.MEDIUM, true, 26, false);
        Player cricketer = Cricketer.player(keeper);
        assertEquals("wicketkeeper", CricketStatBook.INSTANCE.speciality(keeper));
        assertEquals(List.of("batting " + cricketer.battingAttributes().overallRating(),
                        "bowling " + cricketer.bowlingAttributes().overallRating(),
                        cricketer.bowlingAttributes().bowlingType(), "keeping " + cricketer.fielding().keeping()),
                CricketStatBook.INSTANCE.summary(keeper));
    }

    @Test
    void anyoneElseHasNoSpecialityAndTheirKeepingGoesUnsaid() {
        LeaguePlayer bowler = SquadFixtures.player(3, 20, 60, BowlingStyle.FAST_MEDIUM, false, 24, false);
        assertEquals(null, CricketStatBook.INSTANCE.speciality(bowler));
        assertEquals(3, CricketStatBook.INSTANCE.summary(bowler).size());
    }
}
