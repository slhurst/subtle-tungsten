package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.DayNight;
import org.merrihurst.subtletungsten.model.Match;

/**
 * How a captain plays a day-night match round its evenings, when a pink ball does the most ({@code docs/day-night.md}).
 * The other rules of thumb ask this one, each at its own decision, and it has nothing to say of any other match, so
 * they decide those exactly as they did. It goes by the clock, which anyone can see, and draws nothing.
 */
final class UnderLights {

    /**
     * A new ball that falls due with twilight no further off than this, in overs, is kept until then, so that it's
     * hard and shiny when it will do the most.
     */
    static final int WAIT_FOR_LIGHTS = 12;

    /**
     * A wicket with no more than this many overs left in the day brings in a nightwatchman: more than by day, as
     * there's more to protect a specialist from.
     */
    static final int NIGHTWATCH_OVERS = 12;

    /**
     * A declaration is aimed at an evening once twilight is no further off than this, in overs, so that the other
     * side's openers face the new ball in it.
     */
    static final int DECLARE_BEFORE_LIGHTS = 5;

    /** Fewer overs than this at the other side under the lights aren't worth declaring for. */
    static final int WORTHWHILE_EVENING = 12;

    /** What the call on a new ball that's due comes to in a day-night match. */
    enum NewBall {
        /** The lights are on: take it now. */
        TAKE,
        /** They soon will be: wait. */
        WAIT,
        /** Neither, so it's decided as in any other match. */
        AS_EVER
    }

    private UnderLights() {
    }

    /**
     * @param dayNight the innings' evenings, or {@code null} if it isn't part of a day-night match
     * @param bowled   the overs of the innings bowled so far, after which a new ball is due
     */
    static NewBall newBall(DayNight dayNight, int bowled) {
        if (dayNight == null) {
            return NewBall.AS_EVER;
        }
        int until = dayNight.oversUntilLights(bowled);
        return until == 0 ? NewBall.TAKE : until <= WAIT_FOR_LIGHTS ? NewBall.WAIT : NewBall.AS_EVER;
    }

    /**
     * @param elapsed how much of the match's time has gone, in overs
     * @return how many overs the other side would face under the lights today if this one declared now, or 0 if that
     * isn't worth declaring for, as it never is in a match that isn't a day-night one
     */
    static int eveningToBowlIn(Match match, int elapsed) {
        if (!match.dayNight()) {
            return 0;
        }
        int perDay = match.type().getOversPerDay();
        if (new DayNight(elapsed, perDay, match.weather().stoppages()).oversUntilLights(0) > DECLARE_BEFORE_LIGHTS) {
            return 0;
        }
        // The change of innings takes its time out of the evening
        int today = elapsed % perDay + Match.CHANGEOVER_OVERS;
        int left = today >= perDay ? 0 : DayNight.oversLeftUnderLights(today, perDay);
        return left >= WORTHWHILE_EVENING ? left : 0;
    }
}
