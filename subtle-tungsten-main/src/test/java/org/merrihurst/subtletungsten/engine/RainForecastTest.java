package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.players.Teams;

import java.util.Collections;
import java.util.List;
import java.util.SplittableRandom;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class RainForecastTest {

    private static final int MATCHES = 20_000;

    private final RainForecast rain = new RainForecast();

    private static MatchWeather sky(Weather.Sky sky, MatchType type) {
        return new MatchWeather(Collections.nCopies(type.isMultiDay() ? type.getDays() : 1, sky), false);
    }

    private List<MatchWeather> draws(Weather.Sky sky, MatchType type) {
        SplittableRandom random = new SplittableRandom(7);
        return IntStream.range(0, MATCHES).mapToObj(_ -> rain.addTo(sky(sky, type), type, random)).toList();
    }

    @Test
    void clearSkiesNeverStopPlay() {
        for (MatchType type : MatchType.values()) {
            assertTrue(draws(Weather.Sky.CLEAR, type).stream().allMatch(w -> w.stoppages().isEmpty()));
        }
    }

    @Test
    void theSkiesAndDewAreKept() {
        MatchWeather weather = new MatchWeather(List.of(Weather.Sky.OVERCAST), true);
        MatchWeather drawn = rain.addTo(weather, MatchType.TWENTY_OVER, new SplittableRandom(1));
        assertEquals(weather.skies(), drawn.skies());
        assertTrue(drawn.dew());
    }

    @Test
    void overcastTestsLoseMoreTimeThanCloudyOnes() {
        assertTrue(oversLost(Weather.Sky.OVERCAST) > 2 * oversLost(Weather.Sky.CLOUDY));
        assertTrue(oversLost(Weather.Sky.CLOUDY) > 0);
    }

    private double oversLost(Weather.Sky sky) {
        return draws(sky, MatchType.TEST).stream()
                .mapToInt(w -> w.stoppages().stream().mapToInt(Stoppage::overs).sum()).average().orElseThrow();
    }

    @Test
    void aTestsStoppagesNeverRunPastTheirDay() {
        int perDay = MatchType.TEST.getOversPerDay();
        for (MatchWeather weather : draws(Weather.Sky.OVERCAST, MatchType.TEST)) {
            for (Stoppage stoppage : weather.stoppages()) {
                assertEquals(stoppage.from() / perDay, (stoppage.end() - 1) / perDay, stoppage.toString());
                assertTrue(stoppage.end() <= MatchType.TEST.getDays() * perDay);
                if (stoppage.cause() == Stoppage.Cause.BAD_LIGHT) {
                    assertEquals(0, stoppage.end() % perDay, "bad light closes the day");
                    assertTrue(stoppage.overs() <= RainForecast.MOST_LOST_TO_LIGHT);
                }
            }
        }
    }

    @Test
    void aLimitedOversMatchIsOnlyDelayedAndLeavesEnoughForAResult() {
        for (MatchType type : List.of(MatchType.TWENTY_OVER, MatchType.FIFTY_OVER)) {
            List<MatchWeather> delayed = draws(Weather.Sky.OVERCAST, type).stream()
                    .filter(w -> !w.stoppages().isEmpty()).toList();
            assertEquals(RainForecast.OVERCAST_DELAY, delayed.size() / (double) MATCHES, 0.02);
            for (MatchWeather weather : delayed) {
                Stoppage delay = weather.stoppages().getFirst();
                assertEquals(1, weather.stoppages().size());
                assertEquals(0, delay.from());
                assertEquals(Stoppage.Cause.RAIN, delay.cause());
                assertTrue(type.getMaxOvers() - delay.overs() >= type.fewestOvers());
            }
        }
    }

    private List<MatchWeather> inPlay(Weather.Sky sky, MatchType type) {
        SplittableRandom random = new SplittableRandom(7);
        return IntStream.range(0, MATCHES)
                .mapToObj(_ -> rain.addInPlay(rain.addTo(sky(sky, type), type, random), type, random))
                .toList();
    }

    @Test
    void onlyALimitedOversFixtureUnderCloudHasRainInPlay() {
        assertTrue(inPlay(Weather.Sky.CLEAR, MatchType.FIFTY_OVER).stream().allMatch(w -> w.stoppages().isEmpty()));
        MatchWeather test = sky(Weather.Sky.OVERCAST, MatchType.TEST);
        assertSame(test, rain.addInPlay(test, MatchType.TEST, new SplittableRandom(1)));
    }

    @Test
    void rainInPlayCanWashAFixtureOutOrStopIt() {
        for (MatchType type : List.of(MatchType.FIFTY_OVER, MatchType.TWENTY_OVER)) {
            List<MatchWeather> draws = inPlay(Weather.Sky.OVERCAST, type);

            assertTrue(draws.stream().anyMatch(w -> w.stoppages()
                    .equals(List.of(new Stoppage(Stoppage.Cause.RAIN, 0, type.getMaxOvers())))));
            assertTrue(draws.stream().flatMap(w -> w.stoppages().stream()).anyMatch(s -> s.from() > 0));
        }
    }

    @Test
    void theForecastSaysHowMuchOfADayTheWeatherUsuallyTakes() {
        for (Weather.Sky sky : Weather.Sky.values()) {
            double drawn = oversLost(sky) / MatchType.TEST.getDays();
            assertEquals(drawn, RainForecast.expectedLoss(sky, MatchType.TEST.getOversPerDay(), 1), 1, sky.name());
        }
    }

    @Test
    void theForecastAllowsForTheTimeOfYearsLight() {
        for (TimeOfYear time : TimeOfYear.values()) {
            for (Weather.Sky sky : Weather.Sky.values()) {
                SplittableRandom random = new SplittableRandom(7);
                double drawn = IntStream.range(0, MATCHES)
                        .mapToObj(_ -> rain.addTo(sky(sky, MatchType.FOUR_DAY), MatchType.FOUR_DAY, time, random))
                        .mapToInt(w -> w.stoppages().stream().mapToInt(Stoppage::overs).sum()).average().orElseThrow();
                double expected = RainForecast.expectedLoss(sky, MatchType.FOUR_DAY.getOversPerDay(),
                        time.badLightCost());
                assertEquals(drawn / MatchType.FOUR_DAY.getDays(), expected, 1, time + " " + sky);
            }
        }
    }

    @Test
    void aDayNightMatchLosesNothingToBadLightInAnyMonth() {
        int perDay = MatchType.FOUR_DAY.getOversPerDay();
        for (TimeOfYear time : TimeOfYear.values()) {
            SplittableRandom random = new SplittableRandom(7);
            boolean drawn = false;
            for (int i = 0; i < 300; i++) {
                MatchWeather byDay = rain.addTo(new MatchWeather(List.of(Weather.Sky.OVERCAST), false, List.of(),
                        time.badLightCost()), MatchType.FOUR_DAY, time, random);
                MatchWeather lit = new Match(1, ImmutableList.of(), Teams.numbered("A", 1, "A"),
                        Teams.numbered("B", 2, "B"), MatchType.FOUR_DAY, null, byDay).withDayNight(true).weather();
                drawn |= byDay.stoppages().stream().anyMatch(s -> s.cause() == Stoppage.Cause.BAD_LIGHT);
                assertEquals(byDay.stoppages().stream().filter(s -> s.cause() == Stoppage.Cause.RAIN).toList(),
                        lit.stoppages(), time.name());
                assertEquals(RainForecast.OVERCAST_RAIN * perDay / 4,
                        RainForecast.expectedLoss(Weather.Sky.OVERCAST, perDay, lit.badLight()), 1e-9, time.name());
            }
            assertTrue(drawn, "bad light was there to be left out in " + time);
        }
    }
}
