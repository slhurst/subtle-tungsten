package org.merrihurst.subtletungsten.model;

/**
 * Whose game a match is: men's or women's, never mixed. It's an enum rather than a flag so that a later category
 * (juniors, say, whose ball and rope differ again) has somewhere to go. {@link #MEN} is what every match was before
 * women's cricket was played, so it's the default wherever a match or a ball says nothing.
 */
public enum Category {
    MEN,
    WOMEN
}
