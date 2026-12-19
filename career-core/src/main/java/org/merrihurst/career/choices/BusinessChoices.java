package org.merrihurst.career.choices;

import org.merrihurst.career.Career;
import org.merrihurst.career.finance.BuildingPlan;
import org.merrihurst.career.finance.SponsorOffer;
import org.merrihurst.career.finance.SponsorSlot;
import org.merrihurst.career.finance.TicketPrices;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.squad.Candidate;
import org.merrihurst.career.squad.Selection;

import java.util.List;
import java.util.Optional;

/**
 * The choices of a club whose women's side the user manages: the club's business is the user's, as there's one set of
 * it, but its men's side is the computer's to pick ({@code docs/womens-cricket.md}, "The career").
 */
public record BusinessChoices(ClubChoices user, ClubChoices computer) implements ClubChoices {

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
