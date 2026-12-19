package org.merrihurst.career.coaches;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Coach;
import org.merrihurst.career.model.CoachContract;
import org.merrihurst.career.model.CoachRole;
import org.merrihurst.career.model.Tiers;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.merrihurst.career.coaches.Roles.ATTACK;
import static org.merrihurst.career.coaches.Roles.DEFENCE;
import static org.merrihurst.career.coaches.Roles.HEAD;
import static org.merrihurst.career.coaches.Roles.ROLES;

class CoachingTest {

    private static Coaching coaching(int head, int batting, int bowling) {
        return new Coaching(HEAD, Map.of(HEAD, head, ATTACK, batting, DEFENCE, bowling));
    }

    @Test
    void theUsualCoachesChangeNothing() {
        for (CoachRole role : ROLES.all()) {
            assertEquals(1.0, Coaching.STANDARD.growth(role));
        }
        assertEquals(0.0, Coaching.STANDARD.formLift());
        assertEquals(Coaching.STANDARD, Coaching.of(Map.of(), ROLES, Tiers.THIRD));
        assertEquals(Coaching.STANDARD, Coaching.of(Coaches.NONE, 1, ROLES, Tiers.FIRST));
        assertEquals(Coaching.STANDARD, coaching(0, 0, 0));
    }

    @Test
    void eachCoachSpeedsWhatTheyCoach() {
        Coaching coaching = coaching(10, 20, -10);
        assertEquals(1.06, coaching.growth(HEAD), 1e-9);
        assertEquals(1.12, coaching.growth(ATTACK), 1e-9);
        assertEquals(0.94, coaching.growth(DEFENCE), 1e-9);
        assertEquals(0.3, coaching.formLift(), 1e-9);
    }

    @Test
    void coachingDoesOnlySoMuch() {
        Coaching great = coaching(90, 90, 90);
        assertEquals(1.3, great.growth(ATTACK), 1e-9);
        assertEquals(1.5, great.formLift(), 1e-9);
        Coaching dire = coaching(-90, -90, -90);
        assertEquals(0.7, dire.growth(DEFENCE), 1e-9);
        assertEquals(-1.5, dire.formLift(), 1e-9);
    }

    @Test
    void skillIsJudgedAgainstTheClubsLevel() {
        Coaches coaches = new Coaches(List.of(new Coach(1, "A", 40, HEAD, 60),
                new Coach(2, "B", 40, ATTACK, 50)),
                List.of(new CoachContract(1, 7, 1_000, 2030), new CoachContract(2, 7, 1_000, 2030)));
        assertEquals(coaching(-10, -20, 0), Coaching.of(coaches, 7, ROLES, Tiers.FIRST));
        assertEquals(coaching(28, 18, 0), Coaching.of(coaches, 7, ROLES, Tiers.NORTH));
        assertEquals(Coaching.of(coaches, 7, ROLES, Tiers.SECOND),
                Coaching.of(Map.of(HEAD, 60, ATTACK, 50), ROLES, Tiers.SECOND));
        assertTrue(Coaching.of(coaches, 7, ROLES, Tiers.SECOND).growth(ATTACK) < 1);
    }
}
