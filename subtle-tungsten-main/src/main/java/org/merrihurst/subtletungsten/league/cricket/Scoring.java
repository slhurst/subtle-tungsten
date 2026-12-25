package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.subtletungsten.engine.PartnershipTally;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Works out from a match's balls what a fixture's result records.
 */
final class Scoring {

    /**
     * How many of an innings' batters and bowlers its summary scorecard keeps, as a television summary shows.
     */
    static final int CARD_BATTERS = 4;
    static final int CARD_BOWLERS = 3;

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
        return innings.isAllOut() && !innings.getMatchType().isMultiDay() ? innings.getMaxOvers()
                * innings.getMatchType().ballsPerOver()
                : legalBalls(innings);
    }

    /**
     * As {@link #netRunRateBalls(Innings)}, except where rain revised the target of a limited-overs chase. The side
     * batting first then counts as scoring one short of the target off the chasing side's overs, as in the laws. Its
     * score stays as it was, so the balls are those over which its runs make that rate.
     */
    private static int netRunRateBalls(Match match, Innings innings) {
        Innings last = match.getLatestInnings();
        boolean revised = !match.type().isMultiDay() && match.inningses().size() == 2 && innings != last
                && last.getRunsToWin() != null && last.getRunsToWin() != innings.getRuns() + 1
                && last.getRunsToWin() > 1;
        return revised ? (int) Math.round(innings.getRuns() * (double) last.getMaxOvers()
                * last.getMatchType().ballsPerOver() / (last.getRunsToWin() - 1))
                : netRunRateBalls(innings);
    }

    static SideScore score(Match match, Team team) {
        int runs = 0;
        int wickets = 0;
        int balls = 0;
        for (Innings innings : match.inningses()) {
            if (innings.getBattingTeam().equals(team)) {
                runs += innings.getRuns();
                wickets += innings.getWickets();
                balls += netRunRateBalls(match, innings);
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
     * @return a performance for each of the 22, the home side's in batting order and then the away side's
     */
    static List<PlayerPerformance> performances(Match match, FixtureSide home, FixtureSide away) {
        Map<Player, Tally> tallies = new HashMap<>();
        home.xi().forEach(p -> tallies.put(Cricketer.player(p), new Tally()));
        away.xi().forEach(p -> tallies.put(Cricketer.player(p), new Tally()));
        List<PlayerPerformance> performances = new ArrayList<>();
        if (tallies.size() < home.xi().size() + away.xi().size()) {
            // Two players of one name, whom one count would take for one player
            performances.addAll(performances(match, home));
            performances.addAll(performances(match, away));
            return performances;
        }
        // The match is gone through once for both sides, where each side's count went through all of it
        countAll(match, tallies);
        Player homeCaptain = home.team().captain();
        Player awayCaptain = away.team().captain();
        PitchType pitch = match.surface().type();
        home.xi().forEach(p -> performances.add(performance(p, home.clubId(), homeCaptain,
                tallies.get(Cricketer.player(p)), pitch)));
        away.xi().forEach(p -> performances.add(performance(p, away.clubId(), awayCaptain,
                tallies.get(Cricketer.player(p)), pitch)));
        return performances;
    }

    /**
     * @return a performance for each of the eleven, in batting order
     */
    static List<PlayerPerformance> performances(Match match, FixtureSide side) {
        Map<Player, Tally> tallies = new HashMap<>();
        side.xi().forEach(p -> tallies.put(Cricketer.player(p), new Tally()));
        countAll(match, tallies);
        Player captain = side.team().captain();
        PitchType pitch = match.surface().type();
        return side.xi().stream().map(p -> performance(p, side.clubId(), captain, tallies.get(Cricketer.player(p)),
                pitch)).toList();
    }

    private static void countAll(Match match, Map<Player, Tally> tallies) {
        for (int i = 0; i < match.inningses().size(); i++) {
            count(match.inningses().get(i), i + 1, tallies);
        }
    }

    /**
     * @return each innings of the match, in the order played, with its leading batters and bowlers
     */
    static List<InningsScore> innings(Match match, FixtureSide home, FixtureSide away) {
        // Told apart by name, as the user's match needn't give its teams the clubs' ids. Names are unique across a
        // fixture's two XIs, which resultOf relies on too
        Map<String, LeaguePlayer> players = new HashMap<>();
        Map<String, Integer> clubs = new HashMap<>();
        for (FixtureSide side : List.of(home, away)) {
            side.xi().forEach(p -> {
                players.put(p.name(), p);
                clubs.put(p.name(), side.clubId());
            });
        }
        return match.inningses().stream().map(i -> inningsScore(i, players, clubs)).toList();
    }

    private static InningsScore inningsScore(Innings innings, Map<String, LeaguePlayer> players,
                                             Map<String, Integer> clubs) {
        // In the order they came in, for a stable order between equal scores
        Map<Player, int[]> batting = new LinkedHashMap<>(); // runs, balls
        Map<Player, int[]> bowling = new LinkedHashMap<>(); // balls, runs, wickets
        Set<Player> dismissed = new HashSet<>();
        int balls = 0;
        Player facing = null;
        int[] batter = null;
        Player backingUp = null;
        PartnershipTally partnerships = new PartnershipTally();
        List<InningsScore.Dismissal> dismissals = new ArrayList<>();
        for (Over over : oversOf(innings)) {
            int[] bowler = bowling.computeIfAbsent(over.bowler(), _ -> new int[3]);
            balls += over.legalBalls();
            for (BallResult ball : over.ballResults()) {
                partnerships.add(ball);
                // The same pair bat ball after ball, so each is only looked up when it isn't who it was last ball
                if (batter == null || ball.batter() != facing) {
                    facing = ball.batter();
                    batter = batting.computeIfAbsent(facing, _ -> new int[2]);
                }
                if (ball.nonStriker() != null && ball.nonStriker() != backingUp) {
                    backingUp = ball.nonStriker();
                    batting.computeIfAbsent(backingUp, _ -> new int[2]);
                }
                batter[0] += ball.batterRuns();
                batter[1] += ball.faced() ? 1 : 0;
                bowler[0] += ball.isLegal() ? 1 : 0;
                bowler[1] += ball.bowlerRuns();
                if (ball.wicket()) {
                    dismissed.add(ball.dismissed());
                    batting.computeIfAbsent(ball.dismissed(), _ -> new int[2]);
                    if (ball.wicketType() != null && ball.wicketType().bowlerCredit) {
                        bowler[2]++;
                        int batterId = idOf(ball.dismissed(), players);
                        int bowlerId = idOf(over.bowler(), players);
                        if (batterId != 0 && bowlerId != 0) {
                            dismissals.add(new InningsScore.Dismissal(batterId, bowlerId,
                                    ball.wicketType() == WicketType.BOWLED || ball.wicketType() == WicketType.LBW));
                        }
                    }
                }
            }
        }
        // Between equal scores the quicker is better, and between equal wickets the cheaper, as on the end page
        List<InningsScore.Batting> batters = batting.entrySet().stream()
                .sorted(Comparator.<Map.Entry<Player, int[]>>comparingInt(e -> -e.getValue()[0])
                        .thenComparingInt(e -> e.getValue()[1]))
                .limit(CARD_BATTERS)
                .map(e -> new InningsScore.Batting(idOf(e.getKey(), players), e.getKey().name(), e.getValue()[0],
                        e.getValue()[1], !dismissed.contains(e.getKey())))
                .toList();
        List<InningsScore.Bowling> bowlers = bowling.entrySet().stream()
                .sorted(Comparator.<Map.Entry<Player, int[]>>comparingInt(e -> -e.getValue()[2])
                        .thenComparingInt(e -> e.getValue()[1]))
                .limit(CARD_BOWLERS)
                .map(e -> new InningsScore.Bowling(idOf(e.getKey(), players), e.getKey().name(), e.getValue()[0],
                        e.getValue()[1], e.getValue()[2]))
                .toList();
        // A concussion replacement takes a batter's place in the side but isn't in the XI the clubs were told apart by,
        // so the side is known by the first of its players who is
        int club = innings.getBattingTeam().players().stream().map(p -> clubs.get(p.name()))
                .filter(Objects::nonNull).findFirst().orElse(0);
        return new InningsScore(club, innings.getRuns(), innings.getWickets(), balls,
                innings.isDeclared(), batters, bowlers, partnerships.stands().stream()
                .map(s -> new InningsScore.Partnership(s.wicket(), s.runs(), idOf(s.first(), players),
                        s.first().name(), idOf(s.second(), players), s.second().name(), s.unbroken()))
                .toList(), dismissals, innings.isAllOut());
    }

    private static int idOf(Player player, Map<String, LeaguePlayer> players) {
        LeaguePlayer known = players.get(player.name());
        return known == null ? 0 : known.id();
    }

    /**
     * Adds an innings to the tallies of whichever of its players have one.
     *
     * @param number which innings of the match it is, from 1
     */
    private static void count(Innings innings, int number, Map<Player, Tally> tallies) {
        // Everyone who batted, with their runs, balls faced and where they came in; the striker of the first ball is
        // found before its non-striker, so the openers are first and second
        Map<Player, int[]> scores = new HashMap<>();
        // Each bowler's legal balls in the innings
        Map<Player, Integer> bowled = new HashMap<>();
        Map<Player, Integer> wicketsTaken = new HashMap<>();
        Map<Player, Integer> conceded = new HashMap<>();
        Set<Player> dismissed = new HashSet<>();
        // The same pair bat ball after ball, so each is only looked up when it isn't who it was last ball
        Player facing = null;
        int[] score = null;
        Tally batter = null;
        Player backingUp = null;
        for (Over over : oversOf(innings)) {
            Tally bowler = tallies.get(over.bowler());
            int concededInOver = 0;
            for (BallResult ball : over.ballResults()) {
                if (score == null || ball.batter() != facing) {
                    facing = ball.batter();
                    score = scores.computeIfAbsent(facing, _ -> arrival(scores));
                    batter = tallies.get(facing);
                }
                score[0] += ball.batterRuns();
                score[1] += ball.faced() ? 1 : 0;
                if (ball.nonStriker() != null && ball.nonStriker() != backingUp) {
                    backingUp = ball.nonStriker();
                    scores.computeIfAbsent(backingUp, _ -> arrival(scores));
                }
                if (batter != null && ball.faced()) {
                    batter.ballsFaced++;
                }
                if (bowler != null) {
                    bowler.ballsBowled += ball.isLegal() ? 1 : 0;
                    bowled.merge(over.bowler(), ball.isLegal() ? 1 : 0, Integer::sum);
                    bowler.runsConceded += ball.bowlerRuns();
                    concededInOver += ball.bowlerRuns();
                }
                if (!ball.wicket()) {
                    continue;
                }
                dismissed.add(ball.dismissed());
                scores.computeIfAbsent(ball.dismissed(), _ -> arrival(scores));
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
            if (bowler != null && !over.ballResults().isEmpty()) {
                conceded.merge(over.bowler(), concededInOver, Integer::sum);
            }
        }
        scores.forEach((player, runs) -> {
            Tally tally = tallies.get(player);
            if (tally != null) {
                tally.innings++;
                tally.dismissals += dismissed.contains(player) ? 1 : 0;
                tally.runs += runs[0];
                tally.highScore = Math.max(tally.highScore, runs[0]);
                tally.knocks.add(new CricketFigures.Knock(number, runs[2], runs[0], runs[1],
                        dismissed.contains(player)));
            }
        });
        wicketsTaken.forEach((player, wickets) -> {
            Tally tally = tallies.get(player);
            tally.wickets += wickets;
            int runs = conceded.get(player);
            if (wickets > tally.bestWickets || wickets == tally.bestWickets && runs < tally.bestRuns) {
                tally.bestWickets = wickets;
                tally.bestRuns = runs;
            }
        });
        // Only bowlers with a tally are in the map, each of whom bowled a ball and so has what they conceded
        bowled.forEach((player, balls) -> tallies.get(player).spells.add(new CricketFigures.Spell(number, balls,
                conceded.getOrDefault(player, 0), wicketsTaken.getOrDefault(player, 0))));
    }

    /**
     * @return a batter's runs, balls faced and place in the order, the next after those who have come in already
     */
    private static int[] arrival(Map<Player, int[]> scores) {
        return new int[]{0, 0, scores.size() + 1};
    }

    /**
     * @param captain who captained the player's side as the match began, or {@code null} for nobody. A captain who
     *                hands over after a concussion still led the side, so it's their experience of the job
     */
    private static PlayerPerformance performance(LeaguePlayer player, int clubId, Player captain, Tally t,
                                                 PitchType pitch) {
        // Players are equal by name, which is unique across a fixture's two XIs (see innings)
        boolean captained = Cricketer.player(player).equals(captain);
        return new PlayerPerformance(player.id(), clubId, captained, new CricketFigures(t.innings, t.dismissals,
                t.runs, t.ballsFaced, t.highScore, t.ballsBowled, t.runsConceded, t.wickets, t.bestWickets, t.catches,
                t.stumpings, t.bestWickets == 0 ? null : t.bestRuns, t.knocks, t.spells, pitch));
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
        private int bestRuns;
        private int catches;
        private int stumpings;
        private final List<CricketFigures.Knock> knocks = new ArrayList<>();
        private final List<CricketFigures.Spell> spells = new ArrayList<>();
    }
}
