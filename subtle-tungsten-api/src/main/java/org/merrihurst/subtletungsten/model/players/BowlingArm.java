package org.merrihurst.subtletungsten.model.players;

public enum BowlingArm {
    LEFT("Left-arm"),
    RIGHT("Right-arm");

    private final String description;

    BowlingArm(String description) {
        this.description = description;
    }

    public String description() {
        return description;
    }
}
