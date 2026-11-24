package org.merrihurst.subtletungsten.web;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A view of one innings for display: batting card and bowling figures.
 */
public record Scorecard(String battingTeamName, String bowlingTeamName, int runs, int wickets, int overCount,
                        List<Batter> batters, List<String> didNotBat, List<Bowler> bowlers) {

    public record Batter(String name, String dismissal, int runs, int balls, int fours, int sixes) {
    }

    public record Bowler(String name, int overs, int maidens, int runs, int wickets) {
    }

    /**
     * How a batter was out, in scorecard notation, e.g. {@code c Smith b Jones}, {@code lbw b Jones} or {@code run out (Smith)}.
     */
    public static String dismissal(BallResult ball, Player bowler) {
        if (ball.wicketType() == null) {
            return "out";
        }
        String fielder = ball.fielder() == null ? null : ball.fielder().name();
        return switch (ball.wicketType()) {
            case CAUGHT -> fielder == null ? "caught b " + bowler.name()
                    : fielder.equals(bowler.name()) ? "c & b " + bowler.name() : "c " + fielder + " b " + bowler.name();
            case STUMPED -> fielder == null ? "stumped b " + bowler.name() : "st " + fielder + " b " + bowler.name();
            case RUN_OUT -> fielder == null ? "run out" : "run out (" + fielder + ")";
            default -> {
                String how = ball.wicketType().name().toLowerCase(Locale.ROOT).replace('_', ' ');
                yield ball.wicketType().bowlerCredit ? how + " b " + bowler.name() : how;
            }
        };
    }

    public static Scorecard of(Innings innings) {
        List<Over> overs = innings.getOvers();

        Map<String, int[]> batting = new LinkedHashMap<>(); // runs, balls, fours, sixes
        Map<String, String> dismissals = new LinkedHashMap<>();
        Map<String, int[]> bowling = new LinkedHashMap<>(); // overs, maidens, runs, wickets
        for (Over over : overs) {
            int[] figures = bowling.computeIfAbsent(over.bowler().name(), k -> new int[4]);
            int overRuns = 0;
            figures[0]++;
            for (BallResult ball : over.ballResults()) {
                int[] b = batting.computeIfAbsent(ball.batter().name(), k -> new int[4]);
                b[0] += ball.runs();
                b[1]++;
                if (ball.runs() == 4) b[2]++;
                if (ball.runs() == 6) b[3]++;
                overRuns += ball.runs();
                if (ball.wicket()) {
                    String how = dismissal(ball, over.bowler());
                    if (ball.wicketType() != null && ball.wicketType().bowlerCredit) {
                        figures[3]++;
                    }
                    dismissals.put(ball.batter().name(), how);
                }
            }
            figures[2] += overRuns;
            if (overRuns == 0) figures[1]++;
        }

        // Batters still in at the end of the innings (not out)
        if (!overs.isEmpty()) {
            Over last = overs.getLast();
            for (Player p : new Player[]{last.nextOverStriker(), last.nextOverNonStriker()}) {
                if (p != null) {
                    batting.computeIfAbsent(p.name(), k -> new int[4]);
                    dismissals.putIfAbsent(p.name(), "not out");
                }
            }
        }

        List<Batter> batters = new ArrayList<>();
        List<String> didNotBat = new ArrayList<>();
        for (Player p : innings.getBattingTeam().players()) {
            int[] b = batting.get(p.name());
            if (b == null) {
                didNotBat.add(p.name());
            } else {
                batters.add(new Batter(p.name(), dismissals.getOrDefault(p.name(), ""), b[0], b[1], b[2], b[3]));
            }
        }
        List<Bowler> bowlers = new ArrayList<>();
        bowling.forEach((name, f) -> bowlers.add(new Bowler(name, f[0], f[1], f[2], f[3])));

        return new Scorecard(innings.getBattingTeam().name(), innings.getBowlingTeam().name(),
                innings.getRuns(), innings.getWickets(), overs.size(), batters, didNotBat, bowlers);
    }
}
