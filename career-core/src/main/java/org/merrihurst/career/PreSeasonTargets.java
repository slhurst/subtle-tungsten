package org.merrihurst.career;

import org.merrihurst.career.board.Board;
import org.merrihurst.career.board.ClubOutlook;
import org.merrihurst.career.board.JobMarket;
import org.merrihurst.career.board.SeasonTargets;
import org.merrihurst.career.commerce.FinanceDesk;
import org.merrihurst.career.finance.ClubFinances;
import org.merrihurst.career.finance.Concessions;
import org.merrihurst.career.finance.FinanceEngine;
import org.merrihurst.career.finance.HomeTakings;
import org.merrihurst.career.finance.Popularity;
import org.merrihurst.career.finance.Sponsorship;
import org.merrihurst.career.finance.TierEconomics;
import org.merrihurst.career.market.MarketBook;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.world.ClubDirectory;
import org.merrihurst.career.world.ClubIds;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.TreeMap;

/**
 * The boards' targets for the season, and the wage budgets they set.
 */
final class PreSeasonTargets implements PreSeasonStep {

    private final ClubDirectory repository;

    PreSeasonTargets(ClubDirectory repository) {
        this.repository = repository;
    }

    /**
     * The boards' targets, from where each club's wage bill ranks, and the market's wage budgets they set, none below a
     * budget the board raised last season ({@link Board#keepingRaise}), nor the user's below last season's while their
     * books are forecast to be in credit after the winter ({@link Board#notCut}). This runs after the sponsors are signed,
     * because their fees are part of what a club expects to take in.
     */
    @Override
    public Career apply(Career career, List<NewsItem> news) {
        Clubs clubs = new Clubs(repository, career);
        MarketBook book = MarketBook.open(Treasury.sync(career), career.sport().squads(), 0);
        List<ClubOutlook> outlooks = new ArrayList<>();
        Map<Integer, Map<CompetitionFormat, Integer>> days = hostedDays(career);
        for (var entry : career.competition().divisions().entrySet()) {
            int clubId = entry.getKey();
            Division division = entry.getValue();
            TierEconomics tier = TierEconomics.of(division);
            long sponsors = career.money().sponsorships().getOrDefault(clubId, List.of()).stream()
                    .filter(s -> s.activeIn(career.season())).mapToLong(Sponsorship::annualFee).sum();
            // The crowds the club's following should bring, rather than a share of its seats, so that the wages a
            // board allows follow its club's popularity and not only the size of its ground
            Concessions spend = Concessions.of(division,
                    career.money().popularity().getOrDefault(clubId, Popularity.ORDINARY),
                    career.money().sponsorships().getOrDefault(clubId, List.of()), career.season());
            long gates = HomeTakings.expected(clubs.support(clubId), career.money().ticketPrices(clubId, division, career.sport().formats()),
                    clubs.capacity(clubId), spend, days.getOrDefault(clubId, Map.of()));
            long members = FinanceEngine.memberships(clubs.support(clubId)).amount();
            outlooks.add(new ClubOutlook(clubId, division, book.wageBill(clubId),
                    tier.centralMoney() + sponsors + gates + members, career.money().finances().get(ClubIds.clubOf(clubId)).balance()));
        }
        outlooks.sort(java.util.Comparator.comparingInt(ClubOutlook::clubId));
        List<SeasonTargets> targets = new ArrayList<>(Board.setTargets(outlooks, career.sport().squads()));
        targets.addAll(womensTargets(career, repository));
        OptionalLong spring = spring(career);
        List<SeasonTargets> kept = targets.stream().map(fresh -> kept(career, fresh, spring)).toList();
        return career.withManagement(JobMarket.withTargets(career.management(), kept));
    }

    /**
     * @return the balance the user's books forecast after the winter, as the finances page shows it, if they run a club
     */
    private static OptionalLong spring(Career career) {
        return career.userBusiness().isPresent()
                ? OptionalLong.of(FinanceDesk.spring(career, career.userBusiness().getAsInt())) : OptionalLong.empty();
    }

