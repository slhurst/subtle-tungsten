package org.merrihurst.subtletungsten.model;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.Multimap;
import com.google.common.collect.Multimaps;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public record Match(long id, ImmutableList<Innings> inningses, Team playerTeam, Team opposingTeam, MatchType type) {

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

        return new Match(id, builder.build(), playerTeam, opposingTeam, type);
    }

    @Override
    public String toString() {
        return "Match{" +
                "id=" + id +
                ", inningses=" + inningses +
                ", playerTeam=" + playerTeam +
                ", opposingTeam=" + opposingTeam +
                ", type=" + type +
                '}';
    }

    public boolean isComplete() { //TODO: make this better (follow-on, achieving target)
        return inningses.size() >= type().getMaxInningsesPerTeam()*2;
    }
}
