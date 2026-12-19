package org.merrihurst.subtletungsten.league.cricket.history;

import org.merrihurst.subtletungsten.league.career.Beginning;
import org.merrihurst.subtletungsten.league.career.Beginnings;
import org.merrihurst.subtletungsten.league.career.Honour;
import org.merrihurst.subtletungsten.league.career.Purpose;
import org.merrihurst.subtletungsten.league.career.Streams;
import org.merrihurst.subtletungsten.league.finance.Popularity;
import org.merrihurst.subtletungsten.league.history.History;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.ClubSide;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Where a new career's world begins: the League as its history left it, in the season after the last one played, with
 * each club's ground, following and bank balance as that history gave them.
 */
@Component
public final class PreHistoryBeginnings implements Beginnings {

    private final PreHistory history;
    private final ClubRepository clubs;

    public PreHistoryBeginnings(PreHistory history, ClubRepository clubs) {
        this.history = history;
        this.clubs = clubs;
    }

    /**
     * How many seeds' beginnings are kept. The club picker works out where each club would start for the seed it
     * offers, and founding then asks for the same one, so a few are enough that it's played once.
     */
    static final int KEPT = 4;

    private final Map<Long, Beginning> recent = new java.util.LinkedHashMap<>(8, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Beginning> eldest) {
            return size() > KEPT;
        }
    };

    @Override
    public Beginning begin(List<Club> pyramid, long seed) {
        synchronized (recent) {
            Beginning kept = recent.get(seed);
            if (kept != null) {
                return kept;
            }
        }
        Beginning played = play(pyramid, seed);
        synchronized (recent) {
            recent.put(seed, played);
        }
        return played;
    }

    private Beginning play(List<Club> pyramid, long seed) {
        Map<Integer, Ground> grounds = new HashMap<>();
        pyramid.forEach(club -> grounds.put(club.id(), clubs.ground(club.id())));
        History played = history.play(pyramid, clubs.rivalries(), grounds, seed, Set.of(), clubs.northing());
        Map<Integer, Long> balances = new HashMap<>();
        Map<Integer, Popularity> popularity = new HashMap<>();
        played.clubs().forEach((id, legacy) -> {
            balances.put(id, legacy.cash());
            popularity.put(id, new Popularity(legacy.popularity()));
        });
        List<Honour> honours = played.seasons().stream().map(PreHistoryBeginnings::honour).toList();
        return new Beginning(played.lastSeason() + 1, played.startingDivisions(), balances, popularity,
                played.grounds(), honours, Optional.of(played));
    }

    public static Honour honour(History.Season season) {
        Map<Division, Integer> champions = new HashMap<>();
        season.tables().forEach((division, order) -> champions.put(division, order.getFirst()));
        return new Honour(season.year(), champions, season.cupWinner(), season.moves());
    }

    /** The women's generator's second argument after the season, for the Women's League's history. */
    private static final int WOMENS_HISTORY = 10;

    @Override
    public Women women(long seed, int firstSeason) {
        Map<ClubSide, Club> sides = new HashMap<>();
        for (ClubSide side : clubs.sides(Category.WOMEN)) {
            sides.put(side, clubs.club(side.clubId()));
        }
        WomensPreHistory.Played played = WomensPreHistory.play(sides, firstSeason - 1,
                Streams.of(seed, Purpose.WOMEN, firstSeason, WOMENS_HISTORY), clubs.northing());
        return new Women(played.startingDivisions(),
                played.seasons().stream().map(PreHistoryBeginnings::honour).toList());
    }

}
