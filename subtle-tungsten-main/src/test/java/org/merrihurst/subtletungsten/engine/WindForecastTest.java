package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Wind;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class WindForecastTest {

    @Test
    void aSeedAlwaysHasTheSameWind() {
        for (int seed = 0; seed < 50; seed++) {
            assertEquals(WindForecast.forMatch(MatchType.TEST, seed), WindForecast.forMatch(MatchType.TEST, seed));
            assertEquals(WindForecast.forMatch(MatchType.TEST, seed), WindForecast.forAttempt(MatchType.TEST, seed, 0));
        }
        assertTrue(IntStream.range(0, 20).anyMatch(seed -> !WindForecast.forMatch(MatchType.FIFTY_OVER, seed)
                .equals(WindForecast.forAttempt(MatchType.FIFTY_OVER, seed, 1))), "a reserve day has its own wind");
    }

    @Test
    void aboutAThirdOfMatchesAreCalmAndTheRestBlowEveryWay() {
        List<List<Wind>> matches = IntStream.range(0, 10_000)
                .mapToObj(seed -> WindForecast.forMatch(MatchType.TWENTY_OVER, seed)).toList();
        assertEquals(WindForecast.CALM, matches.stream().filter(List::isEmpty).count() / 10_000.0, 0.02);
        List<Wind> winds = matches.stream().flatMap(List::stream).toList();
        assertTrue(winds.stream().allMatch(w -> w.mph() >= WindForecast.LEAST_MPH && w.mph() <= WindForecast.MOST_MPH));
        assertEquals(WindForecast.MEAN_MPH, winds.stream().mapToDouble(Wind::mph).average().orElseThrow(), 0.5);
        // As likely to blow any way as any other, so that no end or side is favoured
        assertEquals(0, winds.stream().mapToDouble(w -> w.along(0)).average().orElseThrow(), 0.4);
        assertEquals(0, winds.stream().mapToDouble(w -> w.along(90)).average().orElseThrow(), 0.4);
    }

    @Test
    void theWindShiftsALittleFromDayToDay() {
        List<List<Wind>> tests = IntStream.range(0, 2_000).mapToObj(seed -> WindForecast.forMatch(MatchType.TEST, seed))
                .filter(winds -> !winds.isEmpty()).toList();
        double turned = tests.stream().mapToDouble(winds -> {
            assertEquals(MatchType.TEST.getDays(), winds.size());
            assertTrue(winds.stream().noneMatch(Wind::calm), "a windy match never drops to a calm");
            int round = Math.abs(winds.get(0).towards() - winds.get(1).towards());
            return Math.min(round, 360 - round);
        }).average().orElseThrow();
        assertTrue(turned > 10 && turned < 30, "turned " + turned);
    }
}
