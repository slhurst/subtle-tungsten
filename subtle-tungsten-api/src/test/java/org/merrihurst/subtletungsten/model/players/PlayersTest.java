package org.merrihurst.subtletungsten.model.players;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayersTest {

    // Player equality is by name alone, so these compare every component

    @Test
    void aPlayerWithEveryDefaultIsAnAverageAllRounder() {
        Player player = Players.player("X");
        assertEquals("X", player.name());
        assertEquals(new BattingAttributes(50), player.battingAttributes());
        assertEquals(new BowlingAttributes(50), player.bowlingAttributes());
        assertFalse(player.wicketkeeper());
        assertEquals(0, player.form());
        assertEquals(FieldingAttributes.AVERAGE, player.fielding());
    }

    @Test
    void eachChoiceReplacesOneDefault() {
        Player player = Players.named("K").batting(60, BattingHand.LEFT)
                .bowling(70, BowlingArm.LEFT, BowlingStyle.FINGER_SPIN, 50).keeper().form(3).fielding(80, 90).build();
        assertEquals(new BattingAttributes(60, BattingHand.LEFT), player.battingAttributes());
        assertEquals(new BowlingAttributes(70, BowlingArm.LEFT, BowlingStyle.FINGER_SPIN, 50),
                player.bowlingAttributes());
        assertTrue(player.wicketkeeper());
        assertEquals(3, player.form());
        assertEquals(new FieldingAttributes(80, 90), player.fielding());
    }

    @Test
    void ratingsAloneGiveTheAttributesTheirOwnConstructorsWould() {
        Player player = Players.named("R").batting(40).bowling(30, BowlingArm.RIGHT, BowlingStyle.FAST).build();
        assertEquals(new BattingAttributes(40), player.battingAttributes());
        assertEquals(new BowlingAttributes(30, BowlingArm.RIGHT, BowlingStyle.FAST), player.bowlingAttributes());
        assertEquals(new BowlingAttributes(20), Players.named("S").bowling(20).build().bowlingAttributes());
    }

    @Test
    void aSingleTraitChangesOnlyThatTrait() {
        Player player = Players.named("T").batting(60, BattingHand.LEFT).running(40).power(80).shortBall(30)
                .bowling(70, BowlingArm.RIGHT, BowlingStyle.FAST, 90).accuracy(55).movement(65).build();
        assertEquals(new BattingAttributes(60, 60, 60, 60, 60, BattingHand.LEFT, 40, 80, 30), player.battingAttributes());
        assertEquals(new BowlingAttributes(70, BowlingArm.RIGHT, BowlingStyle.FAST, 90, 55, 65),
                player.bowlingAttributes());
    }

    @Test
    void aTraitHoldsWhicheverOrderItsChosenIn() {
        Player before = Players.named("B").accuracy(55).shortBall(30).bowling(70).batting(60).build();
        Player after = Players.named("A").bowling(70).batting(60).accuracy(55).shortBall(30).build();
        assertEquals(after.bowlingAttributes(), before.bowlingAttributes());
        assertEquals(after.battingAttributes(), before.battingAttributes());
        assertEquals(55, before.bowlingAttributes().accuracy());
        assertEquals(30, before.battingAttributes().shortBallAbility());
    }

    @Test
    void numberedPlayersCountFromOne() {
        List<Player> players = Players.numbered("Bowler ", 3, (_, b) -> b.bowling(80));
        assertEquals(List.of("Bowler 1", "Bowler 2", "Bowler 3"), players.stream().map(Player::name).toList());
        assertEquals(new BowlingAttributes(80), players.get(2).bowlingAttributes());
    }

    @Test
    void aNumberedTeamHasElevenAndIsKeptForByItsKeeper() {
        Team team = Teams.numbered("Side", 4, "P");
        assertEquals(11, team.players().size());
        assertEquals("P11", team.players().getLast().name());
        assertNull(team.wicketkeeper());
        assertEquals(4, team.id());
        assertEquals("Side", team.name());
        Team kept = Teams.numbered("Kept", 5, "K", (i, b) -> b.keeper(i >= 2));
        assertEquals("K2", kept.wicketkeeper().name());
    }
}
