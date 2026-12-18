package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.sport.StatBook;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Cricket's {@link StatBook}: a player's batting and bowling, each their overall rating, and a wicketkeeper's keeping,
 * as the career's pages showed them before they took them from the sport. It holds nothing, so one serves every
 * career.
 */
public final class CricketStatBook implements StatBook {

    public static final CricketStatBook INSTANCE = new CricketStatBook();

    static final Rating BATTING = new Rating("BATTING", "Bat", "Batting rating", "batting");
    static final Rating BOWLING = new Rating("BOWLING", "Bowl", "Bowling rating", "bowling");

    private static final List<Rating> RATINGS = List.of(BATTING, BOWLING);

    private CricketStatBook() {
    }

    @Override
    public List<Rating> ratings() {
        return RATINGS;
    }

    @Override
    public List<Rated> rate(LeaguePlayer player) {
        Player cricketer = Cricketer.player(player);
        return List.of(new Rated(BATTING, cricketer.battingAttributes().overallRating()),
                new Rated(BOWLING, cricketer.bowlingAttributes().overallRating()));
    }

    @Override
    public String speciality(LeaguePlayer player) {
        return Cricketer.player(player).wicketkeeper() ? "wicketkeeper" : null;
    }

    /**
     * @return their batting and bowling, how they bowl, and a wicketkeeper's keeping, since everyone has a keeping
     * rating but only a keeper's means anything to a club
     */
    @Override
    public List<String> summary(LeaguePlayer player) {
        Player cricketer = Cricketer.player(player);
        List<String> said = new ArrayList<>();
        rate(player).forEach(rated -> said.add(rated.rating().noun() + " " + rated.value()));
        said.add(cricketer.bowlingAttributes().bowlingType());
        if (cricketer.wicketkeeper()) {
            said.add("keeping " + cricketer.fielding().keeping());
        }
        return List.copyOf(said);
    }
}
