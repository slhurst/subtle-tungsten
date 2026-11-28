package org.merrihurst.subtletungsten.model.scorekeeping;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A view of one innings for display: batting card and bowling figures.
 */
public record Scorecard(String battingTeamName, String bowlingTeamName, int runs, int wickets, String overs,
                        String runsPerOver, List<Batter> batters, List<String> didNotBat, List<Bowler> bowlers,
                        boolean declared, String lead) {

    public record Batter(String name, String dismissal, int runs, int balls, int fours, int sixes) {
    }

    public record Bowler(String name, String overs, int maidens, int runs, int wickets) {
    }

    private static final int BALLS_PER_OVER = 6;

    /**
     * @return the overs bowled in cricket notation: completed overs, then the balls of any partial over,
     * e.g. {@code 19.3} for 19 overs and 3 balls, or {@code 20} for exactly 20 overs
     */
    public static String formatOvers(int balls) {
        int partial = balls % BALLS_PER_OVER;
        return partial == 0 ? Integer.toString(balls / BALLS_PER_OVER) : balls / BALLS_PER_OVER + "." + partial;
    }

    /**
     * @return the runs scored per over bowled, to two decimal places, e.g. {@code 7.50} for 15 runs in 2 overs, or
     * {@code -} if no balls have been bowled yet
     */
    public static String formatRunsPerOver(int runs, int balls) {
        return balls == 0 ? "-" : String.format(Locale.ROOT, "%.2f", runs * (double) BALLS_PER_OVER / balls);
    }

    /**
     * How a batter was out, in scorecard notation, e.g. {@code c Smith b Jones}, {@code lbw b Jones}, {@code b Jones} or {@code run out (Smith)}.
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
            case BOWLED -> "b " + bowler.name();
            case RUN_OUT -> fielder == null ? "run out" : "run out (" + fielder + ")";
            default -> {
                String how = ball.wicketType().name().toLowerCase(Locale.ROOT).replace('_', ' ');
                yield ball.wicketType().bowlerCredit ? how + " b " + bowler.name() : how;
            }
        };
    }

    public static Scorecard of(Innings innings) {
        List<Over> overs = new ArrayList<>(innings.getOvers());
        PartOver partOver = innings.getPartOver();
        if (partOver != null) {
            // Shown like a finished over, so the batter still in is not out and the bowler's figures include it
            overs.add(new Over(partOver.bowler(), partOver.balls(), partOver.striker(), partOver.nonStriker()));
        }

        Map<String, int[]> batting = new LinkedHashMap<>(); // runs, balls, fours, sixes
        Map<String, String> dismissals = new LinkedHashMap<>();
        Map<String, int[]> bowling = new LinkedHashMap<>(); // balls, maidens, runs, wickets
        int totalBalls = 0;
        for (Over over : overs) {
            int[] figures = bowling.computeIfAbsent(over.bowler().name(), k -> new int[4]);
            int overRuns = 0;
            figures[0] += over.ballResults().size();
            totalBalls += over.ballResults().size();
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
            if (overRuns == 0 && over.ballResults().size() == BALLS_PER_OVER) figures[1]++; // a part-over can't be a maiden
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

        // In the order they came in: the two openers first, then each new batter. A new batter always faces the
        // next ball, so for them the first ball faced is when they came in
        List<String> arrivals = new ArrayList<>();
        List<Player> openers = innings.getBattingTeam().players();
        for (Player opener : openers.subList(0, Math.min(2, openers.size()))) {
            if (batting.containsKey(opener.name())) {
                arrivals.add(opener.name());
            }
        }
        for (String name : batting.keySet()) {
            if (!arrivals.contains(name)) {
                arrivals.add(name);
            }
        }
        List<Batter> batters = new ArrayList<>();
        for (String name : arrivals) {
            int[] b = batting.get(name);
            batters.add(new Batter(name, dismissals.getOrDefault(name, ""), b[0], b[1], b[2], b[3]));
        }
        List<String> didNotBat = new ArrayList<>();
        for (Player p : innings.getBattingTeam().players()) {
            if (!batting.containsKey(p.name())) {
                didNotBat.add(p.name());
            }
        }
        List<Bowler> bowlers = new ArrayList<>();
        bowling.forEach((name, f) -> bowlers.add(new Bowler(name, formatOvers(f[0]), f[1], f[2], f[3])));

        return new Scorecard(innings.getBattingTeam().name(), innings.getBowlingTeam().name(),
                innings.getRuns(), innings.getWickets(), formatOvers(totalBalls),
                formatRunsPerOver(innings.getRuns(), totalBalls), batters, didNotBat, bowlers, innings.isDeclared(), "");
    }

    /**
     * @return a copy showing the lead after this innings, e.g. {@code Essex lead by 12}, or empty if there is none to show
     */
    public Scorecard withLead(String lead) {
        return new Scorecard(battingTeamName, bowlingTeamName, runs, wickets, overs, runsPerOver, batters, didNotBat, bowlers, declared, lead);
    }
}
