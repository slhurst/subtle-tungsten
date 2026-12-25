package org.merrihurst.subtletungsten.model;

import java.util.Map;
import java.util.stream.Collectors;

/**
 * Who has got whom out before a match, among those playing in it. Players are named, as a match tells them apart by
 * name. It shapes only what captains and bowlers choose, never the odds of a ball.
 *
 * @param byBatter by batter's name, then by bowler's name, the dismissals there have been
 */
public record HeadToHead(Map<String, Map<String, Dismissals>> byBatter) {

    public static final HeadToHead NONE = new HeadToHead(Map.of());

    public HeadToHead {
        byBatter = byBatter.entrySet().stream()
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, e -> Map.copyOf(e.getValue())));
    }

    public Dismissals of(String batter, String bowler) {
        return byBatter.getOrDefault(batter, Map.of()).getOrDefault(bowler, Dismissals.NONE);
    }

    /**
     * @return the batters the bowler has got out, by name
     */
    public Map<String, Dismissals> against(String bowler) {
        if (byBatter.isEmpty()) {
            // A match outside a career has no history, and a simulated one asks for every bowler before every over
            return Map.of();
        }
        return byBatter.entrySet().stream().filter(e -> e.getValue().containsKey(bowler))
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, e -> e.getValue().get(bowler)));
    }

    public boolean nothingKnown() {
        return byBatter.isEmpty();
    }
}
