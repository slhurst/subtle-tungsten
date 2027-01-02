package org.merrihurst.subtletungsten.engine.moment;

import java.util.Optional;

/**
 * What a moment goes on to show once the ball is done with: a milestone saluted or a match won. A wicket's fielders
 * celebrate it anyway; this is the occasion that keeps the picture up for longer.
 *
 * @param batting whether it's the batting side's, rather than the fielding side's
 * @param win     whether the match is won, rather than a milestone reached
 * @param atMs    when it starts
 * @param endMs   when the script ends, which leaves time to watch it
 */
record Party(boolean batting, boolean win, int atMs, int endMs) {

    /** How long a celebration is held for, which is what makes these moments longer than the rest. */
    static final int HOLD_MS = 2_600;

    /** And for a win by the batters, who have half the pitch each to run before they can celebrate it together. */
    static final int WON_HOLD_MS = 3_600;

    /** How long after the ball is done with the batters take to see what they've done. */
    private static final int DAWNS_MS = 300;

    /**
     * @param wicketCelebratedMs when the fielders celebrate the wicket, or -1 if the scene isn't one
     * @return the occasion, if the ball is one and its scene leaves room for it: a wicket isn't the batting side's to
     * celebrate, and a bowler's milestone is a wicket
     */
    static Optional<Party> of(Moment.Celebration celebration, Flight flight, int wicketCelebratedMs) {
        boolean wicket = wicketCelebratedMs >= 0;
        boolean batting = celebration == Moment.Celebration.BATTING_MILESTONE
                || celebration == Moment.Celebration.BATTING_RECORD
                || celebration == Moment.Celebration.BATTING_WIN;
        boolean win = celebration == Moment.Celebration.BATTING_WIN
                || celebration == Moment.Celebration.FIELDING_WIN;
        if (celebration == Moment.Celebration.NONE || (wicket && batting) || (!wicket && !batting && !win)) {
            return Optional.empty();
        }
        Flight.Timeline timeline = flight.timeline();
        int done = flight.running() == null ? timeline.eventMs()
                : Math.max(timeline.eventMs(), flight.running().doneMs());
        int atMs = wicket ? wicketCelebratedMs : done + DAWNS_MS;
        return Optional.of(new Party(batting, win, atMs, 
                Math.max(timeline.endMs(), atMs + (batting && win ? WON_HOLD_MS : HOLD_MS))));
    }

    /**
     * @return who the page is told the celebration is about
     */
    String actor() {
        return batting ? Cast.STRIKER : Cast.BOWLER;
    }

    String detail() {
        return win ? "WIN" : "MILESTONE";
    }
}
