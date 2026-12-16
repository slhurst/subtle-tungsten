package org.merrihurst.subtletungsten.simulate;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The measures of {@link CalibrationReport}, {@link MatchCalibration} and {@link EconomyReport} against their targets,
 * in Markdown, for the weekly balance workflow ({@code docs/balance-report.md}) to post.
 *
 * @param title    what the report is about
 * @param sections the reports it gathers, in order
 */
public record BalanceReport(String title, List<Section> sections) {

    public BalanceReport {
        sections = List.copyOf(sections);
    }

    /**
     * @param figure what was measured
     * @param target what it should be
     */
    public record Line(String name, String figure, String target, boolean passed) {
    }

    /**
     * @param detail the whole of the report the lines came from, as text, for reading why a figure moved
     */
    public record Section(String heading, List<Line> lines, String detail) {
        public Section {
            lines = List.copyOf(lines);
        }

        public static Section of(String heading, List<CalibrationReport.Measure> measures, String detail) {
            return new Section(heading, measures.stream()
                    .map(m -> new Line(m.name(), number(m.value()), number(m.low()) + " to " + number(m.high()),
                            m.onTarget()))
                    .toList(), detail);
        }

        public static Section of(EconomyReport report) {
            return new Section("The League's economy", report.checks().stream()
                    .map(c -> new Line(c.name(), c.figure(), c.target(), c.passed()))
                    .toList(), report.render());
        }
    }

    /**
     * @return a table of every figure, then each report in full, folded away
     */
    public String markdown() {
        StringBuilder out = new StringBuilder("## ").append(title).append("\n");
        for (Section section : sections) {
            out.append("\n### ").append(section.heading()).append("\n\n");
            table(out, section.lines());
            out.append("\n<details><summary>Full report</summary>\n\n```\n").append(section.detail().strip())
                    .append("\n```\n\n</details>\n");
        }
        return out.toString();
    }

    /**
     * @return tables of only the figures off target, or an empty string if none are
     */
    public String drift() {
        StringBuilder out = new StringBuilder();
        for (Section section : sections) {
            List<Line> off = new ArrayList<>(section.lines());
            off.removeIf(Line::passed);
            if (!off.isEmpty()) {
                out.append("\n### ").append(title).append(": ").append(section.heading()).append("\n\n");
                table(out, off);
            }
        }
        return out.toString();
    }

    private static void table(StringBuilder out, List<Line> lines) {
        out.append("| | Measure | Value | Target |\n|---|---|---|---|\n");
        for (Line line : lines) {
            out.append("| ").append(line.passed() ? "ok" : "**OFF**").append(" | ").append(line.name())
                    .append(" | ").append(line.figure()).append(" | ").append(line.target()).append(" |\n");
        }
    }

    private static String number(double value) {
        // Two places, without trailing noughts, suits shares of a whole and runs in the hundreds alike
        return Double.isNaN(value) ? "-" : String.format(Locale.ROOT, "%.2f", value).replaceAll("\\.?0+$", "");
    }
}
