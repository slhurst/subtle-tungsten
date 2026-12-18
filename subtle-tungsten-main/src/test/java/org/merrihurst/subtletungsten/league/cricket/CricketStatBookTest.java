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
}
