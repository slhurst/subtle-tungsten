package org.merrihurst.subtletungsten.league;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.PlayerPerformance;
import org.merrihurst.subtletungsten.model.league.SideScore;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Works out from a match's balls what a fixture's result records.
 */
final class Scoring {

    private Scoring() {
    }

    private static List<Over> oversOf(Innings innings) {
        List<Over> overs = new ArrayList<>(innings.getOvers());
        PartOver partOver = innings.getPartOver();
        if (partOver != null) {
            overs.add(new Over(partOver.bowler(), partOver.balls(), partOver.striker(), partOver.nonStriker()));
        }
        return overs;
    }

    static int legalBalls(Innings innings) {
        return oversOf(innings).stream().mapToInt(Over::legalBalls).sum();
    }

    /**
     * @return every delivery of the match, wides and no-balls included
     */
    static int ballsIn(Match match) {
        return match.inningses().stream().flatMap(i -> oversOf(i).stream()).mapToInt(o -> o.ballResults().size()).sum();
    }

    /**
     * @return the balls the innings' runs count over for net run rate: its full allocation if it was bowled out
     */
    static int netRunRateBalls(Innings innings) {
        return innings.isAllOut() && !innings.getMatchType().isMultiDay() ? innings.getMaxOvers() * 6
                : legalBalls(innings);
    }

    static SideScore score(Match match, Team team) {
        int runs = 0;
        int wickets = 0;
        int balls = 0;
        for (Innings innings : match.inningses()) {
            if (innings.getBattingTeam().equals(team)) {
                runs += innings.getRuns();
                wickets += innings.getWickets();
                balls += netRunRateBalls(innings);
            }
        }
        return new SideScore(runs, wickets, balls);
    }

    /**
     * @return the days of the match on which a ball was bowled
     */
    static int daysPlayed(Match match) {
        if (!match.type().isMultiDay()) {
            return ballsIn(match) == 0 ? 0 : 1;
        }
        Set<Integer> days = new HashSet<>();
        for (int i = 0; i < match.inningses().size(); i++) {
            int elapsed = match.oversElapsedBefore(i);
            for (int over = 0; over < oversOf(match.inningses().get(i)).size(); over++) {
                days.add(elapsed / match.type().getOversPerDay() + 1);
                elapsed = Stoppage.playResumes(match.weather().stoppages(), elapsed + 1);
            }
        }
        return days.size();
    }

    /**
     * @return a performance for each of the eleven, in batting order
     */
    static List<PlayerPerformance> performances(Match match, FixtureSide side) {
        Map<Player, Tally> tallies = new HashMap<>();
        side.xi().forEach(p -> tallies.put(p.player(), new Tally()));
        for (Innings innings : match.inningses()) {
            count(innings, tallies);
        }
        return side.xi().stream().map(p -> performance(p, side.clubId(), tallies.get(p.player()))).toList();
    }

    /**
     * Adds an innings to the tallies of whichever of its players have one.
     */
    private static void count(Innings innings, Map<Player, Tally> tallies) {
        Map<Player, Integer> scores = new HashMap<>();
        Map<Player, Integer> wicketsTaken = new HashMap<>();
        Set<Player> dismissed = new HashSet<>();
        for (Over over : oversOf(innings)) {
            Tally bowler = tallies.get(over.bowler());
            for (BallResult ball : over.ballResults()) {
                scores.merge(ball.batter(), ball.batterRuns(), Integer::sum);
                if (ball.nonStriker() != null) {
                    scores.merge(ball.nonStriker(), 0, Integer::sum);
                }
                Tally batter = tallies.get(ball.batter());
                if (batter != null && ball.faced()) {
                    batter.ballsFaced++;
                }
                if (bowler != null) {
                    bowler.ballsBowled += ball.isLegal() ? 1 : 0;
                    bowler.runsConceded += ball.bowlerRuns();
                }
                if (!ball.wicket()) {
                    continue;
                }
                dismissed.add(ball.dismissed());
                scores.merge(ball.dismissed(), 0, Integer::sum);
                if (bowler != null && ball.wicketType() != null && ball.wicketType().bowlerCredit) {
                    wicketsTaken.merge(over.bowler(), 1, Integer::sum);
                }
                Tally fielder = ball.fielder() == null ? null : tallies.get(ball.fielder());
                if (fielder != null && ball.wicketType() == WicketType.CAUGHT) {
                    fielder.catches++;
                } else if (fielder != null && ball.wicketType() == WicketType.STUMPED) {
                    fielder.stumpings++;
                }
            }
        }
        scores.forEach((player, runs) -> {
            Tally tally = tallies.get(player);
            if (tally != null) {
                tally.innings++;
                tally.dismissals += dismissed.contains(player) ? 1 : 0;
                tally.runs += runs;
                tally.highScore = Math.max(tally.highScore, runs);
            }
        });
        wicketsTaken.forEach((player, wickets) -> {
            Tally tally = tallies.get(player);
            tally.wickets += wickets;
            tally.bestWickets = Math.max(tally.bestWickets, wickets);
        });
    }

    private static PlayerPerformance performance(LeaguePlayer player, int clubId, Tally t) {
        return new PlayerPerformance(player.id(), clubId, t.innings, t.dismissals, t.runs, t.ballsFaced, t.highScore,
                t.ballsBowled, t.runsConceded, t.wickets, t.bestWickets, t.catches, t.stumpings);
    }

    private static final class Tally {
        private int innings;
        private int dismissals;
        private int runs;
        private int ballsFaced;
        private int highScore;
        private int ballsBowled;
        private int runsConceded;
        private int wickets;
        private int bestWickets;
        private int catches;
        private int stumpings;
    }
}
