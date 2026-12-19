package org.merrihurst.subtletungsten.league.squad;

import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFigures;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.PlayerPerformance;
import org.merrihurst.subtletungsten.league.cricket.SideScore;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.ArrayList;
import java.util.List;

public final class SquadFixtures {
    private SquadFixtures() {
    }

    public static LeaguePlayer player(int id, int batting, int bowling, BowlingStyle style, boolean keeper, int age,
                               boolean overseas) {
        Player player = Players.named("Player " + id).batting(batting).bowling(bowling, BowlingArm.RIGHT, style)
                .keeper(keeper).build();
        return new LeaguePlayer(id, new Cricketer(player), age, "English", overseas, 80);
    }

    public static LeaguePlayer batter(int id, int rating) {
        return player(id, rating, 10, BowlingStyle.MEDIUM, false, 25, false);
    }

    public static LeaguePlayer quick(int id, int rating) {
        return player(id, 20, rating, BowlingStyle.FAST, false, 25, false);
    }

    public static LeaguePlayer spinner(int id, int rating) {
        return player(id, 20, rating, BowlingStyle.FINGER_SPIN, false, 25, false);
    }

    public static LeaguePlayer keeper(int id, int rating) {
        return player(id, rating, 5, BowlingStyle.MEDIUM, true, 25, false);
    }

    /** Two keepers, eight batters, seven quicks and three spinners. */
    public static List<Candidate> roster() {
        List<LeaguePlayer> players = new ArrayList<>();
        players.add(keeper(1, 55));
        players.add(keeper(2, 45));
        for (int i = 3; i <= 10; i++) {
            players.add(batter(i, 80 - i));
        }
        for (int i = 11; i <= 17; i++) {
            players.add(quick(i, 90 - i));
        }
        for (int i = 18; i <= 20; i++) {
            players.add(spinner(i, 80 - i));
        }
        return players.stream().map(p -> candidate(p, 0, true)).toList();
    }

    public static Candidate candidate(LeaguePlayer player, double load, boolean available) {
        return new Candidate(player, new PlayerCondition(0, load, 0, 0, 0), available);
    }

    public static Fixture fixture(CompetitionFormat format) {
        return new Fixture(1, 2030, 1, format, CountyPyramid.ONE, 0, 1, 2, false);
    }

    public static Fixture cupTie(int week) {
        return new Fixture(2, 2030, week, CricketFormats.ONE_DAY, null, 1, 1, 2, false);
    }

    public static PlayerPerformance performance(int id, int innings, int dismissals, int runs, int ballsBowled,
                                         int conceded, int wickets) {
        return new PlayerPerformance(id, 1, new CricketFigures(innings, dismissals, runs, runs * 2, runs, ballsBowled,
                conceded, wickets, wickets, 1, 0));
    }

    public static FixtureResult result(int days, PlayerPerformance... performances) {
        return new FixtureResult(1, Outcome.DRAW.between(1, 2), List.of(performances), "Drawn", days,
                new ScoreSummary(SideScore.NONE, SideScore.NONE));
    }
}
