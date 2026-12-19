package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.coaches.CoachRoles;
import org.merrihurst.career.model.CoachRole;

import java.util.List;

/**
 * Cricket's coaches: a head coach, who runs the fielding and keeping and the side's form, and a batting and a bowling
 * coach. {@link Development} asks how much each brings a player on.
 */
public final class CricketCoaches {

    public static final CoachRole HEAD = new CoachRole("HEAD", "Head coach", "Fielding and keeping come on");
    public static final CoachRole BATTING = new CoachRole("BATTING", "Batting coach", "Batting comes on");
    public static final CoachRole BOWLING = new CoachRole("BOWLING", "Bowling coach", "Bowling comes on");

    /** In the order their coaches have always been drawn. */
    public static final CoachRoles ROLES = new CoachRoles(HEAD, List.of(BATTING, BOWLING));

    private CricketCoaches() {
    }
}
