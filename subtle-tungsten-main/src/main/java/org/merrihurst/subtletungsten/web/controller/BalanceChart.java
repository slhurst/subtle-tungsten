package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.commerce.CashForecast;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The bank balance the forecast expects, week by week, as a line drawn on the server: the page's template writes the
 * SVG from these numbers, so it shows without scripts and nothing but numbers reaches the markup. The table under it
 * stays the way to read the figures exactly; the chart is for seeing at a glance when the money runs low.
 * <p>
 * One series, so no legend: the zero line and the administration limit are labelled where they're drawn.
 *
 * @param points    the line, as an SVG polyline's points
 * @param area      the same line closed down to zero, shaded beneath it
 * @param weeks     each week's point, with what it says on hover
 * @param yTicks    the balance gridlines
 * @param xTicks    the week labels
 * @param zeroY     where nought is
 * @param limitY    where the administration limit is, if the balance comes near enough to it to draw, or {@code null}
 * @param limitDy   where the limit's label goes from its line: above it, unless that would put it on the zero line
 * @param winterX   where the season gives way to the winter, if the forecast reaches it, or {@code null}
 * @param summary   the chart in words, for a screen reader
 */
record BalanceChart(String points, String area, List<Point> weeks, List<Tick> yTicks, List<Tick> xTicks,
                    double zeroY, Double limitY, int limitDy, Double winterX, String summary) {

    static final int WIDTH = 640;
    static final int HEIGHT = 180;
    static final int LEFT = 72;
    static final int RIGHT = 12;
    static final int TOP = 10;
    static final int BOTTOM = 26;
    /** The height a label needs between two lines. */
    private static final int LABEL_ROOM = 14;

    /**
     * A week's point on the line.
     *
     * @param low whether it's the lowest, which is marked
     */
    record Point(double x, double y, String title, boolean low) {
    }

    /**
     * A labelled place on an axis.
     */
    record Tick(double at, String label) {
    }

    /**
     * @param weeks     the forecast, in order, never empty
     * @param overdraft how far the club can be overdrawn before administration
     */
    static BalanceChart of(List<CashForecast.Week> weeks, long overdraft) {
        long min = weeks.stream().mapToLong(CashForecast.Week::balance).min().orElseThrow();
        long max = weeks.stream().mapToLong(CashForecast.Week::balance).max().orElseThrow();
        // The limit is drawn only when the balance comes within its own height of it, so it doesn't flatten the line
        boolean nearLimit = min < 0 || min - (max - min) < -overdraft;
        long low = Math.min(0, nearLimit ? Math.min(min, -overdraft) : min);
        long high = Math.max(0, max);
        long step = step(high - low);
        long bottom = Math.floorDiv(low, step) * step;
        long top = Math.max(bottom + step, -Math.floorDiv(-high, step) * step);

        int first = weeks.getFirst().week();
        int last = Math.max(first + 1, weeks.getLast().week());
        Scale x = new Scale(first, last, LEFT, WIDTH - RIGHT);
        Scale y = new Scale(bottom, top, HEIGHT - BOTTOM, TOP);

        StringBuilder points = new StringBuilder();
        List<Point> marks = new ArrayList<>();
        int lowest = 0;
        for (int i = 0; i < weeks.size(); i++) {
            if (weeks.get(i).balance() < weeks.get(lowest).balance()) {
                lowest = i;
            }
        }
        for (int i = 0; i < weeks.size(); i++) {
            CashForecast.Week week = weeks.get(i);
            double px = x.at(week.week());
            double py = y.at(week.balance());
            points.append(points.isEmpty() ? "" : " ").append(f(px)).append(',').append(f(py));
            marks.add(new Point(round(px), round(py), "Week " + week.week() + ": " + CareerMoney.pounds(week.balance()),
                    i == lowest));
        }
        double zero = round(y.at(0));
        String area = f(x.at(first)) + "," + f(zero) + " " + points + " " + f(x.at(weeks.getLast().week())) + ","
                + f(zero);

        List<Tick> yTicks = new ArrayList<>();
        for (long v = bottom; v <= top; v += step) {
            yTicks.add(new Tick(round(y.at(v)), short_(v)));
        }
        List<Tick> xTicks = new ArrayList<>();
        int every = last - first > 30 ? 8 : 4;
        for (int w = first; w <= last; w++) {
            if (w == first || (w % every == 0 && w - first >= every / 2)) {
                xTicks.add(new Tick(round(x.at(w)), "Wk " + w));
            }
        }
        Double winter = first <= SeasonCalendar.WEEKS && last > SeasonCalendar.WEEKS
                ? round(x.at(SeasonCalendar.WEEKS + 0.5)) : null;
        CashForecast.Week lowWeek = weeks.get(lowest);
        String summary = "The balance is expected to go from " + CareerMoney.pounds(weeks.getFirst().balance())
                + " in week " + first + " to " + CareerMoney.pounds(weeks.getLast().balance()) + " in week "
                + weeks.getLast().week() + ", at its lowest " + CareerMoney.pounds(lowWeek.balance()) + " in week "
                + lowWeek.week() + ".";
        Double limitY = nearLimit ? round(y.at(-overdraft)) : null;
        int limitDy = limitY != null && limitY - zero < LABEL_ROOM ? LABEL_ROOM - 2 : -4;
        return new BalanceChart(points.toString(), area, marks, yTicks, xTicks, zero, limitY, limitDy, winter,
                summary);
    }

    /**
     * @return a round step that cuts the range into two to five parts
     */
    static long step(long range) {
        long step = 1000;
        long[] multiples = {1, 2, 5};
        while (true) {
            for (long m : multiples) {
                if (range / (step * m) <= 4) {
                    return step * m;
                }
            }
            step *= 10;
        }
    }

    /**
     * @return an amount as an axis says it: £250k, -£1.5m
     */
    static String short_(long amount) {
        long a = Math.abs(amount);
        String sign = amount < 0 ? "-" : "";
        if (a >= 1_000_000) {
            return sign + "£" + trim(a / 1_000_000.0) + "m";
        }
        return a == 0 ? "£0" : sign + "£" + trim(a / 1000.0) + "k";
    }

    private static String trim(double value) {
        String s = String.format(Locale.ROOT, "%.1f", value);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    private static double round(double v) {
        return Math.round(v * 10) / 10.0;
    }

    private static String f(double v) {
        return String.format(Locale.ROOT, "%.1f", v);
    }

    private record Scale(double from, double to, double start, double end) {
        double at(double value) {
            return start + (value - from) / (to - from) * (end - start);
        }
    }
}
