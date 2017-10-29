package org.merrihurst.gameengine.model.players;

import java.io.Serializable;

public class Player implements Batter, Bowler, Serializable {
    public final String name;
    public final BattingAttributes battingAttributes;
    public final BowlingAttributes bowlingAttributes;

    public Player(String name, BattingAttributes battingAttributes, BowlingAttributes bowlingAttributes) {
        this.name = name;
        this.battingAttributes = battingAttributes;
        this.bowlingAttributes = bowlingAttributes;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        Player player = (Player) o;

        return name != null ? name.equals(player.name) : player.name == null;

    }

    @Override
    public int hashCode() {
        return name != null ? name.hashCode() : 0;
    }

    @Override
    public String toString() {
        return "Player{" +
                "name='" + name + '\'' +
                ", battingAttributes=" + battingAttributes +
                ", bowlingAttributes=" + bowlingAttributes +
                '}';
    }
}
