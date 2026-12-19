package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.board.ManagementState;
import org.merrihurst.subtletungsten.league.board.UserSeason;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Careers whose last season ended as a test wants, without playing seasons until one does.
 */
public final class SeasonEnds {

    /** What a club can have done in a season. */
    public enum Did {
        CHAMPIONS, PROMOTED, RELEGATED, CUP
    }

    private SeasonEnds() {
    }

    /**
     * @param career one in the pre-season after a season its user managed a club in
     * @return the career with that season changed, on the user's CV, to one in which the club did those things and
     * nothing else. A promoted club is in the County Championship now
     */
    public static Career having(Career career, Did... did) {
        Set<Did> done = Set.of(did);
        ManagementState management = career.management();
        List<UserSeason> seasons = new ArrayList<>(management.seasons());
        UserSeason played = seasons.removeLast();
        seasons.add(new UserSeason(played.season(), played.clubId(), played.division(), played.finalPosition(),
                played.clubsInDivision(), played.targetFinish(), done.contains(Did.CHAMPIONS),
                done.contains(Did.PROMOTED), done.contains(Did.RELEGATED), done.contains(Did.CUP)));
        Map<Integer, Division> divisions = new HashMap<>(career.competition().divisions());
        if (done.contains(Did.PROMOTED)) {
            divisions.put(played.clubId(), CountyPyramid.ONE);
        }
        return career.withCompetition(career.competition().withDivisions(divisions))
                .withManagement(new ManagementState(management.season(), management.userManagerId(),
                        management.managers(), management.appointments(), management.targets(),
                        management.vacancies(), management.offers(), management.jobs(), seasons));
    }
}
