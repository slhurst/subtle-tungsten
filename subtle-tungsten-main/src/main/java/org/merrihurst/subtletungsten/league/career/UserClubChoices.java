package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.commerce.TicketService;
import org.merrihurst.subtletungsten.league.finance.BuildingPlan;
import org.merrihurst.subtletungsten.league.finance.SponsorOffer;
import org.merrihurst.subtletungsten.league.finance.SponsorSlot;
import org.merrihurst.subtletungsten.league.finance.TicketPrices;
import org.merrihurst.subtletungsten.league.squad.Candidate;
import org.merrihurst.subtletungsten.league.squad.Selection;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * The user's club's decisions. Where the user has chosen, as with the side for a fixture, theirs stands; otherwise the
 * computer's rules make them, so that the world moves without anyone asking. The pages that let the user choose
 * sponsors, the stadium or ticket prices take over here too, each falling back to {@link ComputerChoices}.
 */
@Component
public final class UserClubChoices implements ClubChoices {

    private final ComputerChoices computer;

    public UserClubChoices(ComputerChoices computer) {
        this.computer = computer;
    }

    @Override
    public Optional<SponsorOffer> sponsor(Career career, int clubId, SponsorSlot slot, List<SponsorOffer> offers) {
        // The offers wait on the sponsors page, and the commercial staff take the best at the week's end if the user
        // leaves them (see UserFinance)
        return Optional.empty();
    }

    @Override
    public Optional<BuildingPlan> building(Career career, int clubId) {
        // The user builds from the stadium page, which spends their money only when they say so
        return Optional.empty();
    }

    @Override
    public TicketPrices ticketPrices(Career career, int clubId) {
        TicketPrices chosen = career.money().commerce().chosenPrices().get(clubId);
        // The division may have changed since they chose, and with it what a ticket usually costs
        return chosen != null ? TicketService.clamped(career, clubId, chosen) : computer.ticketPrices(career, clubId);
    }

    @Override
    public Selection selection(Career career, int clubId, Fixture fixture, List<Candidate> roster) {
        // A club captain leads whichever side plays, the user's or the selectors', whenever they're in it
        return SquadDesk.chosen(career, fixture, roster)
                .orElseGet(() -> computer.selection(career, clubId, fixture, roster))
                .captainedBy(career.squads().desk().clubCaptain());
    }
}
