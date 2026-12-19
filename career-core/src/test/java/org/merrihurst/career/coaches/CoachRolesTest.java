package org.merrihurst.career.coaches;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.CoachRole;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CoachRolesTest {
    private static final CoachRole MANAGER = new CoachRole("MANAGER", "Team manager", "Racecraft comes on");
    private static final CoachRole ENGINEER = new CoachRole("ENGINEER", "Race engineer", "Pace comes on");
    private static final CoachRole STRATEGIST = new CoachRole("STRATEGIST", "Strategist", "Strategy comes on");

    @Test
    void theHeadCoachComesFirst() {
        assertEquals(List.of(MANAGER, ENGINEER, STRATEGIST),
                new CoachRoles(MANAGER, List.of(ENGINEER, STRATEGIST)).all());
        assertEquals(List.of(MANAGER), new CoachRoles(MANAGER, List.of()).all());
    }

    @Test
    void aRoleIsFoundByItsKey() {
        CoachRoles roles = new CoachRoles(MANAGER, List.of(ENGINEER));
        assertEquals(ENGINEER, roles.named("ENGINEER"));
        assertEquals(MANAGER, roles.named("MANAGER"));
        assertThrows(IllegalArgumentException.class, () -> roles.named("STRATEGIST"));
    }

    @Test
    void aRoleNeedsAKey() {
        assertThrows(IllegalArgumentException.class, () -> new CoachRole(" ", "Team manager", "Racecraft comes on"));
    }

    @Test
    void twoRolesCantShareAKey() {
        CoachRole another = new CoachRole("MANAGER", "Sporting director", "Form comes on");
        assertThrows(IllegalArgumentException.class, () -> new CoachRoles(MANAGER, List.of(another)));
        assertThrows(IllegalArgumentException.class, () -> new CoachRoles(MANAGER, List.of(ENGINEER, ENGINEER)));
    }
}
