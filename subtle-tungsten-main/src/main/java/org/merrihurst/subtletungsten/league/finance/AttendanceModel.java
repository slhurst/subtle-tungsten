package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;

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

    static final double PRICE_ELASTICITY = 1.2;

    /**
     * The most a day's crowd varies by chance, either way.
     */
    static final double NOISE = 0.08;

    /**
     * The members a club has for each of the people that would come to a County Championship T20.
     */
    static final double MEMBERS_PER_SPECTATOR = 0.25;

    /**
     * A season's membership costs as much as this many limited-overs tickets.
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
     * @return how many would want to come, before chance and the size of the ground
     */
    public static double expectedDemand(MatchDay match) {
        if (match.washedOut()) {
            return 0;
        }
        double core = match.neutralVenue()
                ? 0.6 * (core(match.home()) + core(match.away()))
                : core(match.home());
        double demand = core * formatFactor(match) * dayFactor(match) * weatherFactor(match)
                * Math.pow((double) Math.max(1, match.ticketPrice()) / fairPrice(match), -PRICE_ELASTICITY)
                * (1 + 0.07 * match.rivalry());
        if (!match.neutralVenue()) {
            demand *= opponentPull(match.home(), match.away());
        }
        if (match.cup()) {
            demand *= 1.1;
        }
        if (match.floodlights() && match.format() != CompetitionFormat.FOUR_DAY) {
            demand *= 1.15;
        }
        return demand;
    }

    /**
     * @return the going price of a ticket for this match, which is what the home club's level charges, or the
     * visitors' at a neutral ground
     */
    public static long fairPrice(MatchDay match) {
        Support priced = match.neutralVenue() && match.away().tier() < match.home().tier()
                ? match.away() : match.home();
        return TicketPrices.usual(priced.division()).price(match.format());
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
        // Priced at limited-overs tickets, as a membership always has been
        return TicketPrices.usual(support.division()).t20() * TICKETS_PER_MEMBERSHIP;
    }

    private static double core(Support support) {
        return CROWD_PER_MILLION * Math.pow(support.people() / 1_000_000.0, CATCHMENT_EXPONENT)
                * support.popularity().factor() * support.crowdFactor();
    }

    /**
     * @return how many a format draws against a T20, on an ordinary day of it
     */
    public static double formatDraw(CompetitionFormat format) {
        return switch (format) {
            case T20 -> 1;
            case ONE_DAY -> 0.7;
            case FOUR_DAY -> 0.25;
        };
    }

    private static double formatFactor(MatchDay match) {
        return switch (match.format()) {
            case T20, ONE_DAY -> formatDraw(match.format());
            case FOUR_DAY -> {
                double factor = formatDraw(CompetitionFormat.FOUR_DAY) * FOUR_DAY_PROFILE[Math.min(match.dayOfMatch(), FOUR_DAY_PROFILE.length - 1)];
                yield match.lastDay() && !match.resultPossible() ? factor * DEAD_LAST_DAY : factor;
            }
        };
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
        double sky = match.forecast() == Weather.Sky.CLEAR ? 1.1
                : match.forecast() == Weather.Sky.OVERCAST ? 0.85 : 1;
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
