package org.merrihurst.career.coaches;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Coach;
import org.merrihurst.career.model.CoachContract;
import org.merrihurst.career.model.CoachRole;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.merrihurst.subtletungsten.league.cricket.CricketCoaches.BATTING;
import static org.merrihurst.subtletungsten.league.cricket.CricketCoaches.BOWLING;
import static org.merrihurst.subtletungsten.league.cricket.CricketCoaches.HEAD;
import static org.merrihurst.subtletungsten.league.cricket.CricketCoaches.ROLES;

class CoachingTest {

    private static Coaching coaching(int head, int batting, int bowling) {
        return new Coaching(HEAD, Map.of(HEAD, head, BATTING, batting, BOWLING, bowling));
    }

    @Test
    void theUsualCoachesChangeNothing() {
        for (CoachRole role : ROLES.all()) {
            assertEquals(1.0, Coaching.STANDARD.growth(role));
        }
        assertEquals(0.0, Coaching.STANDARD.formLift());
        assertEquals(Coaching.STANDARD, Coaching.of(Map.of(), ROLES, CountyPyramid.THREE));
        assertEquals(Coaching.STANDARD, Coaching.of(Coaches.NONE, 1, ROLES, CountyPyramid.ONE));
        assertEquals(Coaching.STANDARD, coaching(0, 0, 0));
    }

    @Test
    void eachCoachSpeedsWhatTheyCoach() {
        Coaching coaching = coaching(10, 20, -10);
        assertEquals(1.06, coaching.growth(HEAD), 1e-9);
        assertEquals(1.12, coaching.growth(BATTING), 1e-9);
        assertEquals(0.94, coaching.growth(BOWLING), 1e-9);
        assertEquals(0.3, coaching.formLift(), 1e-9);
    }

    @Test
    void coachingDoesOnlySoMuch() {
        Coaching great = coaching(90, 90, 90);
        assertEquals(1.3, great.growth(BATTING), 1e-9);
        assertEquals(1.5, great.formLift(), 1e-9);
        Coaching dire = coaching(-90, -90, -90);
        assertEquals(0.7, dire.growth(BOWLING), 1e-9);
        assertEquals(-1.5, dire.formLift(), 1e-9);
    }

    @Test
    void skillIsJudgedAgainstTheClubsLevel() {
        Coaches coaches = new Coaches(List.of(new Coach(1, "A", 40, HEAD, 60),
                new Coach(2, "B", 40, BATTING, 50)),
                List.of(new CoachContract(1, 7, 1_000, 2030), new CoachContract(2, 7, 1_000, 2030)));
        assertEquals(coaching(-10, -20, 0), Coaching.of(coaches, 7, ROLES, CountyPyramid.ONE));
        assertEquals(coaching(28, 18, 0), Coaching.of(coaches, 7, ROLES, CountyPyramid.NATIONAL_NORTH));
        assertEquals(Coaching.of(coaches, 7, ROLES, CountyPyramid.TWO),
                Coaching.of(Map.of(HEAD, 60, BATTING, 50), ROLES, CountyPyramid.TWO));
        assertTrue(Coaching.of(coaches, 7, ROLES, CountyPyramid.TWO).growth(BATTING) < 1);
    }
}
