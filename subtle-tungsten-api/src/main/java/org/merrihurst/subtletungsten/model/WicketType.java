package org.merrihurst.subtletungsten.model;

public enum WicketType {
    BOWLED(true, false),
    CAUGHT(true, true),
    LBW(true, false),
    RUN_OUT(false, true),
    STUMPED(true, true),
    RETIRED_OUT(false, false),
    HIT_THE_BALL_TWICE(false, false),
    HIT_WICKET(true, false),
    OBSTRUCTING_THE_FIELD(false, false),
    TIMED_OUT(false, false);

    public final boolean bowlerCredit;
    public final boolean fielderRequired;

    WicketType(boolean bowlerCredit, boolean fielderRequired) {
        this.bowlerCredit = bowlerCredit;
        this.fielderRequired = fielderRequired;
    }
}
