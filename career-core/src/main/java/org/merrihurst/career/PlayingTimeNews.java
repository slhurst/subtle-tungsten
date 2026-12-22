package org.merrihurst.career;

import org.merrihurst.career.market.PlayerValuation;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.squad.PlayerModel;
import org.merrihurst.career.squad.PlayerModel.PlayingTime;

import java.util.ArrayList;
import java.util.List;

/**
 * What the user is told of how their young players' playing time told on their growth over the winter: who came on
 * for playing regularly, and who grew slowly for sitting out. The sport decides who's worth telling of
 * ({@link PlayerModel#playingTime}); this only gathers and words it, one item each, so that a big squad doesn't push the
 * rest of the winter's news off the page.
 */
final class PlayingTimeNews {
    private final List<String> regulars = new ArrayList<>();
    private final List<String> satOut = new ArrayList<>();

    /**
     * Notes one of the user's players who stays in the game after the winter.
     *
     * @param before the player before the winter
     * @param older  the same player after it
     */
    void note(PlayerModel model, LeaguePlayer before, LeaguePlayer older, PlayerModel.Season season) {
        PlayingTime time = model.playingTime(older, season);
        if (time == PlayingTime.REGULAR) {
            regulars.add(older.name() + " (" + older.age() + ", ability " + PlayerValuation.ability(before) + " to "
                    + PlayerValuation.ability(older) + ")");
        } else if (time == PlayingTime.SAT_OUT) {
            satOut.add(older.name() + " (" + older.age() + ", " + season.appearances()
                    + (season.appearances() == 1 ? " appearance)" : " appearances)"));
        }
    }

    /**
     * @return the items to add to the news, none if there's nothing to tell
     */
    List<NewsItem> items(int season, int week) {
        List<NewsItem> items = new ArrayList<>();
        if (!regulars.isEmpty()) {
            items.add(new NewsItem(season, week, "Regular first-team action brought on your young players over the "
                    + "winter: " + String.join(", ", regulars)));
        }
        if (!satOut.isEmpty()) {
            items.add(new NewsItem(season, week, "Some of your young players grew slowly over the winter for want of "
                    + "first-team action: " + String.join(", ", satOut)));
        }
        return items;
    }
}
