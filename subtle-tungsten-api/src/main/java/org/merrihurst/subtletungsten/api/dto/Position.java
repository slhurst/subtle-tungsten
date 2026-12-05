package org.merrihurst.subtletungsten.api.dto;

/**
 * How far a match has been played. The page sends back the position it's showing with each request, so one that has
 * fallen behind, e.g. because another tab has been playing the match, can't play on without the user seeing what
 * happened.
 *
 * @param innings which innings of the match is the latest, counting from 1
 * @param ball    the deliveries bowled in it so far, counting wides and no-balls
 */
public record Position(int innings, int ball) {
}
