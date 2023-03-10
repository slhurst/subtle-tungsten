package org.merrihurst.subtletungsten.model;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

public record Match(long id, ImmutableList<Innings> inningses, Team playerTeam, Team opposingTeam) {

    public Innings getLatestInnings() {
        if (inningses.isEmpty()) {
            return null;
        } else {
            return inningses.get(inningses.size() - 1);
        }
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
