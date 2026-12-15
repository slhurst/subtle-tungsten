package org.merrihurst.subtletungsten.model;

public enum MatchType {
    TEST("Test", Integer.MAX_VALUE, 2, 5, 90, 200),
    /**
     * The county game's first-class match. It's played as a Test is, but over four days of 96 overs, the county game's
     * daily minimum, as a four-day side needs the extra overs to force a result.
     */
    FOUR_DAY("Four-day", Integer.MAX_VALUE, 2, 4, 96, 150),
    FIFTY_OVER("50 overs", 50, 1),
    TWENTY_OVER("T20", 20, 1);

    /**
     * How many overs the ball of a multi-day match must bowl before the fielding side may take a new one.
     */
    public static final int OVERS_PER_TEST_BALL = 80;

    private final String label;
    private final int maxOvers;
    private final int maxInningsesPerTeam;
    private final int days;
    private final int oversPerDay;
    private final int followOnLead;

    MatchType(String label, int maxOvers, int maxInningsesPerTeam) {
        this(label, maxOvers, maxInningsesPerTeam, 0, 0, 0);
    }

    MatchType(String label, int maxOvers, int maxInningsesPerTeam, int days, int oversPerDay, int followOnLead) {
        this.label = label;
        this.maxOvers = maxOvers;
        this.maxInningsesPerTeam = maxInningsesPerTeam;
        this.days = days;
        this.oversPerDay = oversPerDay;
        this.followOnLead = followOnLead;
    }

    /**
     * The first-innings lead that lets the side batting first make the other follow on. The laws scale it with the
     * length of the match: 200 runs for five days or more, 150 for three or four, 100 for two and 75 for one.
     *
     * @return the lead in runs, or 0 if the format has no follow-on because each side bats only once
     */
    public int getFollowOnLead() {
        return followOnLead;
    }

    /**
     * @return the format as people call it, for display, e.g. {@code T20}
     */
    public String getLabel() {
        return label;
    }

    public int getMaxOvers() {
        return maxOvers;
    }

    /**
     * @return the fewest overs the side batting second must be able to face for a limited-overs match to have a result
     */
    public int fewestOvers() {
        return this == TWENTY_OVER ? 5 : 20;
    }

    /**
     * The laws of limited-overs cricket let each bowler bowl a fifth of the innings' overs, with one more when they
     * don't divide by five, so a side can always get through the innings with five bowlers. A multi-day match has no limit, even
     * when time running out has capped the innings' overs.
     *
     * @param inningsOvers the most overs the innings can last, which may be fewer than the format's when time is short
     * @return the most overs one bowler may bowl in the innings, or {@link Integer#MAX_VALUE} if there's no limit
     */
    public int maxOversPerBowler(int inningsOvers) {
        return isMultiDay() ? Integer.MAX_VALUE : Math.ceilDiv(inningsOvers, 5);
    }

    /**
     * How many overs old the ball is at the start of an over, if every new ball is taken as soon as it's due. Every
     * innings starts with a new ball, and:
     * <ul>
     *     <li>in a multi-day match the fielding side may take another once the old one has bowled {@link #OVERS_PER_TEST_BALL}
     *     overs. The fielding captain may keep the old one a while longer, which the engine's {@code NewBallRule}
     *     decides;</li>
     *     <li>a 50-over innings uses a new ball from each end, so each has bowled half the innings' overs;</li>
     *     <li>a T20 innings uses one ball throughout.</li>
     * </ul>
     *
     * @param oversBowled how many overs of the innings have been bowled
     */
    public int ballAge(int oversBowled) {
        return switch (this) {
            case TEST, FOUR_DAY -> oversBowled % OVERS_PER_TEST_BALL;
            case FIFTY_OVER -> oversBowled / 2;
            case TWENTY_OVER -> oversBowled;
        };
    }

    /**
     * The short-pitched balls a bowler may bowl in an over before the umpire calls the next one a no-ball: two in
     * first-class and 50-over cricket, and one in a T20, as the ICC's playing conditions have it.
     */
    public int getBouncersPerOver() {
        return this == TWENTY_OVER ? 1 : 2;
    }

    public int getMaxInningsesPerTeam() {
        return maxInningsesPerTeam;
    }

    /**
     * @return how many days the match is scheduled for, or 0 if it isn't split into days
     */
    public int getDays() {
        return days;
    }

    /**
     * @return how many days a pitch's wear is spread over, as {@code PitchSurface.at} wants it: a match not split into
     * days is played in one
     */
    public int pitchDays() {
        return isMultiDay() ? days : 1;
    }

    /**
     * @return how many overs are bowled in a day, or 0 if the match isn't split into days
     */
    public int getOversPerDay() {
        return oversPerDay;
    }

    /**
     * @return how many unsuccessful reviews each side may ask for in an innings: more in a Test, whose inningses are
     * far longer
     */
    public int reviewsPerInnings() {
        return isMultiDay() ? 3 : 2;
    }

    public boolean isMultiDay() {
        return days > 0;
    }
}
