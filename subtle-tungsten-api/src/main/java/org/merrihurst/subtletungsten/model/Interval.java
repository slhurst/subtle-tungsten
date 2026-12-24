package org.merrihurst.subtletungsten.model;

/**
 * A break in play in a multi-day match. Each day is split into equal sessions by lunch and tea, and ends at stumps. A
 * day-night match starts in the afternoon, so its first break is dinner rather than lunch.
 *
 * @param day      the day of the match the break falls on, counting from 1
 * @param dayNight whether it's a break of a day-night match
 */
public record Interval(Kind kind, int day, boolean dayNight) {

    /**
     * A break of a match played by day.
     */
    public Interval(Kind kind, int day) {
        this(kind, day, false);
    }

    public enum Kind {
        LUNCH("Lunch"),
        TEA("Tea"),
        STUMPS("Stumps");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        /**
         * @param dayNight whether it's a break of a day-night match
         * @return what the break is called
         */
        public String label(boolean dayNight) {
            return dayNight && this == LUNCH ? "Dinner" : label;
        }
    }

    /**
     * @return e.g. {@code "Tea on day 2"}
     */
    public String title() {
        return kind.label(dayNight) + " on day " + day;
    }

    /**
     * @return what restarting play is called: the next day after stumps, otherwise the next session
     */
    public String resumeLabel() {
        return kind == Kind.STUMPS ? "Start day " + (day + 1) : "Resume play";
    }
}
