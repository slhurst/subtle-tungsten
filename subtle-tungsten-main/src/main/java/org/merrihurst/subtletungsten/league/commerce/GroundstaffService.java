package org.merrihurst.subtletungsten.league.commerce;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Groundspeople;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.groundspeople.GroundspersonMarket;
import org.merrihurst.subtletungsten.league.groundspeople.Groundstaff;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Groundsperson;
import org.merrihurst.subtletungsten.model.league.GroundspersonContract;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The user's head groundsperson, and the free ones they could hire instead.
 */
@Component
public class GroundstaffService {

    private final CareerRepository careers;

    public GroundstaffService(CareerRepository careers) {
        this.careers = careers;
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
        int club = Edits.club(career);
        Groundstaff staff = career.extension(Groundstaff.EXTENSION);
        Division division = career.competition().divisions().get(club);
        return new Report(staff.employedBy(club), staff.contract(club), Groundspeople.severance(career, club),
                staff.pool().stream().map(p -> new Candidate(p, GroundspersonMarket.demand(p, division))).toList(),
                career.money().finances().get(ClubIds.clubOf(club)).embargoed(),
                staff.requests().standing().getOrDefault(club, Map.of()));
    }

    /**
     * Sets the user's standing requests, one for each format, {@code null} taking the pitch as it comes.
     */
    public void askStanding(UUID clientId, Map<CompetitionFormat, PitchType> requests) {
        Edits.edit(careers, clientId, career -> {
            Career asked = career;
            for (CompetitionFormat format : CricketFormats.ALL) {
                asked = Groundspeople.askStanding(asked, Edits.club(asked), format, requests.get(format));
            }
            Groundstaff staff = asked.extension(Groundstaff.EXTENSION);
            return staff.equals(career.extension(Groundstaff.EXTENSION)) ? career : asked;
        });
    }

    /**
     * Asks for a pitch at one of the user's home fixtures, {@code null} going back to the standing request.
     */
    public void askFor(UUID clientId, long fixtureId, PitchType type) {
        Edits.edit(careers, clientId, career -> Groundspeople.askFor(career, Edits.club(career), fixtureId, type));
    }

    /**
     * Hires a free groundsperson in place of the user's, who's paid their severance.
     *
     * @throws IllegalArgumentException if they won't come or the club can't pay
     */
    public void hire(UUID clientId, int groundspersonId, long wage, int seasons) {
        Edits.edit(careers, clientId, career -> Groundspeople.hire(career, Edits.club(career), groundspersonId, wage,
                seasons));
    }
}
