package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.finance.BuildingPlan;
import org.merrihurst.subtletungsten.league.finance.SponsorOffer;
import org.merrihurst.subtletungsten.league.finance.SponsorSlot;
import org.merrihurst.subtletungsten.league.finance.TicketPrices;
import org.merrihurst.subtletungsten.league.squad.Candidate;
import org.merrihurst.subtletungsten.league.squad.Selection;
import org.merrihurst.subtletungsten.model.league.Fixture;

import java.util.List;
import java.util.Optional;

/**
 * The choices of a club whose women's side the user manages: the club's business is the user's, as there's one set of
 * it, but its men's side is the computer's to pick ({@code docs/womens-cricket.md}, "The career").
 */
record BusinessChoices(ClubChoices user, ClubChoices computer) implements ClubChoices {

    @Override
    public Optional<SponsorOffer> sponsor(Career career, int clubId, SponsorSlot slot, List<SponsorOffer> offers) {
        return user.sponsor(career, clubId, slot, offers);
    }

    @Override
    public Optional<BuildingPlan> building(Career career, int clubId) {
        return user.building(career, clubId);
    }

    @Override
    public TicketPrices ticketPrices(Career career, int clubId) {
        return user.ticketPrices(career, clubId);
    }

    @Override
    public Selection selection(Career career, int clubId, Fixture fixture, List<Candidate> roster) {
        return computer.selection(career, clubId, fixture, roster);
    }
}
