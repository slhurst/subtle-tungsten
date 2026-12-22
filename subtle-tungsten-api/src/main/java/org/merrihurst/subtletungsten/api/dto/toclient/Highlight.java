package org.merrihurst.subtletungsten.api.dto.toclient;

/**
 * One of a finished match's moments, as its end page offers it again (docs/3d-moments.md, "Highlights"). The first
 * three numbers are the ball's address, which is how the page asks for its script.
 *
 * @param innings     which innings of the match it was bowled in, counting from 1
 * @param over        which over of the innings, counting from 1
 * @param delivery    its place among the over's deliveries, wides and no-balls included, counting from 1
 * @param inningsName which of the batting side's innings it was, in words, e.g. {@code "2nd innings"} for the third
 *                    innings of a Test if it was that side's second, or an empty string in a match of one innings a
 *                    side, where who batted says which it was
 * @param battingTeam who was batting
 * @param ball        the ball as a scorer numbers it, e.g. {@code "17.3"}
 * @param bowler      who bowled it
 * @param batter      who faced it
 * @param outcome     what came of it, as the innings page words a ball, e.g. {@code "SIX"}
 * @param score       the batting side's score after it, e.g. {@code "145/3"}
 * @param title       the kind of moment in words, for the card shown before it, e.g. {@code "Wicket"}
 * @param scripted    whether it has a script, so can be played in 3D. One that hasn't is only told in words
 * @param moment      the moment as the innings page was sent it. Its script is {@code null} in a list of highlights,
 *                    which is sent without them, and for a moment that has none
 */
public record Highlight(int innings, int over, int delivery, String inningsName, String battingTeam, String ball,
                        String bowler, String batter, String outcome, String score, String title,
                        boolean scripted, MatchState.Moment moment) {

    /**
     * @return who bowled to whom, which gives nothing away, e.g. {@code "17.3 Rabada to Cook"}
     */
    public String matchup() {
        return ball + " " + bowler + " to " + batter;
    }

    /**
     * @return the ball in a line, as the innings page describes one, e.g. {@code "17.3 Rabada to Cook: SIX"}
     */
    public String caption() {
        return matchup() + ": " + outcome;
    }

    /**
     * @return where in the match it was and what the score came to, e.g. {@code "Yorkshire 145/3, 2nd innings"}, or
     * {@code "Kent 145/3"} in a match of one innings a side
     */
    public String where() {
        return battingTeam + " " + score + (inningsName.isEmpty() ? "" : ", " + inningsName);
    }

    /**
     * @return this highlight as a list of them carries it
     */
    public Highlight withoutScript() {
        return new Highlight(innings, over, delivery, inningsName, battingTeam, ball, bowler, batter, outcome, score,
                title, scripted, moment.withScript(null));
    }
}
