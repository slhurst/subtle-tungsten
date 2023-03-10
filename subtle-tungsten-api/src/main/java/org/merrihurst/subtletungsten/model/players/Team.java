package org.merrihurst.subtletungsten.model.players;

import com.google.common.base.Preconditions;

import java.util.List;
import java.util.Objects;

public record Team(List<Player> players, String name, long id) {
    public Team(List<Player> players, String name, long id) {
        this.name = name;
        this.id = id;
        Preconditions.checkArgument(players.size() == 11, "Teams have 11 players");
        this.players = players;
    }

    @Override
    public String toString() {
        return "Team{" +
                "players=" + players +
                ", name='" + name + '\'' +
                ", id=" + id +
                '}';
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Team team = (Team) o;
        return id == team.id;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
