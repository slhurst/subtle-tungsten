package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;

import java.time.DayOfWeek;
import java.util.Objects;

/**
 * Everything that decides one day's crowd. Start with {@link #of} and change what's needed with the {@code with}
 * methods.
 *
 * @param rivalry        the strength of the clubs' rivalry, from 1 to 10, or 0 if they have none
 * @param cup            whether it's a cup tie
 * @param neutralVenue   whether neither side is at home
 * @param holiday        whether it falls on a holiday weekend
 * @param dayOfMatch     which day of a four-day match it is, from 0
 * @param lastDay        whether it's the last day of a four-day match
 * @param resultPossible whether either side can still win, which only matters on the last day
 * @param forecast       what the sky is forecast to do
 * @param rainChance     the forecast chance of rain, from 0 to 1
 * @param washedOut      whether rain stops any play, which takes the gate with it
 * @param ticketPrice    in pounds
 * @param capacity       the open seats
 */
public record MatchDay(CompetitionFormat format, Support home, Support away, int rivalry, boolean cup,
                       boolean neutralVenue, DayOfWeek day, boolean holiday, int dayOfMatch, boolean lastDay,
                       boolean resultPossible, Weather.Sky forecast, double rainChance, boolean washedOut, long ticketPrice, int capacity,
                       boolean floodlights) {

    public MatchDay {
        Objects.requireNonNull(format, "format");
        Objects.requireNonNull(home, "home");
        Objects.requireNonNull(away, "away");
        Objects.requireNonNull(day, "day");
        Objects.requireNonNull(forecast, "forecast");
        if (dayOfMatch < 0) {
            throw new IllegalArgumentException("A match's days count from 0, not " + dayOfMatch);
        }
    }

    /**
     * @return an ordinary day in the format's usual slot, dry and under cloud, between clubs that aren't rivals
     */
    public static MatchDay of(CompetitionFormat format, Support home, Support away, long ticketPrice, int capacity) {
        DayOfWeek usual = switch (format) {
            case FOUR_DAY -> DayOfWeek.TUESDAY;
            case ONE_DAY -> DayOfWeek.SUNDAY;
            case T20 -> DayOfWeek.FRIDAY;
        };
        return new MatchDay(format, home, away, 0, false, false, usual, false, 0, false, true, Weather.Sky.CLOUDY,
                0, false, ticketPrice, capacity, false);
    }

    public MatchDay withRivalry(int strength) {
        return new MatchDay(format, home, away, strength, cup, neutralVenue, day, holiday, dayOfMatch, lastDay,
                resultPossible, forecast, rainChance, washedOut, ticketPrice, capacity, floodlights);
    }

    public MatchDay asCupTie(boolean neutral) {
        return new MatchDay(format, home, away, rivalry, true, neutral, day, holiday, dayOfMatch, lastDay,
                resultPossible, forecast, rainChance, washedOut, ticketPrice, capacity, floodlights);
    }

    public MatchDay withDay(DayOfWeek newDay, boolean newHoliday) {
        return new MatchDay(format, home, away, rivalry, cup, neutralVenue, newDay, newHoliday, dayOfMatch, lastDay,
                resultPossible, forecast, rainChance, washedOut, ticketPrice, capacity, floodlights);
    }

    public MatchDay withDayOfMatch(int index) {
        return new MatchDay(format, home, away, rivalry, cup, neutralVenue, day, holiday, index, lastDay,
                resultPossible, forecast, rainChance, washedOut, ticketPrice, capacity, floodlights);
    }

    public MatchDay asLastDay(boolean possible) {
        return new MatchDay(format, home, away, rivalry, cup, neutralVenue, day, holiday, dayOfMatch, true, possible,
                forecast, rainChance, washedOut, ticketPrice, capacity, floodlights);
    }

    public MatchDay withWeather(Weather.Sky sky, double chance, boolean lost) {
        return new MatchDay(format, home, away, rivalry, cup, neutralVenue, day, holiday, dayOfMatch, lastDay,
                resultPossible, sky, chance, lost, ticketPrice, capacity, floodlights);
    }

    public MatchDay withTicketPrice(long price) {
        return new MatchDay(format, home, away, rivalry, cup, neutralVenue, day, holiday, dayOfMatch, lastDay,
                resultPossible, forecast, rainChance, washedOut, price, capacity, floodlights);
    }

    public MatchDay withFloodlights(boolean lit) {
        return new MatchDay(format, home, away, rivalry, cup, neutralVenue, day, holiday, dayOfMatch, lastDay,
                resultPossible, forecast, rainChance, washedOut, ticketPrice, capacity, lit);
    }
}
