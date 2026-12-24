package org.merrihurst.subtletungsten.model.scorekeeping;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.RetiredHurt;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A view of one innings for display: batting card, extras and bowling figures.
 */
public record Scorecard(String battingTeamName, String bowlingTeamName, int runs, int wickets, String overs,
                        String runsPerOver, List<Batter> batters, List<String> didNotBat, Extras extras,
                        List<Bowler> bowlers, boolean declared, String lead) {

    /**
     * @param strikeRate the runs scored per hundred balls faced, worked out up front so that it reaches the page in
     *                   the JSON as well as in the templates: see {@link #formatStrikeRate(int, int)}
     */
    public record Batter(String name, String dismissal, int runs, int balls, int fours, int sixes, String strikeRate) {
        public Batter(String name, String dismissal, int runs, int balls, int fours, int sixes) {
            this(name, dismissal, runs, balls, fours, sixes, formatStrikeRate(runs, balls));
        }
    }

    /**
     * @param economy the runs conceded per over, worked out up front as the strike rate is: see
     *                {@link #formatRunsPerOver(int, int, int)}
     * @param injured whether they broke down in the innings, so bowl no more in the match
     */
    public record Bowler(String name, String overs, int maidens, int runs, int wickets, String economy,
                         boolean injured) {
        /**
         * Figures from six-ball overs, as the hundred's aren't.
         */
        public Bowler(String name, String overs, int maidens, int runs, int wickets) {
            this(name, overs, maidens, runs, wickets, formatRunsPerOver(runs, balls(overs)), false);
        }

        private static int balls(String overs) {
            String[] parts = overs.split("\\.");
            return Integer.parseInt(parts[0]) * BALLS_PER_OVER + (parts.length > 1 ? Integer.parseInt(parts[1]) : 0);
        }
    }

    /**
     * The runs not scored off the bat. Both parts are worked out up front, rather than in methods, so they reach the
     * page in the JSON as well as in the templates.
     *
     * @param total  every extra run
     * @param detail the kinds that make up the total, in the usual scorecard order, e.g. {@code b 1, lb 4, w 6, nb 2},
     *               leaving out any with none; empty if there are no extras
     */
    public record Extras(int total, String detail) {
        public static final Extras NONE = new Extras(0, "");

        public static Extras of(int byes, int legByes, int wides, int noBalls) {
            return of(byes, legByes, wides, noBalls, 0);
        }

        /**
         * @param penalties penalty runs, those the innings opened with included
         */
        public static Extras of(int byes, int legByes, int wides, int noBalls, int penalties) {
            List<String> parts = new ArrayList<>();
            int[] runs = {byes, legByes, wides, noBalls, penalties};
            String[] symbols = {"b", "lb", "w", "nb", "p"};
            for (int i = 0; i < runs.length; i++) {
                if (runs[i] > 0) {
                    parts.add(symbols[i] + " " + runs[i]);
                }
            }
            return new Extras(byes + legByes + wides + noBalls + penalties, String.join(", ", parts));
        }
    }

    private static final int BALLS_PER_OVER = 6;

    /**
     * @return the overs bowled in cricket notation: completed overs, then the balls of any partial over,
     * e.g. {@code 19.3} for 19 overs and 3 balls, or {@code 20} for exactly 20 overs
     */
    public static String formatOvers(int balls) {
        return formatOvers(balls, BALLS_PER_OVER);
    }

    /**
     * As {@link #formatOvers(int)}, for a format whose overs aren't six balls.
     */
    public static String formatOvers(int balls, int ballsPerOver) {
        int partial = balls % ballsPerOver;
        return partial == 0 ? Integer.toString(balls / ballsPerOver) : balls / ballsPerOver + "." + partial;
    }

    /**
     * @return the runs scored per over bowled, to two decimal places, e.g. {@code 7.50} for 15 runs in 2 overs, or
     * {@code -} if no balls have been bowled yet
     */
    public static String formatRunsPerOver(int runs, int balls) {
        return formatRunsPerOver(runs, balls, BALLS_PER_OVER);
    }

    /**
     * As {@link #formatRunsPerOver(int, int)}, for a format whose overs aren't six balls.
     */
    public static String formatRunsPerOver(int runs, int balls, int ballsPerOver) {
        return balls == 0 ? "-" : String.format(Locale.ROOT, "%.2f", runs * (double) ballsPerOver / balls);
    }

    /**
     * @return the runs scored per hundred balls faced, to two decimal places, e.g. {@code 125.00} for 5 runs off 4
     * balls, or {@code -} if no balls have been faced
     */
    public static String formatStrikeRate(int runs, int balls) {
        return balls == 0 ? "-" : String.format(Locale.ROOT, "%.2f", runs * 100.0 / balls);
    }

    /**
     * How a batter was out, in scorecard notation, e.g. {@code c Smith b Jones}, {@code lbw b Jones}, {@code b Jones} or {@code run out (Smith)}.
     */
    public static String dismissal(BallResult ball, Player bowler) {
        return dismissal(ball, bowler, Set.of());
    }

    /**
     * As {@link #dismissal(BallResult, Player)}, naming a fielder from outside the side's XI as a substitute, e.g.
     * {@code c sub (Smith) b Jones}.
     *
     * @param fielding the side in the field, as it started the innings
     */
    public static String dismissal(BallResult ball, Player bowler, Team fielding) {
        return dismissal(ball, bowler, Set.copyOf(fielding.players()));
    }

    /**
     * @param picked the fielding side's XI, or none to name nobody a substitute
     */
    private static String dismissal(BallResult ball, Player bowler, Set<Player> picked) {
        if (ball.wicketType() == null) {
            return "out";
        }
        String fielder = ball.fielder() == null ? null
                : !picked.isEmpty() && !picked.contains(ball.fielder()) ? "sub (" + ball.fielder().name() + ")"
                : ball.fielder().name();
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

    /**
     * How a batter who retired hurt and hasn't come back is shown, e.g. {@code retired hurt} or
     * {@code retired hurt (concussed; replaced by Smith)}.
     */
    public static String retiredHurt(RetiredHurt retired) {
        if (retired.injury() != RetiredHurt.Injury.CONCUSSION) {
            return "retired hurt";
        }
        return retired.replacement() == null ? "retired hurt (concussed)"
                : "retired hurt (concussed; replaced by " + retired.replacement().name() + ")";
    }

    public static Scorecard of(Innings innings) {
        List<Over> overs = new ArrayList<>(innings.getOvers());
        int ballsPerOver = innings.getMatchType().ballsPerOver();
        PartOver partOver = innings.getPartOver();
        if (partOver != null) {
            // Shown like a finished over, so the batter still in is not out and the bowler's figures include it
            overs.add(new Over(partOver.bowler(), partOver.balls(), partOver.striker(), partOver.nonStriker()));
        }

        Map<String, int[]> batting = new LinkedHashMap<>(); // runs, balls, fours, sixes
        Map<String, String> dismissals = new LinkedHashMap<>();
        Map<String, int[]> bowling = new LinkedHashMap<>(); // balls, maidens, runs, wickets
        Map<Extra, Integer> extras = new EnumMap<>(Extra.class);
        // Those who retired hurt and haven't been back at the crease since, by how
        Map<String, String> retired = new LinkedHashMap<>();
        // Each concussion replacement, by whom they replaced, as the side's openers are as it stands now
        Map<String, String> replaced = new HashMap<>();
        int totalBalls = 0;
        int penalties = innings.getOpeningPenalties();
        for (Over over : overs) {
            int[] figures = bowling.computeIfAbsent(over.bowler().name(), k -> new int[4]);
            int overRuns = 0;
            figures[0] += over.legalBalls();
            totalBalls += over.legalBalls();
            for (BallResult ball : over.ballResults()) {
                // A batter who has only been bowled wides, or has only been at the non-striker's end, has still come
                // in, so is listed with no balls faced
                int[] b = batting.computeIfAbsent(ball.batter().name(), k -> new int[4]);
                if (ball.nonStriker() != null) {
                    batting.computeIfAbsent(ball.nonStriker().name(), k -> new int[4]);
                }
                if (!retired.isEmpty()) {
                    retired.remove(ball.batter().name());
                    if (ball.nonStriker() != null) {
                        retired.remove(ball.nonStriker().name());
                    }
                }
                if (ball.retired() != null) {
                    retired.put(ball.batter().name(), retiredHurt(ball.retired()));
                    if (ball.retired().replacement() != null) {
                        replaced.put(ball.retired().replacement().name(), ball.batter().name());
                    }
                }
                b[0] += ball.batterRuns();
                if (ball.faced()) b[1]++;
                if (ball.batterRuns() == 4) b[2]++;
                if (ball.batterRuns() == 6) b[3]++;
                if (ball.extra() != null) {
                    extras.merge(ball.extra(), ball.extraRuns(), Integer::sum);
                }
                penalties += ball.penaltyRuns();
                overRuns += ball.bowlerRuns();
                if (ball.wicket()) {
                    String how = dismissal(ball, over.bowler(), innings.getBowlingTeam());
                    if (ball.wicketType() != null && ball.wicketType().bowlerCredit) {
                        figures[3]++;
                    }
                    Player out = ball.dismissed();
                    batting.computeIfAbsent(out.name(), k -> new int[4]);
                    dismissals.put(out.name(), how);
                }
            }
            figures[2] += overRuns;
            // A part-over can't be a maiden, but byes, leg-byes and penalty runs don't spoil one, as they
            // aren't charged to the bowler
            if (overRuns == 0 && over.legalBalls() == ballsPerOver) figures[1]++;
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

        retired.forEach(dismissals::putIfAbsent);

        // In the order they came in: the two openers first, then each new batter. A new batter is at one end or the
        // other for the next ball, so for them the first ball they were in for is when they came in
        List<String> arrivals = new ArrayList<>();
        List<Player> openers = innings.getBattingTeam().players();
        for (Player opener : openers.subList(0, Math.min(2, openers.size()))) {
            String name = replaced.getOrDefault(opener.name(), opener.name());
            if (batting.containsKey(name)) {
                arrivals.add(name);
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
        Set<String> injured = innings.getUnfit().stream().map(Player::name).collect(Collectors.toSet());
        bowling.forEach((name, f) -> bowlers.add(new Bowler(name, formatOvers(f[0], ballsPerOver), f[1], f[2], f[3],
                formatRunsPerOver(f[2], f[0], ballsPerOver), injured.contains(name))));

        return new Scorecard(innings.getBattingTeam().name(), innings.getBowlingTeam().name(),
                innings.getRuns(), innings.getWickets(), formatOvers(totalBalls, ballsPerOver),
                formatRunsPerOver(innings.getRuns(), totalBalls, ballsPerOver), batters, didNotBat,
                Extras.of(extras.getOrDefault(Extra.BYE, 0), extras.getOrDefault(Extra.LEG_BYE, 0),
                        extras.getOrDefault(Extra.WIDE, 0), extras.getOrDefault(Extra.NO_BALL, 0), penalties),
                bowlers, innings.isDeclared(), "");
    }

    /**
     * @return whether the side gave the innings up without batting, which is a declaration before a ball was bowled
     */
    public boolean forfeited() {
        return declared && batters.isEmpty();
    }

    /**
     * @return a copy showing the lead after this innings, e.g. {@code Essex lead by 12}, or empty if there is none to show
     */
    public Scorecard withLead(String lead) {
        return new Scorecard(battingTeamName, bowlingTeamName, runs, wickets, overs, runsPerOver, batters, didNotBat,
                extras, bowlers, declared, lead);
    }
}
