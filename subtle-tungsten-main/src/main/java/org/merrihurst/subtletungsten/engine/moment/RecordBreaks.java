package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.engine.PartnershipTally;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.players.Player;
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
 * Finds the balls of an innings that break a record of one of a match's {@link RecordReach reaches}, and says in words
 * what each broke, for the page to tell the user as the ball is shown ({@code docs/record-books.md}). Like
 * {@link MomentRule}, it works from the scorecard alone and draws nothing, and the bars stand as they did at the start
 * of the innings, raised by what the match's earlier inningses did.
 * <p>
 * A ball that breaks a record of several reaches at once, as the game's highest score is also its club's, is told of
 * only for the first of them, so the widest reach should come first. Each reach's record is told of once for each
 * performer, so a bowler who takes another wicket after breaking it isn't told of again for it.
 */
public final class RecordBreaks {

    private static final int WICKETS = 10;

    private RecordBreaks() {
    }

    /**
     * Call it while holding the innings' lock.
     *
     * @param innings any of the match's inningses
     * @param reaches the records that can be broken, the widest first
     * @return for each over of the innings, and last of all the over in progress if there's one, the records each of
     * its deliveries broke, in words: an empty list for one that broke none
     */
    public static List<List<List<String>>> of(Match match, Innings innings, List<RecordReach> reaches) {
        List<RecordBars> bars = new ArrayList<>(reaches.stream().map(RecordReach::bars).toList());
        for (Innings earlier : match.inningses()) {
            if (earlier == innings || reaches.isEmpty()) {
                break;
            }
            Walk walk = new Walk(match, earlier, reaches, bars);
            walk.all();
            bars = walk.raised();
        }
        return new Walk(match, innings, reaches, bars).all();
    }

    private enum Kind {
        SCORE, FIGURES, PARTNERSHIP, TOTAL
    }

    /**
     * An innings as its balls are gone through in order.
     */
    private static final class Walk {
        private final Innings innings;
        private final List<RecordReach> reaches;
        private final List<RecordBars> bars;
        private final boolean playerBatting;
        private final Map<Player, Integer> scores = new HashMap<>();
        private final Map<Player, Integer> wicketsBy = new HashMap<>();
        private final Map<Player, Integer> concededBy = new HashMap<>();
        private final PartnershipTally partnerships = new PartnershipTally();
        /** What has been told of already, by reach, kind and performer. */
        private final Set<String> told = new HashSet<>();
        private int runs;

        Walk(Match match, Innings innings, List<RecordReach> reaches, List<RecordBars> bars) {
            this.innings = innings;
            this.runs = innings.getOpeningPenalties();
            this.reaches = reaches;
            this.bars = bars;
            this.playerBatting = innings.getBattingTeam().equals(match.playerTeam());
        }

        List<List<List<String>>> all() {
            List<List<List<String>>> overs = new ArrayList<>();
            for (Over over : innings.getOvers()) {
                overs.add(over.ballResults().stream().map(ball -> next(over.bowler(), ball)).toList());
            }
            PartOver partOver = innings.getPartOver();
            if (partOver != null) {
                overs.add(partOver.balls().stream().map(ball -> next(partOver.bowler(), ball)).toList());
            }
            return List.copyOf(overs);
        }

        private List<String> next(Player bowler, BallResult ball) {
            int scoreBefore = scores.getOrDefault(ball.batter(), 0);
            int score = scoreBefore + ball.batterRuns();
            boolean credited = ball.wicket() && ball.wicketType().bowlerCredit;
            int taken = wicketsBy.getOrDefault(bowler, 0) + (credited ? 1 : 0);
            int conceded = concededBy.merge(bowler, ball.bowlerRuns(), Integer::sum);
            PartnershipTally.Stand stand = partnerships.add(ball);
            int runsBefore = runs;
            runs += ball.runs();
            scores.put(ball.batter(), score);
            wicketsBy.put(bowler, taken);

            List<String> lines = new ArrayList<>();
            tell(lines, Kind.SCORE, ball.batter().name(), r -> bars.get(r).scoreBroken(scoreBefore, score),
                    r -> ball.batter().name() + " goes past " + of(r, "highest", "score"));
            if (credited) {
                tell(lines, Kind.FIGURES, bowler.name(), r -> bars.get(r).figuresBroken(taken, conceded),
                        r -> bowler.name() + "'s " + taken + " for " + conceded + " are " + of(r, "best", "figures"));
            }
            tell(lines, Kind.PARTNERSHIP, stand.wicket() + "/" + stand.first().name() + "/" + stand.second().name(),
                    r -> bars.get(r).partnershipBroken(stand.wicket(), stand.runs() - ball.runs(), stand.runs()),
                    r -> stand.first().name() + " and " + stand.second().name() + " go past "
                            + of(r, "highest", "partnership")
                            + (reaches.get(r).byWicket() ? " for the " + ordinal(stand.wicket()) + " wicket" : ""));
            tell(lines, Kind.TOTAL, "", r -> bars.get(r).totalBroken(runsBefore, runs),
                    r -> innings.getBattingTeam().name() + " go past " + of(r, "highest", "total"));
            return List.copyOf(lines);
        }

