package org.merrihurst.career.coaches;

import java.util.List;

import org.merrihurst.career.model.CoachRole;

/**
 * Three coaches' roles belonging to no sport, for the tests of the rules over coaches: a head coach, who keeps form
 * up, and two who each bring on a part of a player's game.
 */
final class Roles {

    static final CoachRole HEAD = new CoachRole("HEAD", "Head coach", "Fitness comes on");
    static final CoachRole ATTACK = new CoachRole("ATTACK", "Attack coach", "Attack comes on");
    static final CoachRole DEFENCE = new CoachRole("DEFENCE", "Defence coach", "Defence comes on");
    static final CoachRoles ROLES = new CoachRoles(HEAD, List.of(ATTACK, DEFENCE));

    private Roles() {
    }
}
