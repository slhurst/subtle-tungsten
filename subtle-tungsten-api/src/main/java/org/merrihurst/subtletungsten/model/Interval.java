package org.merrihurst.subtletungsten.model;

/**
 * A break in play in a multi-day match. Each day is split into equal sessions by lunch and tea, and ends at stumps.
 *
 * @param day the day of the match the break falls on, counting from 1
 */
public record Interval(Kind kind, int day) {

    public enum Kind {
        LUNCH("Lunch"),
        TEA("Tea"),
        STUMPS("Stumps");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /**
     * @return e.g. {@code "Tea on day 2"}
     */
    public String title() {
        return kind.label() + " on day " + day;
    }

    /**
     * @return what restarting play is called: the next day after stumps, otherwise the next session
     */
    public String resumeLabel() {
        return kind == Kind.STUMPS ? "Start day " + (day + 1) : "Resume play";
    }
}
