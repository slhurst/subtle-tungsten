package org.merrihurst.subtletungsten.league.cricket.records;

import org.merrihurst.subtletungsten.league.cricket.InningsScore;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.merrihurst.subtletungsten.league.extension.Extension;
import org.merrihurst.subtletungsten.model.Dismissals;
import org.merrihurst.subtletungsten.model.HeadToHead;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Who has got whom out in a career, by player id. It's kept only of the matches of the side the user manages, as the
 * pairs of the whole game would grow a save by thousands of entries a season, and it's those matches where it shows.
 *
 * @param byBatter by batter's id, then by bowler's id
 */
public record Matchups(Map<Integer, Map<Integer, Dismissals>> byBatter) {

    public static final Matchups EMPTY = new Matchups(Map.of());

    /**
     * The matchups' slot on a career, which only cricket's careers have.
     */
    public static final Extension<Matchups> EXTENSION = new Extension<>("matchups", Matchups.class, EMPTY);

    public Matchups {
        byBatter = byBatter == null ? Map.of() : Map.copyOf(byBatter);
    }

    public Dismissals of(int batter, int bowler) {
        return byBatter.getOrDefault(batter, Map.of()).getOrDefault(bowler, Dismissals.NONE);
    }

    /**
     * @return the bowlers who have got the batter out, by id
     */
    public Map<Integer, Dismissals> bowlersOf(int batter) {
        return byBatter.getOrDefault(batter, Map.of());
    }

    /**
     * @return the batters the bowler has got out, by id
     */
    public Map<Integer, Dismissals> victimsOf(int bowler) {
        Map<Integer, Dismissals> victims = new HashMap<>();
        byBatter.forEach((batter, bowlers) -> {
            Dismissals dismissals = bowlers.get(bowler);
            if (dismissals != null) {
                victims.put(batter, dismissals);
            }
        });
        return victims;
    }

    /**
     * @return these with the wickets of the results added
     */
    public Matchups after(Collection<FixtureResult> results) {
        Map<Integer, Map<Integer, Dismissals>> updated = new HashMap<>(byBatter);
        for (FixtureResult result : results) {
            for (InningsScore innings : ScoreSummary.of(result).innings()) {
                for (InningsScore.Dismissal d : innings.dismissals()) {
                    Map<Integer, Dismissals> bowlers = new HashMap<>(updated.getOrDefault(d.batterId(), Map.of()));
                    bowlers.merge(d.bowlerId(), new Dismissals(1, d.atStumps() ? 1 : 0), Dismissals::plus);
                    updated.put(d.batterId(), Map.copyOf(bowlers));
                }
            }
        }
        return new Matchups(updated);
    }

    /**
     * @return these without the pairs of anyone who isn't among {@code players}, as they'll never meet again
     */
    public Matchups among(Set<Integer> players) {
        Map<Integer, Map<Integer, Dismissals>> kept = new HashMap<>();
        byBatter.forEach((batter, bowlers) -> {
            if (!players.contains(batter)) {
                return;
            }
            Map<Integer, Dismissals> still = new HashMap<>(bowlers);
            still.keySet().retainAll(players);
            if (!still.isEmpty()) {
                kept.put(batter, Map.copyOf(still));
            }
        });
        return new Matchups(kept);
    }

    /**
     * @return what's known between the players, by their names, for a match between them
     */
    public HeadToHead between(List<LeaguePlayer> players) {
        Map<Integer, String> names = new HashMap<>();
        players.forEach(p -> names.put(p.id(), p.name()));
        Map<String, Map<String, Dismissals>> known = new HashMap<>();
        names.forEach((batter, name) -> bowlersOf(batter).forEach((bowler, dismissals) -> {
            if (names.containsKey(bowler)) {
                known.computeIfAbsent(name, _ -> new HashMap<>()).put(names.get(bowler), dismissals);
            }
        }));
        return new HeadToHead(known);
    }
}
