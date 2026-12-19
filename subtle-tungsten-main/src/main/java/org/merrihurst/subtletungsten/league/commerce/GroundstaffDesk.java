package org.merrihurst.subtletungsten.league.commerce;

import org.merrihurst.subtletungsten.league.career.UserEdit;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Groundspeople;
import org.merrihurst.subtletungsten.league.groundspeople.GroundspersonMarket;
import org.merrihurst.subtletungsten.league.groundspeople.Groundstaff;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Groundsperson;
import org.merrihurst.subtletungsten.model.league.GroundspersonContract;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The user's head groundsperson, and the free ones they could hire instead.
 *
 * <p>These are the rules; the app's {@code GroundstaffService} makes them under the career's lock.
 */
public final class GroundstaffDesk {

    private GroundstaffDesk() {
    }

    /**
     * A free groundsperson, and the least they'd work for at the user's club.
     */
    public record Candidate(Groundsperson person, long demand) {
    }

    /**
     * @param current   the club's groundsperson and their contract, if it has one
     * @param severance what letting the current one go would cost this week
     * @param pool      the free ones, the most skilled first
     * @param standing  what the club asks for in each format; a format not listed takes the pitch as it comes
     */
    public record Report(Optional<Groundsperson> current, Optional<GroundspersonContract> contract, long severance,
                         List<Candidate> pool, boolean embargoed, Map<CompetitionFormat, PitchType> standing) {
    }

    public static Report report(Career career) {
        int club = UserEdit.club(career);
        Groundstaff staff = career.extension(Groundstaff.EXTENSION);
        Division division = career.competition().divisions().get(club);
        return new Report(staff.employedBy(club), staff.contract(club), Groundspeople.severance(career, club),
                staff.pool().stream().map(p -> new Candidate(p, GroundspersonMarket.demand(p, division))).toList(),
                career.money().finances().get(ClubIds.clubOf(club)).embargoed(),
                staff.requests().standing().getOrDefault(club, Map.of()));
    }
}
