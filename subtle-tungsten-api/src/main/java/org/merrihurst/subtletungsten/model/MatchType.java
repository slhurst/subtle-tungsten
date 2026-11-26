package org.merrihurst.subtletungsten.model;

public enum MatchType {
    TEST(Integer.MAX_VALUE, 2, 5, 90),
    FIFTY_OVER(50, 1),
    TWENTY_OVER(20, 1);

    private final int maxOvers;
    private final int maxInningsesPerTeam;
    private final int days;
    private final int oversPerDay;

    MatchType(int maxOvers, int maxInningsesPerTeam) {
        this(maxOvers, maxInningsesPerTeam, 0, 0);
    }

    MatchType(int maxOvers, int maxInningsesPerTeam, int days, int oversPerDay) {
        this.maxOvers = maxOvers;
        this.maxInningsesPerTeam = maxInningsesPerTeam;
        this.days = days;
        this.oversPerDay = oversPerDay;
    }

    public int getMaxOvers() {
        return maxOvers;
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
