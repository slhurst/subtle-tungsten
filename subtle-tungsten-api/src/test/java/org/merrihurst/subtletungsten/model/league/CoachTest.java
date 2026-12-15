package org.merrihurst.subtletungsten.model.league;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CoachTest {

    @Test
    void aCoachAgesWithinTheRangeOfSkill() {
        Coach coach = new Coach(1, "Sam Nets", 40, CoachRole.BATTING, 98);
        Coach older = coach.aged(103);
        assertEquals(41, older.age());
        assertEquals(Coach.MAX_SKILL, older.skill());
        assertEquals(Coach.MIN_SKILL, older.aged(-5).skill());
        assertEquals(CoachRole.BATTING, older.role());
    }

    @Test
    void aSkillOutsideTheRangeIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> new Coach(1, "Sam Nets", 40, CoachRole.HEAD, 0));
        assertThrows(IllegalArgumentException.class, () -> new Coach(1, "Sam Nets", 40, CoachRole.HEAD, 101));
    }

    @Test
    void eachRoleHasALabel() {
        assertEquals("Head coach", CoachRole.HEAD.label());
        assertEquals("Bowling coach", CoachRole.BOWLING.label());
    }
}
