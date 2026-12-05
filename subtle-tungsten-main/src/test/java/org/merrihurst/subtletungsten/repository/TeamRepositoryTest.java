package org.merrihurst.subtletungsten.repository;

import org.jooq.CloseableDSLContext;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TeamRepositoryTest {

    /**
     * The lowest bowling rating of anyone a side would bowl regularly, and so of anyone the squads rate for accuracy and
     * movement.
     */
    private static final int REGULAR_BOWLER = 55;

    /**
     * The lowest batting rating of anyone the squads rate for batting traits.
     */
    private static final int RATED_BATTER = 55;

    private static List<Player> squadPlayers() {
        try (CloseableDSLContext create = DSL.using("jdbc:sqlite::resource:db/static-data.db?open_mode=1")) {
            TeamRepository teams = new TeamRepository(new PlayerRepository(), create);
            return teams.getAllSquads().stream().flatMap(squad -> squad.players().stream()).toList();
        }
    }

    /**
     * The ratings are set by name, which matches nothing if it's misspelt, so this catches a bowler left unrated.
     */
    @Test
    void everyRegularBowlerIsRatedForAccuracyAndMovement() {
        List<Player> regulars = squadPlayers().stream()
                .filter(player -> player.bowlingAttributes().overallRating() >= REGULAR_BOWLER)
                .toList();
        assertFalse(regulars.isEmpty());
        for (Player player : regulars) {
            BowlingAttributes bowling = player.bowlingAttributes();
            assertTrue(bowling.accuracy() != bowling.overallRating() || bowling.movement() != bowling.overallRating(),
                    player.name() + " isn't rated");
        }
    }

    @Test
    void everyRegularBatterHasTraitsOfTheirOwn() {
        for (Player player : squadPlayers()) {
            BattingAttributes batting = player.battingAttributes();
            boolean rated = batting.runningAbility() != batting.overallRating()
                    || batting.powerAbility() != batting.overallRating()
                    || batting.shortBallAbility() != batting.overallRating();
            assertEquals(batting.overallRating() >= RATED_BATTER, rated, player.name());
        }
    }

    @Test
    void partTimersAreAsAccurateAndMoveTheBallAsMuchAsTheirOverallRating() {
        for (Player player : squadPlayers()) {
            BowlingAttributes bowling = player.bowlingAttributes();
            if (bowling.overallRating() < REGULAR_BOWLER) {
                assertEquals(bowling.overallRating(), bowling.accuracy(), player.name());
                assertEquals(bowling.overallRating(), bowling.movement(), player.name());
            }
        }
    }
}
