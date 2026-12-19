package org.merrihurst.subtletungsten.service;



import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.merrihurst.subtletungsten.league.commerce.CoachDesk;
import org.springframework.stereotype.Component;

import static org.merrihurst.subtletungsten.league.commerce.CoachDesk.*;

import java.util.UUID;

/**
 * The user's coaches, and the free ones they could hire instead.
 */
@Component
public class CoachService {

    private final CareerRepository careers;

    public CoachService(CareerRepository careers) {
        this.careers = careers;
    }

    /**
     * Hires a free coach in place of the user's in that role, who's paid their severance.
     *
     * @throws IllegalArgumentException if they won't come, the club can't pay, or the staff would cost more than the
     *                                  board allows
     */
    public void hire(UUID clientId, int coachId, long wage, int seasons) {
        Edits.edit(careers, clientId, career -> CoachDesk.hire(career, coachId, wage, seasons));
    }
}
