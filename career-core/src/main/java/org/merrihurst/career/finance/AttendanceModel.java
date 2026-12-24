package org.merrihurst.career.finance;

import org.merrihurst.career.model.CompetitionFormat;

import java.time.DayOfWeek;
import java.util.random.RandomGenerator;

/**
 * How many come to watch.
 */
public final class AttendanceModel {
    /**
     * The crowd for a County Championship T20 from a million people, at the going price, for a club with an ordinary
     * following.
     */
    static final double CROWD_PER_MILLION = 16_000;

    /**
     * Crowds grow more slowly than catchments, so a small county still has a following and the biggest can't fill
     * several grounds.
     */
    static final double CATCHMENT_EXPONENT = 0.6;

    /**
     * The chance that someone interested in a match buys a ticket at the going price.
     */
    static final double BUY_AT_GOING_PRICE = 0.35;

    /**
     * How fast the chance falls as the price rises against the going one. At this figure the takings of a ground with
     * seats to spare are greatest at the going price, so only a club that can fill its ground gains by charging more.
     */
    static final double PRICE_SENSITIVITY = 1 / (1 - BUY_AT_GOING_PRICE);

    /**
     * The most a day's crowd varies by chance, either way.
     */
    static final double NOISE = 0.08;

    /**
     * The members a club has for each of the people that would come to a County Championship T20.
     */
    static final double MEMBERS_PER_SPECTATOR = 0.25;

    /**
     * A season's membership costs as much as this many of the yardstick format's tickets.
     */
    static final int TICKETS_PER_MEMBERSHIP = 6;

    /**
     * How each day of a four-day match draws against the others, before the day of the week: the first day has the
     * novelty, and the crowd thins as the match wears on. It averages one over the four days.
     */
    static final double[] FOUR_DAY_PROFILE = {1.15, 1.05, 0.95, 0.85};

    /**
     * What's left of a four-day match's last day's crowd when neither side can win, and only a draw is played out.
     */
    static final double DEAD_LAST_DAY = 0.5;

    /** How much bigger a one-day event's crowd is in the evening under floodlights. */
    private static final double UNDER_LIGHTS = 1.15;

    /**
     * How much bigger the crowd is for an event of several days played into the evening, as people can come after work
     * to what is otherwise on while they're at it.
     */
    private static final double MULTI_DAY_UNDER_LIGHTS = 1.35;

    private AttendanceModel() {
    }

    /**
     * @return the crowd, drawing once from {@code random} even when nobody comes, so that a washout doesn't change the
     * crowds drawn after it
     */
    public static Attendance attendance(MatchDay match, RandomGenerator random) {
        double noise = 1 - NOISE + 2 * NOISE * random.nextDouble();
        int demand = (int) Math.round(expectedDemand(match) * noise);
        return new Attendance(demand, Math.min(demand, match.capacity()), match.capacity());
    }

    /**
     * @return how many would want to come, before chance and the size of the ground: the people interested in the
     * match, each of whom pays the price with {@link #buyingChance}
     */
    public static double expectedDemand(MatchDay match) {
        if (match.washedOut()) {
            return 0;
        }
        double core = match.neutralVenue()
                ? 0.6 * (core(match.home()) + core(match.away()))
                : core(match.home());
        double demand = core * formatFactor(match) * dayFactor(match) * weatherFactor(match)
                * buyingChance(match.ticketPrice(), fairPrice(match)) / BUY_AT_GOING_PRICE
                * (1 + 0.07 * match.rivalry());
        if (!match.neutralVenue()) {
            demand *= opponentPull(match.home(), match.away());
        }
        if (match.cup()) {
            demand *= 1.1;
        }
        if (match.floodlights()) {
            demand *= match.format().traits().multiDay() ? MULTI_DAY_UNDER_LIGHTS : UNDER_LIGHTS;
        }
        return demand;
    }

    /**
     * The price each would-be spectator will go to varies, spread as a logistic curve about the going one: nearly
     * everyone interested in a match pays a little, and hardly anyone pays several times what's usual.
     *
     * @return the chance that one of those interested in a match buys a ticket at a price
     */
    public static double buyingChance(long price, long goingPrice) {
        double odds = BUY_AT_GOING_PRICE / (1 - BUY_AT_GOING_PRICE)
                * Math.exp(-PRICE_SENSITIVITY * ((double) Math.max(1, price) / goingPrice - 1));
        return odds / (1 + odds);
    }

