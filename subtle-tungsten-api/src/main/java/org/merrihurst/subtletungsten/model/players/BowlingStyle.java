package org.merrihurst.subtletungsten.model.players;

public enum BowlingStyle {
    FAST("fast", 90),
    FAST_MEDIUM("fast-medium", 85),
    MEDIUM_FAST("medium-fast", 80),
    MEDIUM("medium", 75),
    FINGER_SPIN("finger spin", 52),
    WRIST_SPIN("wrist spin", 50);

    private final String description;
    private final int typicalSpeedInMph;

    BowlingStyle(String description, int typicalSpeedInMph) {
        this.description = description;
        this.typicalSpeedInMph = typicalSpeedInMph;
    }

    public String description() {
        return description;
    }

    public int typicalSpeedInMph() {
        return typicalSpeedInMph;
    }

    public boolean isSpin() {
        return this == FINGER_SPIN || this == WRIST_SPIN;
    }
}
