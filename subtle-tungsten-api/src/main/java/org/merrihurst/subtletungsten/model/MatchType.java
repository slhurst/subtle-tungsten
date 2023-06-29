package org.merrihurst.subtletungsten.model;

public enum MatchType {
    TEST(Integer.MAX_VALUE, 2),
    FIFTY_OVER(50, 1),
    TWENTY_OVER(20, 1);

    private final int maxOvers;
    private final int maxInningsesPerTeam;

    MatchType(int maxOvers, int maxInningsesPerTeam) {
        this.maxOvers = maxOvers;
        this.maxInningsesPerTeam = maxInningsesPerTeam;
    }

    public int getMaxOvers() {
        return maxOvers;
    }

    public int getMaxInningsesPerTeam() {
        return maxInningsesPerTeam;
    }
}