    /**
     * @return the chance that the day sells out, given the chance in how many turn up
     */
    public static double sellOutChance(MatchDay match) {
        double expected = expectedDemand(match);
        return expected <= 0 || match.capacity() <= 0 ? 0
                : Math.clamp((1 + NOISE - match.capacity() / expected) / (2 * NOISE), 0, 1);
    }

    /**
     * @param perHead what each spectator is worth besides the ticket
     * @return the price within the range that the day is expected to take the most at, the cheapest of them if level
     */
    public static long bestPrice(MatchDay day, double perHead, long cheapest, long dearest) {
        long best = cheapest;
        double most = -1;
        for (long price = cheapest; price <= dearest; price++) {
            double taken = Math.min(day.capacity(), expectedDemand(day.withTicketPrice(price))) * (price + perHead);
            if (taken > most) {
                most = taken;
                best = price;
            }
        }
        return best;
    }

    /**
     * @return the day of a format that prices are judged by, the format's {@link CompetitionFormat.Traits#pricedOn}:
     * in cricket a Saturday T20, a Sunday one-day match, and the first day of a four-day match in midweek, between a
     * club and one like it
     */
    public static MatchDay typicalDay(CompetitionFormat format, Support support, long price, int capacity) {
        MatchDay day = MatchDay.of(format, support, support, price, capacity);
        return day.withDay(format.traits().pricedOn(), false);
    }

    /**
     * @return the going price of a ticket for this match, which is what the home club's level charges, or the
     * visitors' at a neutral ground
     */
    public static long fairPrice(MatchDay match) {
        Support priced = match.neutralVenue() && match.away().tier() < match.home().tier()
                ? match.away() : match.home();
        return TicketPrices.usualPrice(priced.division(), match.format());
    }

    /**
     * @return the season memberships a club sells before the season
     */
    public static int members(Support support) {
        return (int) Math.round(core(support) * MEMBERS_PER_SPECTATOR);
    }

    /**
     * @return what a season's membership costs, which a club banks as {@code members * membershipPrice}
     */
    public static long membershipPrice(Support support) {
        // Priced at the yardstick format's tickets, in cricket limited-overs ones, as a membership always has been
        return TicketPrices.basePrice(support.division()) * TICKETS_PER_MEMBERSHIP;
    }

    private static double core(Support support) {
        return CROWD_PER_MILLION * Math.pow(support.people() / 1_000_000.0, CATCHMENT_EXPONENT)
                * support.popularity().factor() * support.crowdFactor();
    }

    /**
     * @return how many a format draws against a T20, on an ordinary day of it
     */
    public static double formatDraw(CompetitionFormat format) {
        return format.traits().crowdDraw();
    }

    private static double formatFactor(MatchDay match) {
        if (!match.format().traits().multiDay()) {
            return formatDraw(match.format());
        }
        double factor = formatDraw(match.format()) * FOUR_DAY_PROFILE[Math.min(match.dayOfMatch(), FOUR_DAY_PROFILE.length - 1)];
        return match.lastDay() && !match.resultPossible() ? factor * DEAD_LAST_DAY : factor;
    }

    private static double dayFactor(MatchDay match) {
        DayOfWeek day = match.day();
        double factor = switch (day) {
            case SATURDAY -> 1.2;
            case SUNDAY -> 1.15;
            case FRIDAY -> 1.05;
            case MONDAY, TUESDAY, WEDNESDAY, THURSDAY -> 0.9;
        };
        return match.holiday() ? factor * 1.2 : factor;
    }

    private static double weatherFactor(MatchDay match) {
        double sky = match.forecast() == Sky.CLEAR ? 1.1
                : match.forecast() == Sky.OVERCAST ? 0.85 : 1;
        return sky * (1 - 0.5 * match.rainChance());
    }

    /**
     * Visitors draw a crowd of their own, most of all when they're from higher up the pyramid than their hosts.
     */
    private static double opponentPull(Support home, Support away) {
        double pull = 1 + 0.25 * (away.popularity().factor() - 1);
        int above = home.tier() - away.tier();
        return above > 0 ? pull * (1 + 0.6 * above) : pull;
    }
}
