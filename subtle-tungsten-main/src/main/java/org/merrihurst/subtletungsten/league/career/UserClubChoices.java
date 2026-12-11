package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.finance.BuildingPlan;
import org.merrihurst.subtletungsten.league.finance.SponsorOffer;
import org.merrihurst.subtletungsten.league.finance.SponsorSlot;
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
        return computer.sponsor(career, clubId, slot, offers);
    }

    @Override
    public Optional<BuildingPlan> building(Career career, int clubId) {
        return computer.building(career, clubId);
    }

    @Override
    public long ticketPrice(Career career, int clubId) {
        return computer.ticketPrice(career, clubId);
    }

    @Override
    public Selection selection(Career career, int clubId, Fixture fixture, List<Candidate> roster) {
        return SquadDesk.chosen(career, fixture, roster)
                .orElseGet(() -> computer.selection(career, clubId, fixture, roster));
    }
}
