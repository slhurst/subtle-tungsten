package org.merrihurst.subtletungsten.league.commerce;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.finance.AttendanceModel;
import org.merrihurst.subtletungsten.league.finance.MatchDay;
import org.merrihurst.subtletungsten.league.finance.Support;
import org.merrihurst.subtletungsten.league.finance.TicketPrices;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

/**
 * The price of a ticket in each format, which the user sets for their club. Until they do, the club's rule moves the
 * prices with the crowds.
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
     * What a price would draw to a day of one format against a club like the home side.
     *
     * @param crowd the expected crowd
     * @param gate  the crowd's tickets, before catering and boxes
     */
    public record Projection(long price, int crowd, int fillPercent, long gate, boolean current) {
    }

    /**
     * One format's price.
     *
     * @param usual       what a club at this level ordinarily charges for it
     * @param projections the prices worth considering, cheapest first
     */
    public record FormatReport(CompetitionFormat format, long price, long usual, long cheapest, long dearest,
                               List<Projection> projections) {
    }

    /**
     * @param chosen     whether the user has set the prices, so that they stay until they change them
     * @param recentFill the average share of the ground filled lately, from 0 to 1, or -1 if there's no home day yet
     * @param formats    each format's price, in the order of {@link CompetitionFormat}
     */
    public record Report(TicketPrices prices, boolean chosen, double recentFill, List<FormatReport> formats) {
    }

    public Report report(Career career) {
        int club = Edits.club(career);
        Division division = career.competition().divisions().get(club);
        TicketPrices usual = TicketPrices.usual(division);
        TicketPrices prices = career.money().ticketPrices(club, division);
        Clubs names = new Clubs(clubs, career);
        Support support = names.support(club);
        int capacity = names.capacity(club);
        List<Double> fills = career.money().fills().getOrDefault(club, List.of());
        List<FormatReport> formats = new ArrayList<>();
        for (CompetitionFormat format : CompetitionFormat.values()) {
            formats.add(formatReport(format, prices.price(format), usual.price(format), support, capacity));
        }
        return new Report(prices, career.money().commerce().chosenPrices().containsKey(club),
                fills.isEmpty() ? -1 : fills.stream().mapToDouble(Double::doubleValue).average().orElse(-1),
                formats);
    }

    private static FormatReport formatReport(CompetitionFormat format, long price, long usual, Support support,
                                             int capacity) {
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
            int crowd = (int) Math.min(capacity, Math.round(AttendanceModel.expectedDemand(
                    sample(format, support, p, capacity))));
            return new Projection(p, crowd, capacity == 0 ? 0 : (int) Math.round(100.0 * crowd / capacity),
                    crowd * p, p == price);
        }).toList();
        return new FormatReport(format, price, usual, cheapest(usual), dearest(usual), projections);
    }

    /**
     * @return the day each format's projections are for: a Saturday T20, a Sunday one-day match, and the first day of
     * a four-day match in midweek
     */
    static MatchDay sample(CompetitionFormat format, Support support, long price, int capacity) {
        MatchDay day = MatchDay.of(format, support, support, price, capacity);
        return format == CompetitionFormat.T20 ? day.withDay(DayOfWeek.SATURDAY, false) : day;
    }

    /**
     * @return the prices kept within what the club's division allows
     */
    public static TicketPrices clamped(Career career, int club, TicketPrices prices) {
        return clamped(career.competition().divisions().get(club), prices);
    }

    /**
     * @return the prices kept within what a club in the division may charge
     */
    public static TicketPrices clamped(Division division, TicketPrices prices) {
        TicketPrices usual = TicketPrices.usual(division);
        return prices.map((format, price) -> Math.clamp(price, cheapest(usual.price(format)),
                dearest(usual.price(format))));
    }

    static long cheapest(long usual) {
        return Math.max(1, Math.round(usual * CHEAPEST));
    }

    static long dearest(long usual) {
        return Math.round(usual * DEAREST);
    }

    /**
     * Sets the club's ticket prices for every home day from now on.
     *
     * @throws IllegalArgumentException if any is absurdly cheap or dear
     */
    public void set(UUID clientId, TicketPrices prices) {
        Edits.edit(careers, clientId, career -> set(career, prices));
    }

    static Career set(Career career, TicketPrices prices) {
        int club = Edits.club(career);
        TicketPrices usual = TicketPrices.usual(career.competition().divisions().get(club));
        for (CompetitionFormat format : CompetitionFormat.values()) {
            long price = prices.price(format);
            long cheapest = cheapest(usual.price(format));
            long dearest = dearest(usual.price(format));
            if (price < cheapest || price > dearest) {
                throw new IllegalArgumentException(label(format) + " tickets must cost between £" + cheapest
                        + " and £" + dearest + " here");
            }
        }
        var all = new HashMap<>(career.money().ticketPrices());
        all.put(club, prices);
        return career.withMoney(career.money().withTicketPrices(all)
                .withCommerce(career.money().commerce().withPrices(club, prices)));
    }

    /**
     * @return the format's name as it starts a sentence
     */
    public static String label(CompetitionFormat format) {
        return switch (format) {
            case FOUR_DAY -> "Four-day";
            case ONE_DAY -> "One-day";
            case T20 -> "T20";
        };
    }

    /**
     * Hands the prices back to the club's rule, which moves them with the crowds at the next season's start.
     */
    public void reset(UUID clientId) {
        Edits.edit(careers, clientId, career -> {
            int club = Edits.club(career);
            return career.withMoney(career.money().withCommerce(career.money().commerce().withoutPrices(club)));
        });
    }
}
