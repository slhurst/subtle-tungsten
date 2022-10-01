package org.merrihurst.subtletungsten.model;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import java.util.Optional;

public class Match {
    private final long id;

    private final ImmutableList<Innings> inningses;
    private final Team playerTeam;
    private final Team opposingTeam;
    public Match(long id, ImmutableList<Innings> inningses, Team playerTeam, Team opposingTeam) {
        this.id = id;
        this.inningses = inningses;
        this.playerTeam = playerTeam;
        this.opposingTeam = opposingTeam;
    }

    public long getId() {
        return id;
    }

    public ImmutableList<Innings> getInningses() {
        return inningses;
    }

    public Innings getLatestInnings() {
        if (inningses.isEmpty()) {
            return null;
        } else {
            return inningses.get(inningses.size() - 1);
        }
    }

    public Team getPlayerTeam() {
        return playerTeam;
    }

    public Team getOpposingTeam() {
        return opposingTeam;
    }

    public Match withInnings(Innings innings) {
        ImmutableList.Builder<Innings> builder = ImmutableList.builder();
        builder.addAll(inningses);
        builder.add(innings);

        return new Match(id, builder.build(), playerTeam, opposingTeam);
    }

    @Override
    public String toString() {
        return "Match{" +
                "id=" + id +
                ", inningses=" + inningses +
                ", playerTeam=" + playerTeam +
                ", opposingTeam=" + opposingTeam +
                '}';
    }
}
