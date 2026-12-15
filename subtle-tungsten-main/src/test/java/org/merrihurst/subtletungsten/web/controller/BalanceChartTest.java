package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.commerce.CashForecast;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BalanceChartTest {

    private static List<CashForecast.Week> weeks(long... balances) {
        List<CashForecast.Week> weeks = new ArrayList<>();
        for (int i = 0; i < balances.length; i++) {
            weeks.add(new CashForecast.Week(10 + i, 0, 0, 0, 0, 0, 0, 0, 0, balances[i]));
        }
        return weeks;
    }

    @Test
    void aComfortableBalanceIsDrawnWithoutTheLimit() {
        BalanceChart chart = BalanceChart.of(weeks(400_000, 380_000, 350_000, 360_000), 200_000);
        assertNull(chart.limitY(), "the limit is far below, and drawing it would flatten the line");
        assertEquals(4, chart.weeks().size());
        assertEquals(1, chart.weeks().stream().filter(BalanceChart.Point::low).count());
        assertTrue(chart.weeks().stream().filter(BalanceChart.Point::low).findFirst().orElseThrow().title()
                .equals("Week 12: £350,000"));
        assertEquals("£0", chart.yTicks().getFirst().label(), "the axis starts at nought");
        assertTrue(chart.summary().contains("lowest £350,000 in week 12"), chart.summary());
    }

    @Test
    void anOverdrawnBalanceShowsHowNearTheLimitItComes() {
        BalanceChart chart = BalanceChart.of(weeks(50_000, -20_000, -90_000), 100_000);
        assertNotNull(chart.limitY());
        assertTrue(chart.limitY() > chart.zeroY(), "the limit is below nought, further down the chart");
        assertEquals(-4, chart.limitDy(), "with room, the limit's name is above its line");
        double lowest = chart.weeks().stream().mapToDouble(BalanceChart.Point::y).max().orElseThrow();
        assertTrue(lowest <= BalanceChart.HEIGHT - BalanceChart.BOTTOM && lowest >= BalanceChart.TOP);
    }

    @Test
    void aLimitCloseUnderNoughtHasItsNameBelowIt() {
        BalanceChart chart = BalanceChart.of(weeks(500_000, 5_000_000, 4_800_000), 400_000);
        assertNotNull(chart.limitY());
        assertTrue(chart.limitDy() > 0, "above, it would sit on the zero line");
    }

    @Test
    void theAxisSaysAmountsShortly() {
        assertEquals("£250k", BalanceChart.short_(250_000));
        assertEquals("-£1.5m", BalanceChart.short_(-1_500_000));
        assertEquals("£0", BalanceChart.short_(0));
        assertEquals(50_000, BalanceChart.step(180_000));
    }

    @Test
    void theWinterIsMarkedWhenTheForecastReachesIt() {
        List<CashForecast.Week> weeks = new ArrayList<>();
        for (int w = 20; w <= 40; w++) {
            weeks.add(new CashForecast.Week(w, 0, 0, 0, 0, 0, 0, 0, 0, 100_000));
        }
        assertNotNull(BalanceChart.of(weeks, 50_000).winterX());
        assertNull(BalanceChart.of(weeks.subList(0, 3), 50_000).winterX());
    }
}
