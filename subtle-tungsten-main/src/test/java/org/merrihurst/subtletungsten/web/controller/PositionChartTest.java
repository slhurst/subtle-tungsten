package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Tables;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class PositionChartTest {

    @Test
    void firstPlaceIsAtTheTopAndLastAtTheBottom() {
        PositionChart chart = PositionChart.of("Hull", List.of(new Tables.WeekPosition(1, 12, 0),
                new Tables.WeekPosition(2, 1, 1), new Tables.WeekPosition(3, 4, 20)), 12);
        assertEquals(PositionChart.HEIGHT - PositionChart.BOTTOM, chart.weeks().get(0).y());
        assertEquals(PositionChart.TOP, chart.weeks().get(1).y());
        assertEquals("Week 2: 1st, 1 point", chart.weeks().get(1).title());
        assertTrue(chart.weeks().get(2).latest());
        assertFalse(chart.weeks().get(1).latest());
        assertEquals("1st", chart.yTicks().getFirst().label());
        assertEquals("12th", chart.yTicks().getLast().label());
        assertEquals("Hull were 12th of 12 in week 1 and are 4th in week 3, their highest 1st in week 2.",
                chart.summary());
    }

    @Test
    void oneWeekIsAPointWithAShortSentence() {
        PositionChart chart = PositionChart.of("Hull", List.of(new Tables.WeekPosition(1, 3, 16)), 20);
        assertEquals(PositionChart.LEFT, chart.weeks().getFirst().x());
        assertEquals("Hull are 3rd of 20 in week 1.", chart.summary());
        assertEquals(1, chart.xTicks().size());
    }

    @Test
    void aLongSeasonLabelsEveryFourthWeek() {
        PositionChart chart = PositionChart.of("Hull", IntStream.rangeClosed(1, 24)
                .mapToObj(week -> new Tables.WeekPosition(week, 2, week)).toList(), 18);
        assertEquals(6, chart.xTicks().size());
    }
}