        private interface ByReach<T> {
            T at(int reach);
        }

        /**
         * Tells of the first reach whose record of this kind the ball broke, and remembers each that it did.
         */
        private void tell(List<String> lines, Kind kind, String performer, ByReach<Boolean> broken,
                          ByReach<String> line) {
            boolean first = true;
            for (int r = 0; r < reaches.size(); r++) {
                if (applies(reaches.get(r), kind) && broken.at(r) && told.add(r + ":" + kind + ":" + performer)) {
                    if (first) {
                        lines.add(line.at(r));
                    }
                    first = false;
                }
            }
        }

        private String of(int reach, String best, String what) {
            RecordReach r = reaches.get(reach);
            return r.whose() + " " + best + " " + r.game() + " " + what;
        }

        /**
         * @return whether a performance of this kind in this innings can break the reach's record: a club's batting
         * records are its batters' and its bowling records its bowlers'
         */
        private boolean applies(RecordReach reach, Kind kind) {
            boolean batting = kind != Kind.FIGURES;
            return switch (reach.side()) {
                case EITHER -> true;
                case PLAYER -> batting == playerBatting;
                case OPPOSITION -> batting != playerBatting;
            };
        }

        /**
         * @return the bars once the innings has been played, raised by what it went past
         */
        List<RecordBars> raised() {
            int bestScore = scores.values().stream().mapToInt(Integer::intValue).max().orElse(0);
            int bestTaken = 0;
            int bestConceded = 0;
            for (Map.Entry<Player, Integer> taken : wicketsBy.entrySet()) {
                int conceded = concededBy.getOrDefault(taken.getKey(), 0);
                if (taken.getValue() > bestTaken || taken.getValue() == bestTaken && conceded < bestConceded) {
                    bestTaken = taken.getValue();
                    bestConceded = conceded;
                }
            }
            int[] stands = new int[WICKETS + 1];
            for (PartnershipTally.Stand stand : partnerships.stands()) {
                stands[stand.wicket()] = Math.max(stands[stand.wicket()], stand.runs());
                stands[0] = Math.max(stands[0], stand.runs());
            }
            List<RecordBars> raised = new ArrayList<>();
            for (int r = 0; r < reaches.size(); r++) {
                RecordReach reach = reaches.get(r);
                RecordBars before = bars.get(r);
                boolean batting = applies(reach, Kind.SCORE);
                boolean bowling = applies(reach, Kind.FIGURES);
                boolean figures = bowling && before.wickets() > 0 && (bestTaken > before.wickets()
                        || bestTaken == before.wickets() && bestConceded < before.runs());
                List<Integer> raisedStands = new ArrayList<>(before.partnerships());
                for (int w = 1; batting && w <= raisedStands.size(); w++) {
                    int made = reach.byWicket() ? stands[w] : stands[0];
                    raisedStands.set(w - 1, higher(raisedStands.get(w - 1), made));
                }
                raised.add(new RecordBars(batting ? higher(before.score(), bestScore) : before.score(),
                        figures ? bestTaken : before.wickets(), figures ? bestConceded : before.runs(), raisedStands,
                        batting ? higher(before.total(), runs) : before.total()));
            }
            return raised;
        }

        /**
         * @return the bar, raised to what was made if that went past it. A bar of 0 is nothing to break, and stays so
         */
        private static int higher(int bar, int made) {
            return bar > 0 ? Math.max(bar, made) : 0;
        }
    }

    static String ordinal(int wicket) {
        return switch (wicket) {
            case 1 -> "1st";
            case 2 -> "2nd";
            case 3 -> "3rd";
            default -> wicket + "th";
        };
    }
}
