package org.merrihurst.subtletungsten.api.dto.toclient;

import java.util.List;

/**
 * The commentary on one delivery. The page tells lines apart by their over and delivery, so it shows each only once,
 * however many times it's sent. A line only changes if a review is decided after it was first shown.
 *
 * @param over     which over of the innings it was bowled in, counting from 1
 * @param delivery which of the over's deliveries it was, counting from 1, wides and no-balls included
 * @param label    the ball in cricket notation, e.g. {@code "13.4"}
 * @param text     e.g. {@code "Anderson to Smith, FOUR, beautifully timed"}
 * @param callouts anything worth shouting about once the ball was bowled; usually empty
 */
public record CommentaryLine(int over, int delivery, String label, String text, List<Callout> callouts) {

    public enum Kind {
        WICKET, CHANCE, REVIEW, MILESTONE, PARTNERSHIP, MAIDEN, FIELD, FREE_HIT, BALL_CHANGE, INJURY, OVER_RATE,
        FOLLOW_ON, UMPIRE, ROLLER
    }

    /**
     * @param kind what it's about, which the page styles it by
     * @param text e.g. {@code "Fifty for HM Amla (62 balls)"}
     */
    public record Callout(Kind kind, String text) {
    }
}
