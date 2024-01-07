package org.merrihurst.subtletungsten.model.players;

public class Player implements Batter, Bowler {
    private String name;
    private BattingAttributes battingAttributes;
    private BowlingAttributes bowlingAttributes;

    public Player() {
    }

    public Player(String name, BattingAttributes battingAttributes, BowlingAttributes bowlingAttributes) {
        this.setName(name);
        this.setBattingAttributes(battingAttributes);
        this.setBowlingAttributes(bowlingAttributes);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        Player player = (Player) o;

        return getName() != null ? getName().equals(player.getName()) : player.getName() == null;

    }

    @Override
    public int hashCode() {
        return getName() != null ? getName().hashCode() : 0;
    }

    @Override
    public String toString() {
        return "Player{" +
                "name='" + getName() + '\'' +
                ", battingAttributes=" + getBattingAttributes() +
                ", bowlingAttributes=" + getBowlingAttributes() +
                '}';
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public BattingAttributes getBattingAttributes() {
        return battingAttributes;
    }

    public void setBattingAttributes(BattingAttributes battingAttributes) {
        this.battingAttributes = battingAttributes;
    }

    public BowlingAttributes getBowlingAttributes() {
        return bowlingAttributes;
    }

    public void setBowlingAttributes(BowlingAttributes bowlingAttributes) {
        this.bowlingAttributes = bowlingAttributes;
    }

    @Override
    public int speedInMph() {
        return bowlingAttributes.getSpeedInMph();
    }
}
