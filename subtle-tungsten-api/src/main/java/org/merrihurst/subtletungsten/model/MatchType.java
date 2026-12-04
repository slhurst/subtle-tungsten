package org.merrihurst.subtletungsten.model;

public enum MatchType {
    TEST("Test", Integer.MAX_VALUE, 2, 5, 90, 200),
    FIFTY_OVER("50 overs", 50, 1),
    TWENTY_OVER("T20", 20, 1);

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
     * The laws of limited-overs cricket let each bowler bowl a fifth of the innings' overs, with one more when they
     * don't divide by five, so a side can always get through the innings with five bowlers. A Test has no limit, even
     * when time running out has capped the innings' overs.
     *
     * @param inningsOvers the most overs the innings can last, which may be fewer than the format's when time is short
     * @return the most overs one bowler may bowl in the innings, or {@link Integer#MAX_VALUE} if there's no limit
     */
    public int maxOversPerBowler(int inningsOvers) {
        return isMultiDay() ? Integer.MAX_VALUE : Math.ceilDiv(inningsOvers, 5);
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
     * @return how many overs are bowled in a day, or 0 if the match isn't split into days
     */
    public int getOversPerDay() {
        return oversPerDay;
    }

    public boolean isMultiDay() {
        return days > 0;
    }
}
