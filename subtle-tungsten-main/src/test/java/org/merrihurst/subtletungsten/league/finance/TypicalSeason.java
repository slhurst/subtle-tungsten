package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.league.Stand;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * A year of an ordinary club in each division, played through the money model.
 */
final class TypicalSeason {

    private TypicalSeason() {
    }

    static int people(Division division) {
        return switch (division) {
            case ONE -> 1_500_000;
            case TWO -> 900_000;
            case THREE -> 600_000;
            case FOUR -> 400_000;
            case NATIONAL_NORTH, NATIONAL_SOUTH -> 250_000;
            case WOMEN_PREMIER, WOMEN_CHAMPIONSHIP, WOMEN_NORTH, WOMEN_SOUTH -> people(division.standing());
        };
    }

    static Ground ground(Division division) {
        int tier = division.tier();
        int[] seats = {15_000, 9_000, 6_000, 4_000, 1_600};
        int[] boxes = {20, 10, 5, 2, 0};
        int[] pavilion = {4, 3, 3, 2, 1};
        int each = seats[tier - 1] / 2;
        return new Ground(1, "Ground", List.of(new Stand("North", each), new Stand("South", each)), tier <= 2,
                pavilion[tier - 1], boxes[tier - 1], PitchType.BALANCED, 70);
    }

    static ClubFinances play(Division division, RandomGenerator random) {
        return play(division, new Popularity(Popularity.TYPICAL), random);
    }

    static ClubFinances play(Division division, Popularity popularity, RandomGenerator random) {
        TierEconomics tier = TierEconomics.of(division);
        Support support = new Support(people(division), popularity, division);
        Ground ground = ground(division);
        List<Contract> contracts = IntStream.range(0, 22)
                .mapToObj(i -> new Contract(i, 1, tier.averageWage(), 2000, division.professional()))
                .toList();
        List<Sponsorship> deals = new ArrayList<>();
        for (SponsorSlot slot : SponsorshipMarket.vacant(ground, deals, 1900)) {
            Set<String> taken = deals.stream().map(Sponsorship::sponsor).collect(Collectors.toSet());
            SponsorOffer best = ComputerClubPolicy.bestOffer(SponsorshipMarket.offers(slot, division,
                    popularity, 0, taken, random)).orElseThrow();
            deals.add(Sponsorship.of(best, 1900, division));
        }
        ClubFinances finances = ClubFinances.opening(1, 0);
        for (int week = 1; week <= Ledger.WEEKS; week++) {
            List<HomeDay> days = new ArrayList<>();
            int travel = 0;
            // Seventeen weeks of cricket at home and away: 6 T20s, 5 one-day matches and 5 four-day matches of each
            if (week <= FinanceEngine.SEASON_WEEKS) {
                if (week % 4 == 0) {
                    days.add(day(CompetitionFormat.T20, 0, support, ground, random));
                    travel++;
                }
                if (week % 5 == 0 || week == 3) {
                    days.add(day(CompetitionFormat.ONE_DAY, 0, support, ground, random));
                    travel++;
                }
                if (week % 5 == 1) {
                    for (int i = 0; i < 4; i++) {
                        days.add(day(CompetitionFormat.FOUR_DAY, i, support, ground, random));
                    }
                    travel += 4;
                }
            }
            List<Cash> other = week == 1 ? List.of(FinanceEngine.memberships(support),
                    FinanceEngine.meritPayment(division, 6, 12)) : List.of();
            Settlement settled = FinanceEngine.settle(finances, WeekAccounts.of(1900, week, division, ground)
                    .withPopularity(popularity)
                    .withContracts(contracts).withSponsorships(deals).withCricket(days, travel).withOther(other));
            finances = settled.finances();
        }
        return finances;
    }

    private static HomeDay day(CompetitionFormat format, int dayOfMatch, Support support, Ground ground,
                               RandomGenerator random) {
        MatchDay match = MatchDay.of(format, support, support, 0, ground.capacity())
                .withFloodlights(ground.floodlights()).withDayOfMatch(dayOfMatch);
        match = match.withTicketPrice(AttendanceModel.fairPrice(match));
        return new HomeDay(AttendanceModel.attendance(match, random).crowd(), match.ticketPrice(), false, format,
                match.forecast());
    }
}
