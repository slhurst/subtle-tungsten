package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Players;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RoleTest {

    private static Role of(int batting, int bowling, BowlingStyle style) {
        return Role.of(Players.named("Player").batting(batting).bowling(bowling, BowlingArm.RIGHT, style).build());
    }

    @Test
    void allRoundersAreToldApartByWhichRatingIsStronger() {
        assertEquals(Role.TRUE_ALL_ROUNDER, of(60, 56, BowlingStyle.FAST));
        assertEquals(Role.TRUE_ALL_ROUNDER, of(56, 60, BowlingStyle.FINGER_SPIN));
        assertEquals(Role.BATTING_ALL_ROUNDER, of(60, 45, BowlingStyle.FAST));
        assertEquals(Role.BOWLING_ALL_ROUNDER, of(45, 60, BowlingStyle.WRIST_SPIN));
    }

    @Test
    void specialistsAreNotAllRounders() {
        assertEquals(Role.BATTER, of(60, 30, BowlingStyle.MEDIUM));
        assertEquals(Role.PACE, of(30, 60, BowlingStyle.FAST_MEDIUM));
        assertEquals(Role.SPIN, of(30, 60, BowlingStyle.FINGER_SPIN));
        assertEquals(Role.KEEPER, Role.of(Players.named("Keeper").batting(60).bowling(60).keeper().build()));
    }

    @Test
    void aClubShopsForAnAllRounderAsTheNearerSpecialist() {
        assertEquals(SquadNeed.PACE, SquadNeed.of(Players.named("Player").batting(60)
                .bowling(56, BowlingArm.RIGHT, BowlingStyle.FAST).build()));
        assertEquals(SquadNeed.BATTER, SquadNeed.of(Players.named("Player").batting(60).bowling(45).build()));
    }
}
