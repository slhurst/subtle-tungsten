package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.competition.GroundGrading;
import org.merrihurst.subtletungsten.league.finance.BuildingPlan;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.ComputerClubPolicy;
import org.merrihurst.subtletungsten.league.finance.GroundRequirement;
import org.merrihurst.subtletungsten.league.finance.SponsorOffer;
import org.merrihurst.subtletungsten.league.finance.SponsorSlot;
import org.merrihurst.subtletungsten.league.finance.TicketPrices;
import org.merrihurst.subtletungsten.league.squad.Candidate;
import org.merrihurst.subtletungsten.league.squad.LineUp;
import org.merrihurst.subtletungsten.league.squad.Selection;
import org.merrihurst.subtletungsten.league.cricket.SquadSelector;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * How a computer club decides, by rule: the best offer, building what ground grading asks and then more seats if its
 * crowds keep filling the ground, ticket prices that suit its following and its ground, and the side its sport's
 * {@link LineUp} picks.
 */
@Component
public final class ComputerChoices implements ClubChoices {

    private final ClubRepository repository;
    private final LineUp lineUp;

    public ComputerChoices(ClubRepository repository, LineUp lineUp) {
        this.repository = repository;
        this.lineUp = lineUp;
    }

    @Override
    public Optional<SponsorOffer> sponsor(Career career, int clubId, SponsorSlot slot, List<SponsorOffer> offers) {
        return ComputerClubPolicy.bestOffer(offers);
    }

    /**
     * A computer club builds for the division above its own, so that a good season isn't wasted on a ground that
     * doesn't meet its grading.
     */
    private static Division aimedAt(Division division) {
        return switch (division) {
            case ONE, TWO -> Division.ONE;
            case THREE -> Division.TWO;
            case FOUR -> Division.THREE;
            case NATIONAL_NORTH, NATIONAL_SOUTH -> Division.FOUR;
            case WOMEN_PREMIER, WOMEN_CHAMPIONSHIP -> Division.WOMEN_PREMIER;
            case WOMEN_NORTH, WOMEN_SOUTH -> Division.WOMEN_CHAMPIONSHIP;
        };
    }

    @Override
    public Optional<BuildingPlan> building(Career career, int clubId) {
        Division division = career.competition().divisions().get(clubId);
        ClubFinances finances = career.money().finances().get(ClubIds.clubOf(clubId));
        if (division == null || finances == null) {
            return Optional.empty();
        }
        long wages = career.market().contracts().stream().filter(c -> c.clubId() == clubId)
                .mapToLong(Contract::annualWage).sum();
        GroundRequirement requirement = GroundGrading.STANDARD.requirementOf(aimedAt(division));
        return ComputerClubPolicy.building(career.money().stadiums().get(clubId), finances, division, wages,
                career.money().fills().getOrDefault(clubId, List.of()), requirement);
    }

    @Override
    public TicketPrices ticketPrices(Career career, int clubId) {
        Clubs clubs = new Clubs(repository, career);
        return ComputerClubPolicy.ticketPrices(clubs.support(clubId), clubs.capacity(clubId));
    }

    @Override
    public Selection selection(Career career, int clubId, Fixture fixture, List<Candidate> roster) {
        return lineUp.select(roster, fixture);
    }
}
