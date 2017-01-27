package org.merrihurst.gameengine;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;
import org.merrihurst.gameengine.model.Match;
import org.merrihurst.gameengine.model.players.Team;
import org.merrihurst.gameengine.model.scorekeeping.Innings;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

public class MatchRepository {
    private final Map<Long, Match> matchesById;
    private final AtomicLong idCreator;

    public MatchRepository() {
        matchesById = new HashMap<>();
        idCreator = new AtomicLong();
    }

    public Match createMatch(Team playerTeam, Team otherTeam) {
        long id = idCreator.incrementAndGet();
        Match match = new Match(id, ImmutableList.of(), playerTeam, otherTeam);
        matchesById.put(id, match);
        return match;
    }

    public Match getMatch(long id) {
        return matchesById.get(id);
    }

    // Creates new immutable match with same id and added innings. Replaces in the map
    public Match addInnings(long matchId, Innings innings) {
        Match match = matchesById.get(matchId);
        Preconditions.checkArgument(match != null, "Can't add innings to a match that doesn't exist");
        Match newMatch = match.withInnings(innings);
        matchesById.put(matchId, newMatch);
        return newMatch;
    }
}
