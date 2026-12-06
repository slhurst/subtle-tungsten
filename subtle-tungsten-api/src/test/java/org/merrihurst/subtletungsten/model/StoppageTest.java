package org.merrihurst.subtletungsten.model;

import org.junit.jupiter.api.Test;

import java.util.List;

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
}
