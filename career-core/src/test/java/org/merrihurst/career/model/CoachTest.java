package org.merrihurst.career.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CoachTest {

    private static final CoachRole HEAD = new CoachRole("HEAD", "Head coach", "Racecraft comes on");
    private static final CoachRole ENGINEER = new CoachRole("ENGINEER", "Race engineer", "Pace comes on");

    @Test
    void aCoachAgesWithinTheRangeOfSkill() {
        Coach coach = new Coach(1, "Sam Nets", 40, ENGINEER, 98);
        Coach older = coach.aged(103);
        assertEquals(41, older.age());
        assertEquals(Coach.MAX_SKILL, older.skill());
        assertEquals(Coach.MIN_SKILL, older.aged(-5).skill());
        assertEquals(ENGINEER, older.role());
    }

    @Test
    void aSkillOutsideTheRangeIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> new Coach(1, "Sam Nets", 40, HEAD, 0));
        assertThrows(IllegalArgumentException.class, () -> new Coach(1, "Sam Nets", 40, HEAD, 101));
    }

    @Test
    void aRoleIsShownByItsKey() {
        assertEquals("ENGINEER", ENGINEER.toString());
    }
}
