package org.merrihurst.subtletungsten.simulate;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.engine.WindForecast;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The wind helps as much one way as it hinders the other, so over many matches, each with a wind of its own, everything
 * the reports measure must come out as it does in a calm.
 */
@Slow
@SpringBootTest
class WindCalibrationTest {

    private static final Team SOUTH_AFRICA = InningsSimulatorDeterminismTest.SOUTH_AFRICA;
    private static final Team ENGLAND = InningsSimulatorDeterminismTest.ENGLAND;

    @Autowired
    InningsSimulator inningsSimulator;

    @Test
    void windsAverageOutOverManyInnings() throws ExecutionException, InterruptedException {
        for (MatchType type : List.of(MatchType.TWENTY_OVER, MatchType.FIFTY_OVER, MatchType.TEST)) {
            int innings = type == MatchType.TWENTY_OVER ? 4000 : type == MatchType.FIFTY_OVER ? 2000 : 1000;
            CalibrationReport calm = inningsSimulator.detailedAnalysis(innings, type, SOUTH_AFRICA, ENGLAND).report();
            CalibrationReport windy = inningsSimulator.inTheWind()
                    .detailedAnalysis(innings, type, SOUTH_AFRICA, ENGLAND).report();
            compare(type + " innings", calm.measures(), windy.measures());
            double calmSixes = sixes(calm);
            double windySixes = sixes(windy);
            System.out.printf("WIND %s sixes per innings: calm %.3f, windy %.3f%n", type, calmSixes, windySixes);
            assertEquals(calmSixes, windySixes, 0.08 * calmSixes + 0.05, type + " sixes");
        }
    }

    /** How many Tests are played, and how many of them are held at once, as each is a lot of overs. */
    private static final int TESTS = 3000;
    private static final int BATCH = 250;

    /**
     * The wind makes the later innings of a Test up to 2% harder against the first than in a calm (docs/wind.md has
     * why), which must still leave them on target. Chance moves the second innings' figure by about 0.02 in 1,000 Tests
     * and 0.01 in 3,000, and in the wind it's about 0.035 above the least it may be, so it takes this many to judge.
     */
    @Test
    void windyTestsAreOnTarget() {
        assertTestsAreOnTarget(SOUTH_AFRICA, ENGLAND, Category.MEN);
    }

    @Test
    void womensWindyTestsAreOnTarget() {
        assertTestsAreOnTarget(WomensSides.of(SOUTH_AFRICA), WomensSides.of(ENGLAND), Category.WOMEN);
    }

    private static void assertTestsAreOnTarget(Team one, Team other, Category category) {
        List<MatchCalibration> batches = new ArrayList<>();
        for (int first = 1; first <= TESTS; first += BATCH) {
            batches.add(MatchCalibration.of(MatchType.TEST, IntStream.range(first, first + BATCH).parallel()
                    .mapToObj(seed -> windyTest(one, other, seed, category)).toList()));
        }
        for (CalibrationReport.Measure measure : together(batches).measures()) {
            System.out.printf("WIND %s Test match %s: windy %.3f (%s to %s)%n", category, measure.name(), measure.value(),
                    measure.low(), measure.high());
            assertTrue(measure.onTarget(), measure.toString());
        }
    }

    /** The sides take turns to bat first, as {@link InningsSimulator#matchAnalysis} has them. */
    private static List<Innings> windyTest(Team one, Team other, int seed, Category category) {
        boolean odd = seed % 2 != 0;
        return InningsSimulator.playMatch(odd ? one : other, odd ? other : one, seed, MatchType.TEST, category,
                MatchWeather.NEUTRAL.withWinds(WindForecast.forMatch(MatchType.TEST, seed)));
    }

    private static MatchCalibration together(List<MatchCalibration> batches) {
        List<MatchCalibration.Place> places = IntStream.rangeClosed(1, 4)
                .mapToObj(number -> batches.stream().flatMap(b -> b.byPlace().stream())
                        .filter(place -> place.number() == number).reduce(WindCalibrationTest::plus).orElseThrow())
                .toList();
        return new MatchCalibration(MatchType.TEST, TESTS, places);
    }

    private static MatchCalibration.Place plus(MatchCalibration.Place a, MatchCalibration.Place b) {
        Map<WicketType, Integer> dismissals = new HashMap<>(a.dismissals());
        b.dismissals().forEach((type, count) -> dismissals.merge(type, count, Integer::sum));
        return new MatchCalibration.Place(a.number(), a.innings() + b.innings(), a.runs() + b.runs(),
                a.balls() + b.balls(), dismissals, a.spinWickets() + b.spinWickets(), a.wickets() + b.wickets());
    }

    private static double sixes(CalibrationReport report) {
        int innings = report.byBoundary().values().stream().mapToInt(CalibrationReport.AtGrounds::innings).sum();
        return (double) report.byBoundary().values().stream().mapToInt(CalibrationReport.AtGrounds::sixes).sum()
                / innings;
    }

    /**
     * A windy figure may differ from the calm one by chance, but may not leave a target the calm one is on. A few are
     * off target in a calm too, as the detailed mode's grounds and pitches aren't what the targets were set for.
     */
    private static void compare(String what, List<CalibrationReport.Measure> calm,
                                List<CalibrationReport.Measure> windy) {
        for (int i = 0; i < calm.size(); i++) {
            CalibrationReport.Measure before = calm.get(i);
            CalibrationReport.Measure after = windy.get(i);
            System.out.printf("WIND %s %s: calm %.3f, windy %.3f (%s to %s)%n", what, before.name(), before.value(),
                    after.value(), before.low(), before.high());
            assertTrue(!before.onTarget() || after.onTarget(),
                    what + ": " + before + " in a calm, " + after + " in the wind");
        }
    }
}
