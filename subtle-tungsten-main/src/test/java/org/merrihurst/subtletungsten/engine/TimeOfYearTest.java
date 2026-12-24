package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.pitch.Groundsperson;
import org.merrihurst.subtletungsten.model.pitch.PitchRequest;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.function.ToDoubleFunction;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TimeOfYearTest {
    private static final int DRAWS = 20_000;
    private static final List<TimeOfYear> MONTHS = Arrays.stream(TimeOfYear.values())
            .filter(t -> t != TimeOfYear.UNKNOWN).toList();

    private static double mean(ToDoubleFunction<TimeOfYear> chance) {
        return MONTHS.stream().mapToDouble(chance).average().orElseThrow();
    }

    @Test
    void theSeasonRunsFromAprilToSeptember() {
        List<TimeOfYear> weeks = IntStream.rangeClosed(1, SeasonCalendar.WEEKS).mapToObj(TimeOfYear::ofWeek).toList();
        assertEquals(MONTHS, weeks.stream().distinct().toList());
        assertEquals(TimeOfYear.APRIL, weeks.getFirst());
        assertEquals(TimeOfYear.SEPTEMBER, weeks.getLast());
        assertThrows(IllegalArgumentException.class, () -> TimeOfYear.ofWeek(0));
        assertThrows(IllegalArgumentException.class, () -> TimeOfYear.ofWeek(SeasonCalendar.WEEKS + 1));
    }

    @Test
    void aWholeSeasonAveragesToTheUsualConditions() {
        assertEquals(WeatherForecast.CLEAR, mean(TimeOfYear::clear), 1e-9);
        assertEquals(WeatherForecast.OVERCAST, mean(TimeOfYear::overcast), 1e-9);
        assertEquals(1, mean(TimeOfYear::dewFactor), 1e-9);
        for (PitchType type : PitchType.values()) {
            assertEquals(TimeOfYear.UNKNOWN.chance(type), mean(t -> t.chance(type)), 1e-9, type.toString());
            assertEquals(0, mean(t -> t.shift(type)), 1e-9, type.toString());
        }
        assertEquals(0, mean(TimeOfYear::seamLean), 1e-9);
        // Overs lost to bad light: how likely it is, given the month's skies, by how long it lasts
        assertEquals(light(TimeOfYear.UNKNOWN), mean(TimeOfYearTest::light), 0.05 * light(TimeOfYear.UNKNOWN));
    }

    private static double light(TimeOfYear time) {
        double cloudy = 1 - time.clear() - time.overcast();
        double chance = cloudy * RainForecast.CLOUDY_BAD_LIGHT + time.overcast() * RainForecast.OVERCAST_BAD_LIGHT;
        return chance * time.badLightFactor() * (time.mostLostToLight() + 1) / 2;
    }

    @Test
    void noTimeOfYearDrawsAsBefore() {
        for (int seed = 0; seed < 200; seed++) {
            for (MatchType type : List.of(MatchType.FOUR_DAY, MatchType.TWENTY_OVER)) {
                assertEquals(WeatherForecast.draw(type, new SplittableRandom(seed)),
                        WeatherForecast.draw(type, TimeOfYear.UNKNOWN, new SplittableRandom(seed)));
            }
        }
        for (PitchType type : PitchType.values()) {
            assertEquals(0, TimeOfYear.UNKNOWN.shift(type));
        }
        assertEquals(RainForecast.MOST_LOST_TO_LIGHT, TimeOfYear.UNKNOWN.mostLostToLight());
        assertEquals(1, TimeOfYear.UNKNOWN.badLightCost());
    }

    @Test
    void theTimeOfYearMovesNoDraw() {
        for (int seed = 0; seed < 200; seed++) {
            SplittableRandom april = new SplittableRandom(seed);
            SplittableRandom usual = new SplittableRandom(seed);
            WeatherForecast.draw(MatchType.FOUR_DAY, TimeOfYear.APRIL, april);
            WeatherForecast.draw(MatchType.FOUR_DAY, usual);
            assertEquals(usual.nextLong(), april.nextLong());
        }
    }

    @Test
    void aprilIsWetterAndCloudierThanJuly() {
        assertTrue(oversLost(TimeOfYear.APRIL, Stoppage.Cause.RAIN)
                > 1.3 * oversLost(TimeOfYear.JULY, Stoppage.Cause.RAIN));
        assertTrue(share(TimeOfYear.APRIL, Weather.Sky.OVERCAST) > 2 * share(TimeOfYear.JULY, Weather.Sky.OVERCAST));
    }

    @Test
    void septembersLightGoesEarliest() {
        double september = oversLost(TimeOfYear.SEPTEMBER, Stoppage.Cause.BAD_LIGHT);
        assertTrue(september > 1.5 * oversLost(TimeOfYear.UNKNOWN, Stoppage.Cause.BAD_LIGHT));
        assertTrue(september > 4 * oversLost(TimeOfYear.JUNE, Stoppage.Cause.BAD_LIGHT));
    }

    private static List<MatchWeather> weather(TimeOfYear time) {
        SplittableRandom random = new SplittableRandom(5);
        RainForecast rain = new RainForecast();
        return IntStream.range(0, DRAWS).mapToObj(_ -> rain.addTo(
                WeatherForecast.draw(MatchType.FOUR_DAY, time, random), MatchType.FOUR_DAY, time, random)).toList();
    }

    private static double share(TimeOfYear time, Weather.Sky sky) {
        return weather(time).stream().filter(w -> w.skyOn(1) == sky).count() / (double) DRAWS;
    }

    private static double oversLost(TimeOfYear time, Stoppage.Cause cause) {
        return weather(time).stream().flatMap(w -> w.stoppages().stream()).filter(s -> s.cause() == cause)
                .mapToInt(Stoppage::overs).sum() / (double) DRAWS;
    }

    @Test
    void springPitchesAreGreenAndLateOnesTurn() {
        for (PitchType leaning : PitchType.values()) {
            assertTrue(pitches(TimeOfYear.APRIL, leaning, PitchType.GREEN_SEAMER)
                    > pitches(TimeOfYear.AUGUST, leaning, PitchType.GREEN_SEAMER) + 0.1, leaning.toString());
            assertTrue(pitches(TimeOfYear.SEPTEMBER, leaning, PitchType.DUSTBOWL)
                    > pitches(TimeOfYear.APRIL, leaning, PitchType.DUSTBOWL) + 0.05, leaning.toString());
            assertTrue(pitches(TimeOfYear.JULY, leaning, PitchType.ROAD)
                    > pitches(TimeOfYear.APRIL, leaning, PitchType.ROAD) + 0.05, leaning.toString());
        }
    }

    private static double pitches(TimeOfYear time, PitchType leaning, PitchType type) {
        SplittableRandom random = new SplittableRandom(9);
        return IntStream.range(0, DRAWS).filter(_ -> PitchPreparation.draw(leaning, Groundkeeping.STANDARD, time,
                random).type() == type).count() / (double) DRAWS;
    }

    @Test
    void aSeasonsPitchesAreAboutAsManyOfEachAsBefore() {
        for (PitchType leaning : PitchType.values()) {
            for (PitchType type : PitchType.values()) {
                assertEquals(pitches(TimeOfYear.UNKNOWN, leaning, type), mean(t -> pitches(t, leaning, type)), 0.025,
                        type + " at a ground that leans to " + leaning);
            }
        }
    }

    @Test
    void aDustbowlIsHardToPrepareInAprilAndEasyInSeptember() {
        Groundsperson person = new Groundsperson(1, "Groundsperson", 40, 60, Optional.empty(),
                Groundsperson.PitchRecord.NONE);
        double usual = PitchPreparation.chance(PitchType.DUSTBOWL, PitchType.BALANCED, person);
        double april = PitchPreparation.chance(PitchType.DUSTBOWL, PitchType.BALANCED, person, TimeOfYear.APRIL);
        assertTrue(april < usual);
        assertTrue(PitchPreparation.chance(PitchType.DUSTBOWL, PitchType.BALANCED, person, TimeOfYear.SEPTEMBER)
                > usual);
        assertTrue(TimeOfYear.APRIL.hinders(PitchType.DUSTBOWL) && TimeOfYear.APRIL.helps(PitchType.GREEN_SEAMER));

        SplittableRandom random = new SplittableRandom(3);
        double given = IntStream.range(0, DRAWS).filter(_ -> PitchPreparation.draw(PitchType.BALANCED,
                PitchRequest.of(PitchType.DUSTBOWL), person, Groundkeeping.STANDARD, TimeOfYear.APRIL, random).type()
                == PitchType.DUSTBOWL).count() / (double) DRAWS;
        double anyway = pitches(TimeOfYear.APRIL, PitchType.BALANCED, PitchType.DUSTBOWL);
        assertEquals(april + (1 - april) * anyway, given, 0.015);
    }

    @Test
    void theSelectorsLeanTheWayThePitchesDo() {
        for (TimeOfYear month : MONTHS) {
            double greener = month.chance(PitchType.GREEN_SEAMER) - month.chance(PitchType.DUSTBOWL);
            if (month.seamLean() != 0) {
                assertEquals(Math.signum(greener), Math.signum(month.seamLean()), month.toString());
            }
        }
    }

    @Test
    void everyChanceStaysBetweenNoneAndCertain() {
        for (TimeOfYear time : TimeOfYear.values()) {
            for (PitchType type : PitchType.values()) {
                double trueToLeaning = PitchPreparation.TRUE_TO_LEANING + time.shift(type);
                assertTrue(trueToLeaning > 0 && trueToLeaning < 1, time + " " + type);
                assertTrue(time.chance(type) > 0 && time.chance(type) < 1, time + " " + type);
                assertTrue(PitchPreparation.BASE_CHANCE + time.shift(type) > 0, time + " " + type);
            }
        }
    }

    @Test
    void thePagesSayWhichPitchesAMonthHelps() {
        assertEquals(List.of(TimeOfYear.APRIL, TimeOfYear.MAY), helping(PitchType.GREEN_SEAMER));
        assertEquals(List.of(TimeOfYear.JULY), helping(PitchType.ROAD));
        assertEquals(List.of(TimeOfYear.AUGUST, TimeOfYear.SEPTEMBER), helping(PitchType.DUSTBOWL));
    }

    private static List<TimeOfYear> helping(PitchType type) {
        return Arrays.stream(TimeOfYear.values()).filter(t -> t.helps(type)).toList();
    }

    @Test
    void eachMonthIsDescribed() {
        assertTrue(TimeOfYear.APRIL.describe().startsWith("April is "));
        MONTHS.forEach(t -> assertTrue(t.describe().endsWith("."), t.toString()));
        assertThrows(IllegalStateException.class, TimeOfYear.UNKNOWN::describe);
    }
}
