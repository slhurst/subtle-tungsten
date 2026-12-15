package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.career.BoardReport;
import org.merrihurst.subtletungsten.league.career.Tables;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The club's league position week by week, as a line drawn on the server as {@link BalanceChart} is, with first place
 * at the top. The table that goes with it is the way to read the figures exactly.
 *
 * @param line    the line, as an SVG polyline's points
 * @param weeks   each week's point, with what it says on hover
 * @param yTicks  the position gridlines
 * @param xTicks  the week labels
 * @param summary the chart in words, for a screen reader
 */
record PositionChart(String line, List<Point> weeks, List<BalanceChart.Tick> yTicks, List<BalanceChart.Tick> xTicks,
                     String summary) {

    static final int WIDTH = 640;
    static final int HEIGHT = 180;
    static final int LEFT = 48;
    static final int RIGHT = 12;
    static final int TOP = 10;
    static final int BOTTOM = 26;

    /**
     * A week's point on the line.
     *
     * @param latest whether it's where the club stands now, which is marked
     */
    record Point(double x, double y, int week, String place, int points, String title, boolean latest) {
    }

    /**
     * @param club   the club's name
     * @param places its place each week, in order, never empty
     * @param clubs  how many clubs are in the division
     */
    static PositionChart of(String club, List<Tables.WeekPosition> places, int clubs) {
        int first = places.getFirst().week();
        int last = places.getLast().week();
        // A single week has no span, so it sits at the left
        double weekWidth = (double) (WIDTH - RIGHT - LEFT) / Math.max(1, last - first);
        double placeHeight = (double) (HEIGHT - BOTTOM - TOP) / Math.max(1, clubs - 1);

        StringBuilder line = new StringBuilder();
        List<Point> points = new ArrayList<>();
        Tables.WeekPosition best = places.getFirst();
        for (Tables.WeekPosition p : places) {
            double x = round(LEFT + (p.week() - first) * weekWidth);
            double y = round(TOP + (p.position() - 1) * placeHeight);
            line.append(line.isEmpty() ? "" : " ").append(String.format(Locale.ROOT, "%.1f,%.1f", x, y));
            String place = BoardReport.ordinal(p.position());
            points.add(new Point(x, y, p.week(), place, p.points(), "Week " + p.week() + ": " + place + ", "
                    + p.points() + (p.points() == 1 ? " point" : " points"), p.week() == last));
            if (p.position() < best.position()) {
                best = p;
            }
        }

        List<BalanceChart.Tick> yTicks = new ArrayList<>();
        int step = clubs > 12 ? 5 : 2;
        for (int position = 1; position <= clubs; position++) {
            if (labelled(position, clubs, step)) {
                yTicks.add(new BalanceChart.Tick(round(TOP + (position - 1) * placeHeight),
                        BoardReport.ordinal(position)));
            }
        }
        List<BalanceChart.Tick> xTicks = new ArrayList<>();
        int every = last - first > 12 ? 4 : 1;
        for (int week = first; week <= last; week += every) {
            xTicks.add(new BalanceChart.Tick(round(LEFT + (week - first) * weekWidth), "Wk " + week));
        }

        Tables.WeekPosition now = places.getLast();
        String summary = places.size() == 1
                ? club + " are " + BoardReport.ordinal(now.position()) + " of " + clubs + " in week " + last + "."
                : club + " were " + BoardReport.ordinal(places.getFirst().position()) + " of " + clubs + " in week "
                + first + " and are " + BoardReport.ordinal(now.position()) + " in week " + last + ", their highest "
                + BoardReport.ordinal(best.position()) + " in week " + best.week() + ".";
        return new PositionChart(line.toString(), points, yTicks, xTicks, summary);
    }

    /**
     * @return whether a place has a gridline: the two ends do, and every step that wouldn't crowd either of them
     */
    private static boolean labelled(int position, int clubs, int step) {
        if (position == 1 || position == clubs) {
            return true;
        }
        boolean clearOfEnds = position - 1 > step / 2 && clubs - position > step / 2;
        return position % step == 0 && clearOfEnds;
    }

    private static double round(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
