package org.merrihurst.subtletungsten.model;

import java.util.List;
import java.util.Objects;

/**
 * A time the weather keeps the players off.
 * <p>
 * In a multi-day match it's placed in the match's time, in overs as {@link Match#oversElapsed()} counts them: once that
 * much time has gone, the next {@code overs} are lost. A limited-overs match is only ever held up before it starts, so
 * there it's at 0, and the overs are those that <em>each</em> side's innings loses.
 *
 * @param from  how much of the match's time has gone when play stops
 * @param overs how many overs are lost
 */
public record Stoppage(Cause cause, int from, int overs) {

    public enum Cause {
        RAIN("rain"),
        BAD_LIGHT("bad light");

        private final String label;

        Cause(String label) {
            this.label = label;
        }

        /**
         * @return the cause as it reads in the middle of a sentence
         */
        public String label() {
            return label;
        }
    }

    public Stoppage {
        Objects.requireNonNull(cause, "cause");
        if (from < 0 || overs < 1) {
            throw new IllegalArgumentException("A stoppage starts at 0 or later and loses at least an over");
        }
    }

    /**
     * @return the time at which play can start again
     */
    public int end() {
        return from + overs;
    }

    /**
     * @param stoppages in the order they come, not overlapping
     * @return when play can go on once {@code time} has gone: {@code time} itself, unless the weather has the players
     * off then, in which case it's when the last of any back-to-back stoppages ends
     */
    public static int playResumes(List<Stoppage> stoppages, int time) {
        int resumes = time;
        // By index, as this is asked for every over of a match's clock and an iterator each time adds up
        for (int i = 0; i < stoppages.size(); i++) {
            Stoppage stoppage = stoppages.get(i);
            if (stoppage.from <= resumes && resumes < stoppage.end()) {
                resumes = stoppage.end();
            }
        }
        return resumes;
    }
}
