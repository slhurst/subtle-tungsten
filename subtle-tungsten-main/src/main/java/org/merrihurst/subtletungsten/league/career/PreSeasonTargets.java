package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.board.Board;
import org.merrihurst.subtletungsten.league.board.ClubOutlook;
import org.merrihurst.subtletungsten.league.board.JobMarket;
import org.merrihurst.subtletungsten.league.board.SeasonTargets;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.Concessions;
import org.merrihurst.subtletungsten.league.finance.FinanceEngine;
import org.merrihurst.subtletungsten.league.finance.HomeTakings;
import org.merrihurst.subtletungsten.league.finance.Popularity;
import org.merrihurst.subtletungsten.league.finance.Sponsorship;
import org.merrihurst.subtletungsten.league.finance.TierEconomics;
import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The boards' targets for the season, and the wage budgets they set.
 */
final class PreSeasonTargets implements PreSeasonStep {

    private final ClubRepository repository;

    PreSeasonTargets(ClubRepository repository) {
        this.repository = repository;
    }

    /**
     * The boards' targets, from where each club's wage bill ranks, and the market's wage budgets they set. This runs
     * after the sponsors are signed, because their fees are part of what a club expects to take in.
     */
    @Override
    public Career apply(Career career, List<NewsItem> news) {
        Clubs clubs = new Clubs(repository, career);
        MarketBook book = MarketBook.open(Treasury.sync(career), 0);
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
            long gates = HomeTakings.expected(clubs.support(clubId), career.money().ticketPrices(clubId, division),
                    clubs.capacity(clubId), spend, days.getOrDefault(clubId, Map.of()));
            long members = FinanceEngine.memberships(clubs.support(clubId)).amount();
            outlooks.add(new ClubOutlook(clubId, division, book.wageBill(clubId),
                    tier.centralMoney() + sponsors + gates + members, career.money().finances().get(ClubIds.clubOf(clubId)).balance()));
        }
        outlooks.sort(java.util.Comparator.comparingInt(ClubOutlook::clubId));
        List<SeasonTargets> targets = new ArrayList<>(Board.setTargets(outlooks));
        targets.addAll(womensTargets(career, repository));
        return career.withManagement(JobMarket.withTargets(career.management(), targets));
    }

    /**
     * The women's sides' boards' targets, ranked among the women's sides alone so that the men's are as they were. A
     * board reckons on its division's central money and the gates its side's following should bring; the club's
     * sponsors and members are counted once, with its men's side.
     */
    static List<SeasonTargets> womensTargets(Career career, ClubRepository repository) {
        if (career.women().divisions().isEmpty()) {
            return List.of();
        }
        Career view = WomensSeason.view(career);
        Clubs clubs = new Clubs(repository, view);
        Map<Integer, Map<CompetitionFormat, Integer>> days = hostedDays(view);
        MarketBook book = MarketBook.open(view.market(), 0);
        Map<Division, Long> commercial = WomensMoney.commercial(career);
        List<ClubOutlook> outlooks = new ArrayList<>();
        career.women().divisions().forEach((side, division) -> {
            int club = ClubIds.clubOf(side);
            ClubFinances finances = career.money().finances().get(club);
            Concessions spend = Concessions.of(division,
                    career.money().popularity().getOrDefault(club, Popularity.ORDINARY),
                    career.money().sponsorships().getOrDefault(club, List.of()), career.season());
            long gates = HomeTakings.expected(clubs.support(side), view.money().ticketPrices(side, division),
                    clubs.capacity(side), spend, days.getOrDefault(side, usualHostedDays(view, division)));
            outlooks.add(new ClubOutlook(side, division, book.wageBill(side), TierEconomics.of(division).centralMoney()
                    + commercial.getOrDefault(division.standing(), 0L) + gates,
                    finances == null ? 0 : finances.balance()));
        });
        outlooks.sort(java.util.Comparator.comparingInt(ClubOutlook::clubId));
        return Board.setTargets(outlooks);
    }

    /**
     * @return the days of league cricket a side of the division has at home in a season, before its fixtures are made:
     * half its matches against the rest, once in each format
     */
    private static Map<CompetitionFormat, Integer> usualHostedDays(Career career, Division division) {
        long sides = career.competition().divisions().values().stream().filter(d -> d == division).count();
        int home = (int) ((sides - 1) / 2);
        Map<CompetitionFormat, Integer> days = new TreeMap<>();
        for (CompetitionFormat format : CricketFormats.ALL) {
            days.put(format, CricketFormats.FOUR_DAY.equals(format) ? 4 * home : home);
        }
        return days;
    }

    /**
     * @return the days of league cricket each club has at home this season, by format, counting four for a four-day
     * match
     */
    private static Map<Integer, Map<CompetitionFormat, Integer>> hostedDays(Career career) {
        Map<Integer, Map<CompetitionFormat, Integer>> days = new HashMap<>();
        for (Fixture fixture : career.competition().fixtures()) {
            if (fixture.season() != career.season() || fixture.isCup() || fixture.neutralVenue()) {
                continue;
            }
            career.sport().structure().host(fixture).ifPresent(host -> days
                    .computeIfAbsent(host, _ -> new TreeMap<>())
                    .merge(fixture.format(), CricketFormats.FOUR_DAY.equals(fixture.format()) ? 4 : 1, Integer::sum));
        }
        return days;
    }
}
