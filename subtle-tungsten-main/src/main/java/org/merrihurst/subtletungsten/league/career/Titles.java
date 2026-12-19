package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.history.History;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.league.Category;

import java.util.HashMap;
import java.util.Map;

/**
 * How many league titles and cups each club has won, the pre-history's and the career's together, so that the honours
 * page and a club's page can't disagree. The pre-history's totals stop at its last season, and the honours of the
 * career start after it, so nothing is counted twice.
 */
public final class Titles {

    private Titles() {
    }

    /**
     * @return the league titles each club has won, by club id; clubs with none are left out
     */
    public static Map<Integer, Integer> leagueTitles(Career career) {
        Map<Integer, Integer> totals = new HashMap<>();
        career.world().history().ifPresent(h -> h.clubs().forEach((id, legacy) -> {
            if (legacy.leagueTitles() > 0) {
                totals.put(id, legacy.leagueTitles());
            }
        }));
        int last = lastHistory(career);
        career.competition().honours().forEach(h -> h.champions().values().stream()
                .filter(c -> counted(h, c, last)).forEach(c -> totals.merge(c, 1, Integer::sum)));
        return totals;
    }

    /**
     * @return the Challenge Cups each club has won, by club id; clubs with none are left out
     */
    public static Map<Integer, Integer> cups(Career career) {
        Map<Integer, Integer> totals = new HashMap<>();
        career.world().history().ifPresent(h -> h.clubs().forEach((id, legacy) -> {
            if (legacy.cups() > 0) {
                totals.put(id, legacy.cups());
            }
        }));
        int last = lastHistory(career);
        career.competition().honours().stream().filter(h -> h.cupWinner() != 0 && counted(h, h.cupWinner(), last))
                .forEach(h -> totals.merge(h.cupWinner(), 1, Integer::sum));
        return totals;
    }

    /**
     * Whether an honour is counted from the honours rather than from the pre-history's totals: a men's club's after
     * the pre-history, and a women's side's always, as the women's history is kept only as its honours.
     */
    private static boolean counted(Honour honour, int side, int last) {
        return honour.season() > last || ClubIds.categoryOf(side) == Category.WOMEN;
    }

    private static int lastHistory(Career career) {
        return career.world().history().map(History::lastSeason).orElse(0);
    }
}
