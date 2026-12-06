package org.merrihurst.subtletungsten.model;

/**
 * Why play has paused in a multi-day match: for a scheduled {@link Interval}, for the weather, or both.
 *
 * @param title       e.g. {@code "Tea on day 2"} or {@code "Rain stopped play"}
 * @param detail      what the weather has cost, e.g. {@code "12 overs lost to rain."}, or {@code null} if nothing
 * @param resumeLabel what to call restarting play
 */
public record BreakInPlay(String title, String detail, String resumeLabel) {
}
