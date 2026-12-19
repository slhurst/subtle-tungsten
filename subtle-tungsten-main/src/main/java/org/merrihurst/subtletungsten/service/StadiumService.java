package org.merrihurst.subtletungsten.service;


import org.merrihurst.subtletungsten.service.Edits;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.merrihurst.subtletungsten.league.cricket.StadiumDesk;
import org.springframework.stereotype.Component;

import static org.merrihurst.subtletungsten.league.cricket.StadiumDesk.*;

import java.util.UUID;

/**
 * The user's ground: what they can build, what it costs and how long it takes, how they can pay, and what the division
 * above asks of a ground.
 */
@Component
public class StadiumService {

    private final CareerRepository careers;

    public StadiumService(CareerRepository careers) {
        this.careers = careers;
    }

    /**
     * Starts the work, paying as the user says.
     *
     * @throws IllegalArgumentException if it isn't on offer, or the club can't pay or borrow enough
     */
    public void build(UUID clientId, String key, Funding funding) {
        Edits.edit(careers, clientId, career -> StadiumDesk.build(career, key, funding));
    }
}
