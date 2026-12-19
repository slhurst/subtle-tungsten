package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Ground;

import java.util.List;
import java.util.Objects;

/**
 * Everything about a club's week that its finances need. Start with {@link #of} and add what happened with the
 * {@code with} methods.
 *
 * @param week         from 1 to {@link Ledger#WEEKS}
 * @param division     the club's division this season
 * @param contracts    its players' contracts, loaned-in players' excluded
 * @param ground       its ground, with every stand, closed or not
 * @param sponsorships its deals
 * @param hostedDays     the days of cricket at its ground this week
 * @param travelDays   the days of cricket it played away
 * @param other        money from elsewhere: transfer and loan fees, cup prize money and gate shares, memberships,
 *                     merit payments and sponsors' bonuses
 * @param assets       the players it could be made to sell
 * @param groundsperson what it pays its head groundsperson a year
 * @param popularity   its following, which decides what its crowds spend in the shop
 */
public record WeekAccounts(int season, int week, Division division, List<Contract> contracts, StaffBudget staff,
                           Ground ground, List<Sponsorship> sponsorships, List<HostedDay> hostedDays, int travelDays,
                           List<Cash> other, List<SquadAsset> assets, long groundsperson,
                           Popularity popularity) {
    public WeekAccounts {
        Objects.requireNonNull(division, "division");
        Objects.requireNonNull(popularity, "popularity");
        Objects.requireNonNull(staff, "staff");
        Objects.requireNonNull(ground, "ground");
        if (week < 1 || week > Ledger.WEEKS) {
            throw new IllegalArgumentException("There's no week " + week);
        }
        contracts = List.copyOf(contracts);
        sponsorships = List.copyOf(sponsorships);
        hostedDays = List.copyOf(hostedDays);
        other = List.copyOf(other);
        assets = List.copyOf(assets);
    }

    /**
     * @return a week with no cricket and no one signed
     */
    public static WeekAccounts of(int season, int week, Division division, Ground ground) {
        return new WeekAccounts(season, week, division, List.of(), StaffBudget.standard(division), ground, List.of(),
                List.of(), 0, List.of(), List.of(), 0, Popularity.ORDINARY);
    }

    public WeekAccounts withContracts(List<Contract> newContracts) {
        return new WeekAccounts(season, week, division, newContracts, staff, ground, sponsorships, hostedDays,
                travelDays, other, assets, groundsperson, popularity);
    }

    public WeekAccounts withStaff(StaffBudget newStaff) {
        return new WeekAccounts(season, week, division, contracts, newStaff, ground, sponsorships, hostedDays,
                travelDays, other, assets, groundsperson, popularity);
    }

    public WeekAccounts withSponsorships(List<Sponsorship> newSponsorships) {
        return new WeekAccounts(season, week, division, contracts, staff, ground, newSponsorships, hostedDays,
                travelDays, other, assets, groundsperson, popularity);
    }

    public WeekAccounts withCricket(List<HostedDay> newHostedDays, int newTravelDays) {
        return new WeekAccounts(season, week, division, contracts, staff, ground, sponsorships, newHostedDays,
                newTravelDays, other, assets, groundsperson, popularity);
    }

    public WeekAccounts withOther(List<Cash> newOther) {
        return new WeekAccounts(season, week, division, contracts, staff, ground, sponsorships, hostedDays, travelDays,
                newOther, assets, groundsperson, popularity);
    }

    public WeekAccounts withAssets(List<SquadAsset> newAssets) {
        return new WeekAccounts(season, week, division, contracts, staff, ground, sponsorships, hostedDays, travelDays,
                other, newAssets, groundsperson, popularity);
    }

    public WeekAccounts withGroundsperson(long annualWage) {
        return new WeekAccounts(season, week, division, contracts, staff, ground, sponsorships, hostedDays, travelDays,
                other, assets, annualWage, popularity);
    }

    public WeekAccounts withPopularity(Popularity newPopularity) {
        return new WeekAccounts(season, week, division, contracts, staff, ground, sponsorships, hostedDays, travelDays,
                other, assets, groundsperson, newPopularity);
    }
}
