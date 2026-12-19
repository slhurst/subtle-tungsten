package org.merrihurst.subtletungsten.league.groundspeople;

import java.util.TreeMap;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.pitch.PitchRequest;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The pitches people have asked for. The computer decides by rule each time, so only the user's are kept: a standing
 * request for each format, and a request for a single home fixture, which goes once it's played.
 *
 * @param standing by club, the type asked for in each format; a format not listed takes the pitch as it comes
 * @param single   by fixture id, the type asked for in place of the standing request
 */
public record PitchRequests(Map<Integer, Map<CompetitionFormat, PitchType>> standing, Map<Long, PitchType> single) {

    public static final PitchRequests NONE = new PitchRequests(Map.of(), Map.of());

    public PitchRequests {
        standing = standing == null ? Map.of() : standing.entrySet().stream()
                .filter(e -> !e.getValue().isEmpty())
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, e -> Map.copyOf(e.getValue())));
        single = single == null ? Map.of() : Map.copyOf(single);
    }

    /**
     * @return what the club asks for a fixture: its request for that fixture, or else its standing one for the format
     */
    public PitchRequest of(int clubId, long fixtureId, CompetitionFormat format) {
        PitchType one = single.get(fixtureId);
        return PitchRequest.of(one != null ? one : standing(clubId, format));
    }

    /**
     * @return the type the club asks for in a format, or {@code null} for none
     */
    public PitchType standing(int clubId, CompetitionFormat format) {
        return standing.getOrDefault(clubId, Map.of()).get(format);
    }

    /**
     * @param type the type to ask for, or {@code null} to take the pitch as it comes
     */
    public PitchRequests withStanding(int clubId, CompetitionFormat format, PitchType type) {
        Map<Integer, Map<CompetitionFormat, PitchType>> all = new HashMap<>(standing);
        Map<CompetitionFormat, PitchType> club = new TreeMap<>();
        club.putAll(standing.getOrDefault(clubId, Map.of()));
        if (type == null) {
            club.remove(format);
        } else {
            club.put(format, type);
        }
        all.put(clubId, club);
        return new PitchRequests(all, single);
    }

    /**
     * @param type the type to ask for, or {@code null} to go back to the standing request
     */
    public PitchRequests withSingle(long fixtureId, PitchType type) {
        Map<Long, PitchType> all = new HashMap<>(single);
        if (type == null) {
            all.remove(fixtureId);
        } else {
            all.put(fixtureId, type);
        }
        return new PitchRequests(standing, all);
    }

    /**
     * @return without the requests for fixtures that have been played
     */
    public PitchRequests without(Set<Long> played) {
        if (played.stream().noneMatch(single::containsKey)) {
            return this;
        }
        Map<Long, PitchType> left = new HashMap<>(single);
        played.forEach(left::remove);
        return new PitchRequests(standing, left);
    }

    /**
     * @return with only the standing requests, as at a season's end, when a single request for a fixture that was
     * never played has nothing left to ask for
     */
    public PitchRequests standingOnly() {
        return single.isEmpty() ? this : new PitchRequests(standing, Map.of());
    }
}
