package org.merrihurst.subtletungsten.model;

/**
 * The light a ball is bowled in, and with it which ball it is: a day-night match is played with a pink ball, which
 * does more as the light goes ({@link DayNight} says when that is). It says what anyone at the ground can see, and
 * the engine's {@code PinkBall} what comes of it.
 */
public enum PlayingLight {
    /**
     * A match that isn't a day-night one, played with its format's usual ball. The light of a limited-overs match under
     * floodlights is this too, as its white ball does no more by night, and what the evening brings it is dew.
     */
    ORDINARY,
    /** The first part of a day-night match's day, in daylight. */
    AFTERNOON,
    /** The sun going down as the floodlights take over, when the pink ball is hardest to see and moves the most. */
    TWILIGHT,
    /** After dark, under the floodlights alone. */
    FLOODLIT;

    /**
     * @return whether it's the light of a day-night match, played with a pink ball
     */
    public boolean pinkBall() {
        return this != ORDINARY;
    }

    /**
     * @return whether a pink ball is being bowled under the lights, at twilight or after dark
     */
    public boolean underLights() {
        return this == TWILIGHT || this == FLOODLIT;
    }
}
