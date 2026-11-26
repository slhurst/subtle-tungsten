package org.merrihurst.subtletungsten.model.players;

public enum BattingHand {
    LEFT("Left-handed"),
    RIGHT("Right-handed");

    private final String description;

    BattingHand(String description) {
        this.description = description;
    }

    public String description() {
        return description;
    }
}
