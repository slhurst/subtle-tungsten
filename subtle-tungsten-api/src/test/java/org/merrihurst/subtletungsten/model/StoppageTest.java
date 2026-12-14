package org.merrihurst.subtletungsten.model;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class StoppageTest {

    private static Stoppage rain(int from, int overs) {
        return new Stoppage(Stoppage.Cause.RAIN, from, overs);
    }

    @Test
    void playResumesWhenAStoppageEnds() {
        List<Stoppage> stoppages = List.of(rain(10, 5));
        assertEquals(9, Stoppage.playResumes(stoppages, 9));
        assertEquals(15, Stoppage.playResumes(stoppages, 10));
        assertEquals(15, Stoppage.playResumes(stoppages, 14));
        assertEquals(15, Stoppage.playResumes(stoppages, 15));
    }

    @Test
    void backToBackStoppagesRunTogether() {
        assertEquals(20, Stoppage.playResumes(List.of(rain(10, 5), new Stoppage(Stoppage.Cause.BAD_LIGHT, 15, 5)), 12));
    }

    @Test
    void aStoppageMustLoseTime() {
        assertThrows(IllegalArgumentException.class, () -> rain(0, 0));
        assertThrows(IllegalArgumentException.class, () -> rain(-1, 1));
        assertThrows(NullPointerException.class, () -> new Stoppage(null, 0, 1));
    }

    @Test
    void theWeathersStoppagesMustBeInOrderAndNotOverlap() {
        assertThrows(IllegalArgumentException.class,
                () -> MatchWeather.NEUTRAL.withStoppages(List.of(rain(10, 5), rain(14, 1))));
        assertEquals(2, MatchWeather.NEUTRAL.withStoppages(List.of(rain(10, 5), rain(15, 1))).stoppages().size());
    }

    @Test
    void neutralWeatherNeverStopsPlay() {
        assertEquals(List.of(), MatchWeather.NEUTRAL.stoppages());
    }

    /** Stoppages in order that don't overlap, some back to back and some gone before play gets to them. */
    private static List<Stoppage> stoppages(Random random) {
        List<Stoppage> stoppages = new ArrayList<>();
        int from = random.nextInt(40);
        for (int i = random.nextInt(5); i > 0; i--) {
            Stoppage stoppage = new Stoppage(Stoppage.Cause.RAIN, from, 1 + random.nextInt(25));
            stoppages.add(stoppage);
            from = stoppage.end() + (random.nextBoolean() ? 0 : random.nextInt(60));
        }
        return stoppages;
    }

    @Test
    void oversTakenTogetherLeaveTheTimeWhereTakingThemOneByOneDoes() {
        Random random = new Random(3);
        for (int trial = 0; trial < 2_000; trial++) {
            List<Stoppage> stoppages = stoppages(random);
            int start = random.nextInt(120);
            int overs = random.nextInt(200);
            int oneByOne = start;
            for (int over = 0; over < overs; over++) {
                oneByOne = Stoppage.playResumes(stoppages, oneByOne + 1);
            }

            assertEquals(oneByOne, Stoppage.elapsedAfter(stoppages, start, overs),
                    overs + " overs from " + start + " through " + stoppages);
        }
    }

    @Test
    void anOverThatAStoppageCouldHoldUpIsNotQuiet() {
        List<Stoppage> rain = List.of(new Stoppage(Stoppage.Cause.RAIN, 10, 5));

        assertEquals(9, Stoppage.quietOvers(rain, 0), "the tenth over would end as the rain starts");
        assertEquals(0, Stoppage.quietOvers(rain, 9));
        assertEquals(0, Stoppage.quietOvers(rain, 12), "the players are off");
        assertEquals(Integer.MAX_VALUE, Stoppage.quietOvers(rain, 15), "it has passed");
        assertEquals(Integer.MAX_VALUE, Stoppage.quietOvers(List.of(), 0));
    }
}
