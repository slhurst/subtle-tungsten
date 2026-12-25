package org.merrihurst.subtletungsten.api.dto.toclient;

import java.util.List;

/**
 * What the innings page shows about how the innings in progress is going, beyond the score and the scorecard.
 *
 * @param partnership    the stand between the batters at the crease, or {@code null} if an end is waiting for a batter
 * @param fallOfWickets  the wickets of this innings, first first
 * @param recentOvers    this innings' latest overs, oldest first, including one stopped part way through
 * @param inningses      how every innings of the match so far has scored over by over, first first, for the charts. The
 *                       last is the latest
 * @param scheduledOvers the most overs this innings can last, or 0 in a multi-day match, whose charts just grow
 * @param ballsPerOver   the legal balls in one of the format's overs
 * @param target         the runs this innings needs to win the match, or {@code null} if it isn't a chase
 * @param conditions     how the pitch, ball, weather and field are for the next delivery
 */
public record MatchInsight(Partnership partnership, List<FallOfWicket> fallOfWickets, List<RecentOver> recentOvers,
                           List<InningsProgress> inningses, int scheduledOvers, int ballsPerOver,
                           Integer target,
                           Conditions conditions) {

    /**
     * @param runs    every run scored since the last wicket fell, extras included
     * @param balls   the balls the two have faced between them, so not counting wides
     * @param batters each batter's share, in batting order. What they don't add up to came in extras
     */
    public record Partnership(int runs, int balls, List<Contribution> batters) {
    }

    /**
     * One batter's own runs and balls faced in a partnership.
     */
    public record Contribution(String name, int runs, int balls) {
    }

    /**
     * @param wicket      which wicket it was, counting from 1
     * @param score       the innings total when it fell
     * @param batter      who was out
     * @param overs       the overs bowled when it fell, e.g. {@code "13.4"}
     * @param partnership the runs the stand it ended had put on
     */
    public record FallOfWicket(int wicket, int score, String batter, String overs, int partnership) {
    }

    /**
     * @param over     which over of the innings, counting from 1
     * @param balls    its deliveries, as in {@link MatchState#thisOver()}
     * @param finished whether it's over, rather than stopped part way through
     */
    public record RecentOver(int over, String bowler, int runs, int wickets, List<String> balls, boolean finished) {
    }

    /**
     * @param team          the batting side
     * @param opponents     whether that's the computer's side rather than the user's, so a side keeps its colour
     * @param secondInnings whether it's that side's second innings of the match
     * @param points        where the innings stood after each over, including one in progress or cut short
     */
    public record InningsProgress(String team, boolean opponents, boolean secondInnings, List<Point> points) {
    }

    /**
     * Where an innings stood after an over.
     *
     * @param balls       the legal balls bowled by then, which is {@code ballsPerOver} an over except after one not finished
     * @param runs        the total by then
     * @param wickets     the wickets down by then
     * @param overRuns    the runs scored in that over
     * @param overWickets the wickets that fell in that over
     */
    public record Point(int balls, int runs, int wickets, int overRuns, int overWickets) {
    }

    /**
     * @param pitch         a name for the state of the pitch, e.g. {@code "Worn pitch"}
     * @param pitchDetail   what it's offering
     * @param ball          a name for the state of the ball, e.g. {@code "Reversing"}
     * @param ballDetail    how old it is and what that does
     * @param weather       a name for the weather, e.g. {@code "Overcast"}
     * @param weatherDetail what it's doing to the bowlers, and any dew to come
     * @param phase         the phase of a limited-overs innings, e.g. {@code "Powerplay"}, or {@code null} in a Test
     * @param phaseDetail   what the field in that phase does, or {@code null} in a Test
     * @param ground        the ground's name
     * @param groundDetail  its size and shape, and where the short boundary is for the batter facing
     * @param wind          how strong the wind is, e.g. {@code "Fresh breeze"}, or {@code null} in a calm
     * @param windDetail    which way it blows for the next over and what that does, or {@code null} in a calm
     */
    public record Conditions(String pitch, String pitchDetail, String ball, String ballDetail, String weather,
                             String weatherDetail, String phase, String phaseDetail, String ground,
                             String groundDetail, String wind, String windDetail) {
    }
}
