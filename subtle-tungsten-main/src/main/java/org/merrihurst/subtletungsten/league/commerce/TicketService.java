package org.merrihurst.subtletungsten.league.commerce;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.finance.AttendanceModel;
import org.merrihurst.subtletungsten.league.finance.MatchDay;
import org.merrihurst.subtletungsten.league.finance.Support;
import org.merrihurst.subtletungsten.league.finance.TierEconomics;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

/**
 * The price of a ticket, which the user sets for their club. Until they do, the club's rule moves it with the crowds.
 */
@Component
public class TicketService {

    static final double CHEAPEST = 0.5;
    static final double DEAREST = 3;
    private static final double[] STEPS = {0.6, 0.8, 1, 1.2, 1.4, 1.7, 2};

    private final CareerRepository careers;
    private final ClubRepository clubs;

    public TicketService(CareerRepository careers, ClubRepository clubs) {
        this.careers = careers;
        this.clubs = clubs;
    }

    /**
     * What a price would draw to a Saturday T20 against a club like the home side.
     *
     * @param crowd the expected crowd
     * @param gate  the crowd's tickets, before catering and boxes
     */
    public record Projection(long price, int crowd, int fillPercent, long gate, boolean current) {
    }

    /**
     * @param usual       what a club at this level ordinarily charges
     * @param chosen      whether the user has set the price, so that it stays until they change it
     * @param recentFill  the average share of the ground filled lately, from 0 to 1, or -1 if there's no home day yet
     * @param projections the prices worth considering, cheapest first
     */
    public record Report(long price, long usual, long cheapest, long dearest, boolean chosen, double recentFill,
                         List<Projection> projections) {
    }

    public Report report(Career career) {
        int club = Edits.club(career);
        long usual = TierEconomics.of(career.competition().divisions().get(club)).ticketPrice();
        long price = career.money().ticketPrices().getOrDefault(club, usual);
        Clubs names = new Clubs(clubs, career);
        Support support = names.support(club);
        int capacity = names.capacity(club);
        List<Double> fills = career.money().fills().getOrDefault(club, List.of());
        List<Long> prices = new ArrayList<>();
        for (double step : STEPS) {
            long candidate = Math.round(usual * step);
            if (candidate != price && !prices.contains(candidate)) {
                prices.add(candidate);
            }
        }
        prices.add(price);
        prices.sort(Long::compare);
        List<Projection> projections = prices.stream().map(p -> {
            MatchDay day = MatchDay.of(CompetitionFormat.T20, support, support, p, capacity)
                    .withDay(DayOfWeek.SATURDAY, false);
            int crowd = (int) Math.min(capacity, Math.round(AttendanceModel.expectedDemand(day)));
            return new Projection(p, crowd, capacity == 0 ? 0 : (int) Math.round(100.0 * crowd / capacity),
                    crowd * p, p == price);
        }).toList();
        return new Report(price, usual, cheapest(usual), dearest(usual),
                career.money().commerce().chosenPrices().containsKey(club),
                fills.isEmpty() ? -1 : fills.stream().mapToDouble(Double::doubleValue).average().orElse(-1),
                projections);
    }

    /**
     * @return the price kept within what the club's division allows
     */
    public static long clamped(Career career, int club, long price) {
        long usual = TierEconomics.of(career.competition().divisions().get(club)).ticketPrice();
        return Math.clamp(price, cheapest(usual), dearest(usual));
    }

    static long cheapest(long usual) {
        return Math.max(1, Math.round(usual * CHEAPEST));
    }

    static long dearest(long usual) {
        return Math.round(usual * DEAREST);
    }

    /**
     * Sets the club's ticket price for every home day from now on.
     *
     * @throws IllegalArgumentException if it's absurdly cheap or dear
     */
    public void set(UUID clientId, long price) {
        Edits.edit(careers, clientId, career -> set(career, price));
    }

    static Career set(Career career, long price) {
        int club = Edits.club(career);
        long usual = TierEconomics.of(career.competition().divisions().get(club)).ticketPrice();
        if (price < cheapest(usual) || price > dearest(usual)) {
            throw new IllegalArgumentException("Tickets must cost between £" + cheapest(usual) + " and £"
                    + dearest(usual) + " here");
        }
        var prices = new HashMap<>(career.money().ticketPrices());
        prices.put(club, price);
        return career.withMoney(career.money().withTicketPrices(prices)
                .withCommerce(career.money().commerce().withPrice(club, price)));
    }

    /**
     * Hands the price back to the club's rule, which moves it with the crowds at the next season's start.
     */
    public void reset(UUID clientId) {
        Edits.edit(careers, clientId, career -> {
            int club = Edits.club(career);
            return career.withMoney(career.money().withCommerce(career.money().commerce().withoutPrice(club)));
        });
    }
}
