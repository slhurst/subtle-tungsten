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
 * The decisions a club makes that the user may make for their own: the ones where a feature will want to ask. Every
 * club is asked, each time, through {@code CareerService}, which gives the user's club to {@link UserClubChoices} and
 * the rest to {@link ComputerChoices}. So a feature that lets the user decide changes {@code UserClubChoices} (or its
 * replacement) and leaves how the world moves alone.
 */
public interface ClubChoices {

    /**
     * @return the offer to take for a vacant slot, or empty to leave it vacant
     */
    Optional<SponsorOffer> sponsor(Career career, int clubId, SponsorSlot slot, List<SponsorOffer> offers);

    /**
     * @return the building to start now, if any
     */
    Optional<BuildingPlan> building(Career career, int clubId);

    /**
     * @return the price of a ticket in each format for the season
     */
    TicketPrices ticketPrices(Career career, int clubId);

    /**
     * @param roster everyone the club can pick from for the fixture, with their condition
     * @return who plays, and who keeps wicket
     */
    Selection selection(Career career, int clubId, Fixture fixture, List<Candidate> roster);
}
