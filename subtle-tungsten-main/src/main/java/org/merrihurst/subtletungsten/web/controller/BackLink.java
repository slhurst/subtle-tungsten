package org.merrihurst.subtletungsten.web.controller;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The way back from a page to the one it was opened from.
 *
 * @param href  where it leads
 * @param label what that page is called
 */
record BackLink(String href, String label) {

    private static final Pattern STATS = Pattern.compile("stats-([A-Z_]{1,30})");
    private static final Pattern SCORECARD = Pattern.compile("scorecard-(\\d{1,18})");

    /**
     * @param from  what the link to the page said it was opened from, if it said. Only the pages known here are led
     *              back to, so that no link can send the user elsewhere
     * @param usual the way back if it didn't
     */
    static BackLink of(String from, BackLink usual) {
        if (from == null) {
            return usual;
        }
        if (from.equals("hub")) {
            return new BackLink("/career", "The hub");
        }
        if (from.equals("jobs")) {
            return new BackLink("/career/jobs", "Jobs");
        }
        Matcher stats = STATS.matcher(from);
        if (stats.matches()) {
            return new BackLink("/career/stats?competition=" + stats.group(1), "Stats");
        }
        Matcher scorecard = SCORECARD.matcher(from);
        if (scorecard.matches()) {
            return new BackLink("/career/scorecard?fixtureId=" + scorecard.group(1), "The scorecard");
        }
        return usual;
    }
}
