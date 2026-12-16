package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.market.Bid;
import org.merrihurst.subtletungsten.league.squad.Selection;
import org.merrihurst.subtletungsten.model.league.Fixture;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the user has decided about their own club, for as long as it matters: the sides they've picked for fixtures yet to
 * be played, the bids other clubs have made for their players, which lapse when the window moves on, and how hard
 * they've pushed players over wages this week, and who they've made club captain; and the market searches they've saved,
 * which are the user's own and go with them from club to club.
 *
 * @param picks     each picked side, by the id of the fixture it's for
 * @param approaches the bids for the user's players that are waiting for an answer, the highest of each player's only
 * @param filters   the saved searches, in the order they were first saved
 * @param haggles   the low wage offers each player has had in the week they were last made one
 * @param clubCaptain the id of the player the user has appointed to captain the side whenever they play, or
 *                    {@code null} if the captain is chosen fixture by fixture, as a career saved before there were
 *                    club captains reads (see {@link Selection#captainedBy})
 */
public record Desk(Map<Long, Selection> picks, List<Bid> approaches, List<SavedFilter> filters,
                   List<Haggle> haggles, Integer clubCaptain) {

    /**
     * How many searches can be saved, which keeps the career's size and the market page in bounds.
     */
    public static final int MOST_FILTERS = 20;

    public static final Desk EMPTY = new Desk(Map.of(), List.of(), List.of(), List.of(), null);

    /**
     * @param offers how many offers the player has turned down in that week
     */
    public record Haggle(int playerId, int season, int week, int offers) {
    }

    public Desk {
        picks = picks == null ? Map.of() : Map.copyOf(picks);
        approaches = approaches == null ? List.of() : List.copyOf(approaches);
        filters = filters == null ? List.of() : List.copyOf(filters);
        haggles = haggles == null ? List.of() : List.copyOf(haggles);
    }

    /**
     * A desk with no saved searches and nobody haggled with.
     */
    public Desk(Map<Long, Selection> picks, List<Bid> approaches) {
        this(picks, approaches, List.of(), List.of(), null);
    }

    /**
     * @param captain the player to captain the side whenever they play, or {@code null} to go back to choosing the
     *                captain fixture by fixture
     */
    public Desk withClubCaptain(Integer captain) {
        return new Desk(picks, approaches, filters, haggles, captain);
    }

    public Desk withPick(long fixtureId, Selection selection) {
        Map<Long, Selection> updated = new HashMap<>(picks);
        updated.put(fixtureId, selection);
        return new Desk(updated, approaches, filters, haggles, clubCaptain);
    }

    public Desk withoutPick(long fixtureId) {
        Map<Long, Selection> updated = new HashMap<>(picks);
        updated.remove(fixtureId);
        return new Desk(updated, approaches, filters, haggles, clubCaptain);
    }

    public Desk withApproaches(List<Bid> newApproaches) {
        return new Desk(picks, newApproaches, filters, haggles, clubCaptain);
    }

    /**
     * Saves a search, in place of any of the same name, whatever its case.
     *
     * @throws IllegalStateException if it's a new name and there are {@value #MOST_FILTERS} already
     */
    public Desk withFilter(SavedFilter filter) {
        List<SavedFilter> updated = new ArrayList<>(filters);
        for (int i = 0; i < updated.size(); i++) {
            if (updated.get(i).name().equalsIgnoreCase(filter.name())) {
                updated.set(i, filter);
                return new Desk(picks, approaches, updated, haggles, clubCaptain);
            }
        }
        if (updated.size() >= MOST_FILTERS) {
            throw new IllegalStateException("You can't save more than " + MOST_FILTERS + " filters");
        }
        updated.add(filter);
        return new Desk(picks, approaches, updated, haggles, clubCaptain);
    }

    public Desk withoutFilter(String name) {
        return new Desk(picks, approaches, filters.stream().filter(f -> !f.name().equalsIgnoreCase(name)).toList(),
                haggles, clubCaptain);
    }

    /**
     * @return the desk as the user takes it to another club, without what belonged to the one they've left
     */
    public Desk forNewClub() {
        return new Desk(Map.of(), List.of(), filters, List.of(), null);
    }

    /**
     * @return how many offers the player has turned down this week
     */
    public int lowOffers(int playerId, int season, int week) {
        return haggles.stream().filter(h -> h.playerId() == playerId && h.season() == season && h.week() == week)
                .mapToInt(Haggle::offers).findFirst().orElse(0);
    }

    /**
     * @return the desk with one more offer turned down, and the earlier weeks' forgotten
     */
    public Desk withLowOffer(int playerId, int season, int week) {
        List<Haggle> updated = new ArrayList<>(haggles.stream()
                .filter(h -> h.season() == season && h.week() == week && h.playerId() != playerId).toList());
        updated.add(new Haggle(playerId, season, week, lowOffers(playerId, season, week) + 1));
        return new Desk(picks, approaches, filters, updated, clubCaptain);
    }

    /**
     * @return the desk once the fixtures have been played, which their picks were for
     */
    public Desk afterPlaying(List<Fixture> played) {
        Map<Long, Selection> updated = new HashMap<>(picks);
        played.forEach(f -> updated.remove(f.id()));
        return new Desk(updated, approaches, filters, haggles, clubCaptain);
    }

    /**
     * @return the approaches with the highest bid for each player, highest first
     */
    public static List<Bid> best(List<Bid> bids) {
        Map<Integer, Bid> highest = new HashMap<>();
        bids.forEach(b -> highest.merge(b.playerId(), b, (x, y) -> y.fee() > x.fee() ? y : x));
        return highest.values().stream().sorted(java.util.Comparator.comparingLong(Bid::fee).reversed()
                .thenComparingInt(Bid::playerId)).toList();
    }
}