    /**
     * @return a side's targets with what its board keeps of last season's budget
     */
    private static SeasonTargets kept(Career career, SeasonTargets fresh, OptionalLong spring) {
        // A town club's women's side has no books of its own until the women's money is kept, nor any raise
        ClubFinances finances = career.money().finances().get(ClubIds.clubOf(fresh.clubId()));
        if (finances == null) {
            return fresh;
        }
        Optional<SeasonTargets> last = career.management().targetsFor(fresh.clubId());
        SeasonTargets set = Board.keepingRaise(fresh, last, finances.balance(), finances.embargoed());
        boolean users = spring.isPresent() && (career.userClubs().contains(fresh.clubId())
                || career.userBusiness().getAsInt() == fresh.clubId());
        return users ? Board.notCut(set, last, spring.getAsLong()) : set;
    }

    /**
     * The women's sides' boards' targets, ranked among the women's sides alone so that the men's are as they were. A
     * board reckons on its division's central money and the gates its side's following should bring; the club's
     * sponsors and members are counted once, with its men's side.
     */
    static List<SeasonTargets> womensTargets(Career career, ClubDirectory repository) {
        if (career.women().divisions().isEmpty()) {
            return List.of();
        }
        Career view = WomensSeason.view(career);
        Clubs clubs = new Clubs(repository, view);
        Map<Integer, Map<CompetitionFormat, Integer>> days = hostedDays(view);
        MarketBook book = MarketBook.open(view.market(), career.sport().squads(), 0);
        Map<Division, Long> commercial = WomensMoney.commercial(career);
        List<ClubOutlook> outlooks = new ArrayList<>();
        career.women().divisions().forEach((side, division) -> {
            int club = ClubIds.clubOf(side);
            ClubFinances finances = career.money().finances().get(club);
            Concessions spend = Concessions.of(division,
                    career.money().popularity().getOrDefault(club, Popularity.ORDINARY),
                    career.money().sponsorships().getOrDefault(club, List.of()), career.season());
            long gates = HomeTakings.expected(clubs.support(side), view.money().ticketPrices(side, division, career.sport().formats()),
                    clubs.capacity(side), spend, days.getOrDefault(side, usualHostedDays(view, division)));
            outlooks.add(new ClubOutlook(side, division, book.wageBill(side), TierEconomics.of(division).centralMoney()
                    + commercial.getOrDefault(division.standing(), 0L) + gates,
                    finances == null ? 0 : finances.balance()));
        });
        outlooks.sort(java.util.Comparator.comparingInt(ClubOutlook::clubId));
        return Board.setTargets(outlooks, career.sport().squads());
    }

    /**
     * @return the days of league events a side of the division has at home in a season, before its fixtures are made:
     * half its matches against the rest, once in each format
     */
    private static Map<CompetitionFormat, Integer> usualHostedDays(Career career, Division division) {
        long sides = career.competition().divisions().values().stream().filter(d -> d == division).count();
        int home = (int) ((sides - 1) / 2);
        Map<CompetitionFormat, Integer> days = new TreeMap<>();
        for (CompetitionFormat format : career.sport().formats()) {
            days.put(format, format.traits().days() * home);
        }
        return days;
    }

    /**
     * @return the days of league events each club has at home this season, by format, counting each of a
     * longer event's days
     */
    private static Map<Integer, Map<CompetitionFormat, Integer>> hostedDays(Career career) {
        Map<Integer, Map<CompetitionFormat, Integer>> days = new HashMap<>();
        for (Fixture fixture : career.competition().fixtures()) {
            if (fixture.season() != career.season() || fixture.isCup() || fixture.neutralVenue()) {
                continue;
            }
            career.sport().structure().host(fixture).ifPresent(host -> days
                    .computeIfAbsent(host, _ -> new TreeMap<>())
                    .merge(fixture.format(), fixture.format().traits().days(), Integer::sum));
        }
        return days;
    }
}
