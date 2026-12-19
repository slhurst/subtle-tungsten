package org.merrihurst.subtletungsten.service;


import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.merrihurst.subtletungsten.league.commerce.SponsorDesk;
import org.springframework.stereotype.Component;

import static org.merrihurst.subtletungsten.league.commerce.SponsorDesk.*;

import java.util.UUID;

/**
 * The user's club's sponsors: accepting, declining and haggling over the offers that come in.
 */
@Component
public class SponsorService {

    private final CareerRepository careers;

    public SponsorService(CareerRepository careers) {
        this.careers = careers;
    }

    public void accept(UUID clientId, String key) {
        Edits.edit(careers, clientId, career -> SponsorDesk.accept(career, key));
    }

    /**
     * Turns down every offer for the offer's slot, which stays vacant for the season.
     */
    public void decline(UUID clientId, String key) {
        Edits.edit(careers, clientId, career -> SponsorDesk.decline(career, key));
    }

    /**
     * Asks for a better fee, which a sponsor may give, refuse or take its offer away over. It can be tried once for an
     * offer, and what comes of it is the same however often the page is asked.
     */
    public Outcome negotiate(UUID clientId, String key) {
        return Edits.read(careers, clientId, career -> SponsorDesk.negotiate(career, key));
    }
}
