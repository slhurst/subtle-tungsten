package org.merrihurst.subtletungsten.service;

import org.merrihurst.subtletungsten.league.career.UserEdit;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.cricket.Groundspeople;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.groundspeople.Groundstaff;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.springframework.stereotype.Component;

import static org.merrihurst.subtletungsten.league.cricket.GroundstaffDesk.*;

import java.util.Map;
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
     * Sets the user's standing requests, one for each format, {@code null} taking the pitch as it comes.
     */
    public void askStanding(UUID clientId, Map<CompetitionFormat, PitchType> requests) {
        Edits.edit(careers, clientId, career -> {
            Career asked = career;
            for (CompetitionFormat format : CricketFormats.ALL) {
                asked = Groundspeople.askStanding(asked, UserEdit.club(asked), format, requests.get(format));
            }
            Groundstaff staff = asked.extension(Groundstaff.EXTENSION);
            return staff.equals(career.extension(Groundstaff.EXTENSION)) ? career : asked;
        });
    }

    /**
     * Asks for a pitch at one of the user's home fixtures, {@code null} going back to the standing request.
     */
    public void askFor(UUID clientId, long fixtureId, PitchType type) {
        Edits.edit(careers, clientId, career -> Groundspeople.askFor(career, UserEdit.club(career), fixtureId, type));
    }

    /**
     * Hires a free groundsperson in place of the user's, who's paid their severance.
     *
     * @throws IllegalArgumentException if they won't come or the club can't pay
     */
    public void hire(UUID clientId, int groundspersonId, long wage, int seasons) {
        Edits.edit(careers, clientId, career -> Groundspeople.hire(career, UserEdit.club(career), groundspersonId, wage,
                seasons));
    }
}
