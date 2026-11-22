package org.merrihurst.subtletungsten.model;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

public record Match(long id, ImmutableList<Innings> inningses, Team playerTeam, Team opposingTeam, MatchType type) {

    public Innings getLatestInnings() {
        return inningses.isEmpty() ? null : inningses.getLast();
    }

    public Match withInnings(Innings innings) {
        ImmutableList<Innings> newInningses = ImmutableList.<Innings>builder()
                .addAll(inningses)
                .add(innings)
                .build();
        return new Match(id, newInningses, playerTeam, opposingTeam, type);
    }

    public boolean isComplete() { //TODO: make this better (follow-on, achieving target)
        return inningses.size() >= type.getMaxInningsesPerTeam() * 2;
    }
}
