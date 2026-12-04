package org.merrihurst.subtletungsten.model;

public enum MatchType {
    TEST("Test", Integer.MAX_VALUE, 2, 5, 90),
    FIFTY_OVER("50 overs", 50, 1),
    TWENTY_OVER("T20", 20, 1);

    private final String label;
    private final int maxOvers;
    private final int maxInningsesPerTeam;
    private final int days;
    private final int oversPerDay;

    MatchType(String label, int maxOvers, int maxInningsesPerTeam) {
        this(label, maxOvers, maxInningsesPerTeam, 0, 0);
    }

    MatchType(String label, int maxOvers, int maxInningsesPerTeam, int days, int oversPerDay) {
        this.label = label;
        this.maxOvers = maxOvers;
        this.maxInningsesPerTeam = maxInningsesPerTeam;
        this.days = days;
        this.oversPerDay = oversPerDay;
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
