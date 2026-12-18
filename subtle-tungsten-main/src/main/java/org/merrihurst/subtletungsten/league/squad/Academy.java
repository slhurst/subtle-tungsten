package org.merrihurst.subtletungsten.league.squad;

import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.IntPredicate;
import java.util.OptionalInt;
import java.util.stream.Stream;

/**
 * Each club's academy: the youngsters it is bringing through. They aren't in its squad, so they can't play for it, and
 * they aren't paid, as the club's youth spending keeps them. A club promotes one to its squad on a youth contract,
 * and one still in the academy in the winter they turn {@value #LEAVING_AGE} leaves it, promoted or let go.
 *
 * @param clubs each club's academy players, by club id. A club with no entry has never had an academy, as in a career
 *              saved before there were any, and is given one the next winter
 * @param graduates the club each player promoted from an academy came through, by player id, for as long as they're in
 *                  the game. A career saved before this was kept reads as none
 */
public record Academy(Map<Integer, List<LeaguePlayer>> clubs, Map<Integer, Integer> graduates) {

    /** No club has an academy yet. */
    public static final Academy NONE = new Academy(Map.of());

    /** The age at which a youngster is too old for the academy. */
    public static final int LEAVING_AGE = 20;

    /** The most an academy holds. */
    public static final int MOST = 12;

    /**
     * The share of a season's first-team cricket that a year in an academy at the standard spending is worth to a
     * youngster's growth.
     */
    static final double STANDARD_CRICKET = 0.5;

    /**
     * How far below its division's typical player a youngster's potential may be for a computer club to keep them on
     * when they leave the academy.
     */
    static final int KEEPING_MARGIN = 5;

    public Academy {
        Map<Integer, List<LeaguePlayer>> copy = new HashMap<>();
        clubs.forEach((club, players) -> copy.put(club, List.copyOf(players)));
        clubs = Map.copyOf(copy);
        graduates = graduates == null ? Map.of() : Map.copyOf(graduates);
    }

    /**
     * Academies with no graduates yet.
     */
    public Academy(Map<Integer, List<LeaguePlayer>> clubs) {
        this(clubs, Map.of());
    }

    /**
     * @return whether the player came through the club's own academy
     */
    public boolean homeGrown(int playerId, int clubId) {
        Integer club = graduates.get(playerId);
        return club != null && club == clubId;
    }

    /**
     * @return the academies with the player promoted out of the club's, and remembered as its graduate
     */
    public Academy promoted(int playerId, int clubId) {
        Academy without = without(playerId);
        Map<Integer, Integer> more = new HashMap<>(graduates);
        more.put(playerId, clubId);
        return new Academy(without.clubs, more);
    }

    /**
     * @return the academies remembering only the graduates still in the game
     */
    public Academy keepingGraduates(IntPredicate inGame) {
        Map<Integer, Integer> kept = new HashMap<>();
        graduates.forEach((player, club) -> {
            if (inGame.test(player)) {
                kept.put(player, club);
            }
        });
        return new Academy(clubs, kept);
    }

    /**
     * @return the club's academy players, none if it has no academy
     */
    public List<LeaguePlayer> of(int clubId) {
        return clubs.getOrDefault(clubId, List.of());
    }

    /**
     * @return whether the club has ever had an academy
     */
    public boolean founded(int clubId) {
        return clubs.containsKey(clubId);
    }

    /**
     * @return the club whose academy the player is in, if any
     */
    public OptionalInt clubOf(int playerId) {
        for (var entry : clubs.entrySet()) {
            if (entry.getValue().stream().anyMatch(p -> p.id() == playerId)) {
                return OptionalInt.of(entry.getKey());
            }
        }
        return OptionalInt.empty();
    }

    public Optional<LeaguePlayer> player(int playerId) {
        return players().filter(p -> p.id() == playerId).findFirst();
    }

    /**
     * @return every club's academy players
     */
    public Stream<LeaguePlayer> players() {
        return clubs.values().stream().flatMap(List::stream);
    }

    public Academy with(int clubId, List<LeaguePlayer> players) {
        Map<Integer, List<LeaguePlayer>> changed = new HashMap<>(clubs);
        changed.put(clubId, players);
        return new Academy(changed, graduates);
    }

    /**
     * @return the academies without the player, wherever they were
     */
    public Academy without(int playerId) {
        Map<Integer, List<LeaguePlayer>> changed = new HashMap<>();
        clubs.forEach((club, players) -> changed.put(club, players.stream().filter(p -> p.id() != playerId)
                .toList()));
        return new Academy(changed, graduates);
    }

    /**
     * @param backing what the club spends on its youngsters against its division's standard, 1 for the standard
     * @param fullSeason the appearances a regular makes in a full season ({@link PlayerModel#fullSeason})
     * @return the appearances a year in the academy is worth to a youngster's growth (see {@link PlayerModel#winter}):
     * half a season's at the standard spending, a full season's at double it, and nothing for nothing
     */
    public static int cricket(double backing, int fullSeason) {
        return (int) Math.round(Math.clamp(fullSeason * STANDARD_CRICKET * backing, 0, fullSeason));
    }

    /**
     * @param typical the typical ability of the club's division
     * @return whether a computer club offers the youngster a contract when they leave the academy, which it does if they
     * may grow into a player at its level
     */
    public static boolean worthKeeping(LeaguePlayer player, double typical) {
        return player.potential() >= typical - KEEPING_MARGIN;
    }

    /**
     * @return whether they must leave the academy this winter, promoted or let go
     */
    public static boolean leaving(LeaguePlayer player) {
        return player.age() >= LEAVING_AGE;
    }
}
