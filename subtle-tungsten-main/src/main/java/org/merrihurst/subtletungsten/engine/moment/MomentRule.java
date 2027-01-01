package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.engine.PartnershipTally;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Decides which balls of an innings are {@link Moment}s, and how much each matters. It reads the scorecard and
 * nothing else, so it draws no random numbers, and a ball is the same moment every time it's asked about.
 * <p>
 * The weights are set against {@link MomentThreshold}: by default about one moment a session gets through in a
 * four-day match and three or four in a T20 innings, which {@code MomentRateCalibrationTest} measures. A moment
 * weighs more while the match is {@linkplain #ON_THE_LINE on the line}, and more again for the match's
 * {@link Stakes}.
 */
public final class MomentRule {

    static final int FOUR = 20;
    static final int DROPPED = 45;
    static final int SIX = 45;
    /**
     * A women's six is rarer, a couple an innings at most where a men's T20 sees several, so it's a bigger moment; but
     * not big enough to pass {@link MomentThreshold#BIG_MOMENTS} unless the match is on the line.
     */
    static final int WOMENS_SIX = 60;
    static final int WICKET = 55;
    static final int SET_BATTER_WICKET = 70;
    static final int REVIEW = 75;
    /** A batter retiring hurt is rarer than a hundred, and nobody would want to be told of it in a line. */
    static final int RETIRED_HURT = 80;
    /** A fifty is an innings in a match of one innings a side, and a staging post in a longer one. */
    static final int FIFTY = 75;
    static final int MULTI_DAY_FIFTY = 60;
    static final int FIVE_WICKETS = 85;
    static final int HUNDRED = 90;
    static final int HAT_TRICK = 95;
    static final int RECORD = 95;
    static final int RESULT = Moment.MAX_WEIGHT;
    /** A ball that swung the chances (see {@link Swings}): as much as a review, so a big moment. */
    static final int SWING = 75;
    /** Only a ball in a chase's last overs, or near its last runs or wickets, is worth asking about a swing. */
    static final int CRUNCH_BALLS = 60;
    static final int CRUNCH_RUNS = 60;
    static final int CRUNCH_WICKETS = 3;
    /** In the last two overs of a limited-overs chase even a dot ball can swing it. */
    static final int EVERY_BALL_COUNTS = 12;

    /**
     * What a moment gains while the match could go either way: enough to take a four past
     * {@link MomentThreshold#EVERY_WICKET_AND_SIX}, and a six or any wicket past {@link MomentThreshold#BIG_MOMENTS}.
     */
    static final int ON_THE_LINE = 25;

    /**
     * What a moment of a super over gains on top of {@link #ON_THE_LINE}, which every ball of one has: a match hangs on
     * its six balls, so even a four is a big moment.
     */
    static final int SUPER_OVER = 25;

    /** A chase is in its last overs once it has this many balls left, which is five overs. */
    static final int LAST_BALLS = 30;
    /** A chase is down to its last wickets with this many in hand. */
    static final int LAST_WICKETS = 2;
    /** With its last wickets in hand, a chase is close if it needs no more than this. */
    static final int CLOSE_RUNS = 30;

    /**
     * Says whether a ball swung the chances of the result far enough to be a moment, which takes playing the match on
     * many times. It's only asked about the few balls that could have: see {@link #CRUNCH_BALLS}.
     */
    @FunctionalInterface
    public interface Swings {
        Swings NONE = (_, _) -> false;

        /**
         * @param over which over of the innings, counting from 0
         * @param ball which of the over's deliveries, counting from 0
         */
        boolean swung(int over, int ball);
    }

    private MomentRule() {
    }

    /**
     * @return the runs that make a batter set, so that their wicket changes the innings: more in a longer match,
     * where there's time to make them
     */
    static int setBatterRuns(MatchType type) {
        return setBatterRuns(type, Category.MEN);
    }

    /**
     * @return as {@link #setBatterRuns(MatchType)}, in the category's game: fewer in a women's match, where a side
     * makes about a seventh fewer runs and a batter's score is worth more of them
     */
    static int setBatterRuns(MatchType type, Category category) {
        boolean women = category == Category.WOMEN;
        return switch (type.tempo()) {
            case LONG -> women ? 40 : 50;
            case ONE_DAY -> women ? 25 : 30;
            case TWENTY20 -> women ? 15 : 20;
        };
    }

    /**
     * @return what a six weighs in the category's game
     */
    static int six(Category category) {
        return category == Category.WOMEN ? WOMENS_SIX : SIX;
    }

    /**
     * Call it while holding the innings' lock.
     *
     * @param match   the match the innings belongs to, which says whether the innings' last ball ended it
     * @param innings any of the match's inningses
     * @param over    which of its overs, counting from 0. The over in progress comes after the finished ones
     * @param ball    which of the over's deliveries, counting from 0, wides and no-balls included
     * @return the moment the ball is, if it's one
     * @throws IndexOutOfBoundsException if the ball hasn't been bowled
     */
    public static Optional<Moment> of(Match match, Innings innings, int over, int ball, Stakes stakes) {
        return of(match, innings, stakes).get(over).get(ball);
    }

    /**
     * Call it while holding the innings' lock.
     *
     * @param match   the match the innings belongs to, which says whether the innings' last ball ended it
     * @param innings any of the match's inningses
     * @return for each over of the innings, and last of all the over in progress if there's one, the moment each of
     * its deliveries is, if it's one
     */
    public static List<List<Optional<Moment>>> of(Match match, Innings innings, Stakes stakes) {
        return of(match, innings, stakes, RecordBars.NONE);
    }

    /**
     * As {@link #of(Match, Innings, Stakes)}, with the balls that swung the result counted as moments too.
     */
    public static List<List<Optional<Moment>>> of(Match match, Innings innings, Stakes stakes, Swings swings) {
        return of(match, innings, stakes, RecordBars.NONE, swings);
    }

    /**
     * As {@link #of(Match, Innings, Stakes)}, for a match in which records can be broken.
     *
     * @param records what stood before the match, which the match's earlier inningses may already have gone past
     */
    public static List<List<Optional<Moment>>> of(Match match, Innings innings, Stakes stakes, RecordBars records) {
        return of(match, innings, stakes, records, Swings.NONE);
    }

    /**
     * As {@link #of(Match, Innings, Stakes, RecordBars)}, with the balls that swung the result counted too.
     */
    public static List<List<Optional<Moment>>> of(Match match, Innings innings, Stakes stakes, RecordBars records,
                                                  Swings swings) {
        boolean chasing = match.inningses().indexOf(innings) == match.type().getMaxInningsesPerTeam() * 2 - 1;
        RecordBars bars = records;
        for (Innings earlier : match.inningses()) {
            if (earlier == innings || records.equals(RecordBars.NONE)) {
                break;
            }
            bars = raised(match, earlier, stakes, bars);
        }
        List<Over> overs = innings.getOvers();
        PartOver partOver = innings.getPartOver();
        Optional<Moment.Celebration> ended = partOver == null ? endedWith(match, innings)
                : Optional.empty();
        Tally tally = new Tally(innings, stakes, match.category(), bars);
        List<List<Optional<Moment>>> moments = new ArrayList<>();
        for (int o = 0; o < overs.size(); o++) {
            Over over = overs.get(o);
            List<BallResult> balls = over.ballResults();
            List<Optional<Moment>> inOver = new ArrayList<>();
            for (int b = 0; b < balls.size(); b++) {
                boolean last = o == overs.size() - 1 && b == balls.size() - 1;
                boolean swung = chasing && tally.crunch(balls.get(b)) && swings.swung(o, b);
                inOver.add(tally.next(over.bowler(), balls.get(b), last ? ended : Optional.empty(), swung));
            }
            moments.add(List.copyOf(inOver));
        }
        if (partOver != null) {
            List<Optional<Moment>> inOver = new ArrayList<>();
            for (int b = 0; b < partOver.balls().size(); b++) {
                BallResult ball = partOver.balls().get(b);
                boolean swung = chasing && tally.crunch(ball) && swings.swung(overs.size(), b);
                inOver.add(tally.next(partOver.bowler(), ball, Optional.empty(), swung));
            }
            moments.add(List.copyOf(inOver));
        }
        return List.copyOf(moments);
    }

    /**
     * @return the bars as they stand once the innings has been played
     */
    private static RecordBars raised(Match match, Innings innings, Stakes stakes, RecordBars bars) {
        Tally tally = new Tally(innings, stakes, match.category(), RecordBars.NONE);
        RecordBars raised = bars;
        for (Over over : innings.getOvers()) {
            for (BallResult ball : over.ballResults()) {
                tally.next(over.bowler(), ball, Optional.empty(), false);
                raised = tally.raise(raised, over.bowler(), ball);
            }
        }
        PartOver partOver = innings.getPartOver();
        if (partOver != null) {
            for (BallResult ball : partOver.balls()) {
                tally.next(partOver.bowler(), ball, Optional.empty(), false);
                raised = tally.raise(raised, partOver.bowler(), ball);
            }
        }
        return raised;
    }

    /**
     * @return who won by the last ball of this innings, which is nobody if that tied the match, or empty if the match
     * wasn't won, lost or tied by it. A match that ran out of time wasn't, and nor was one that a declaration ended
     */
    private static Optional<Moment.Celebration> endedWith(Match match, Innings innings) {
        if (match.inningses().isEmpty() || match.getLatestInnings() != innings || innings.isDeclared()) {
            return Optional.empty();
        }
        MatchResult result = match.result();
        if (result == null || result.drawn() || result.noResult()) {
            return Optional.empty();
        }
        if (result.isTie()) {
            return Optional.of(Moment.Celebration.NONE);
        }
        return Optional.of(result.winner().equals(innings.getBattingTeam()) ? Moment.Celebration.BATTING_WIN
                : Moment.Celebration.FIELDING_WIN);
    }

    /**
     * The innings so far as its balls are gone through in order, which is what tells a fifty from the run after it.
     */
    private static final class Tally {
        private final Innings innings;
        private final Stakes stakes;
        private final int six;
        private final int setBatter;
        private int runs;
        private int wickets;
        private int legalBalls;
        private final Map<Player, Integer> scores = new HashMap<>();
        private final Map<Player, Integer> wicketsBy = new HashMap<>();
        /** How many of each bowler's latest legal deliveries in a row have taken a wicket. */
        private final Map<Player, Integer> streaks = new HashMap<>();
        private final Map<Player, Integer> concededBy = new HashMap<>();
        private final PartnershipTally partnerships = new PartnershipTally();
        private PartnershipTally.Stand stand;
        private final RecordBars bars;

        Tally(Innings innings, Stakes stakes, Category category, RecordBars bars) {
            this.bars = bars;
            this.innings = innings;
            this.runs = innings.getOpeningPenalties();
            this.stakes = stakes;
            this.six = six(category);
            this.setBatter = setBatterRuns(innings.getMatchType(), category);
        }

        /**
         * @param endedMatch who won the match on this ball, if it's the one the match ended on
         */
        Optional<Moment> next(Player bowler, BallResult ball, Optional<Moment.Celebration> endedMatch,
                              boolean swung) {
            // How things stood as the ball was bowled is what made it matter
            boolean onTheLine = onTheLine();
            int scoreBefore = scores.getOrDefault(ball.batter(), 0);
            int score = scoreBefore + ball.batterRuns();
            Integer target = innings.getRunsToWin();
            boolean winningRuns = target != null && runs < target && runs + ball.runs() >= target;
            boolean credited = ball.wicket() && ball.wicketType().bowlerCredit;
            int taken = wicketsBy.getOrDefault(bowler, 0) + (credited ? 1 : 0);
            // A wide or no-ball is bowled again, so it doesn't come between two wickets
            int streak = credited ? streaks.getOrDefault(bowler, 0) + 1
                    : ball.isLegal() ? 0 : streaks.getOrDefault(bowler, 0);

            int runsBefore = runs;
            stand = partnerships.add(ball);
            int conceded = concededBy.merge(bowler, ball.bowlerRuns(), Integer::sum);

            runs += ball.runs();
            wickets += ball.wicket() ? 1 : 0;
            legalBalls += ball.isLegal() ? 1 : 0;
            scores.put(ball.batter(), score);
            wicketsBy.put(bowler, taken);
            streaks.put(bowler, streak);

            Pick pick = new Pick();
            if (score / 100 > scoreBefore / 100) {
                pick.offer(Moment.Kind.MILESTONE, HUNDRED, Moment.Celebration.BATTING_MILESTONE);
            } else if (scoreBefore < 50 && score >= 50) {
                pick.offer(Moment.Kind.MILESTONE, innings.getMatchType().isMultiDay() ? MULTI_DAY_FIFTY : FIFTY,
                        Moment.Celebration.BATTING_MILESTONE);
            }
            if (credited && taken == 5) {
                pick.offer(Moment.Kind.MILESTONE, FIVE_WICKETS, Moment.Celebration.BOWLING_MILESTONE);
            }
            // A record is celebrated by the ball that goes past it, and not by those that add to it
            if (bars.scoreBroken(scoreBefore, score) || bars.totalBroken(runsBefore, runs)
                    || bars.partnershipBroken(stand.wicket(), stand.runs() - ball.runs(), stand.runs())) {
                pick.offer(Moment.Kind.RECORD, RECORD, Moment.Celebration.BATTING_RECORD);
            }
            if (credited && bars.figuresBroken(taken, conceded)) {
                pick.offer(Moment.Kind.RECORD, RECORD, Moment.Celebration.BOWLING_RECORD);
            }
            // The win comes last, so that it's what a ball that is also a milestone celebrates
            if (winningRuns) {
                pick.offer(Moment.Kind.RESULT, RESULT, Moment.Celebration.BATTING_WIN);
            } else if (endedMatch.isPresent()) {
                pick.offer(Moment.Kind.RESULT, RESULT, endedMatch.get());
            }
            if (reviewed(ball)) {
                pick.offer(Moment.Kind.REVIEW, REVIEW);
            }
            if (ball.retired() != null) {
                pick.offer(Moment.Kind.INJURY, RETIRED_HURT);
            }
            if (ball.wicket()) {
                pick.offer(Moment.Kind.WICKET, credited && streak >= 3 ? HAT_TRICK
                        : dismissedScore(ball, score) >= setBatter ? SET_BATTER_WICKET : WICKET);
            }
            // A no-ball can be hit, and what's hit off it is the batter's. A wide, bye or leg bye isn't off the bat
            if (ball.extra() == null || ball.extra() == Extra.NO_BALL) {
                if (ball.batterRuns() == 6) {
                    pick.offer(Moment.Kind.SIX, six);
                } else if (ball.batterRuns() == 4) {
                    pick.offer(Moment.Kind.FOUR, FOUR);
                }
            }
            if (ball.missed() != null) {
                pick.offer(Moment.Kind.DROPPED, DROPPED);
            }
            if (swung) {
                pick.offer(Moment.Kind.SWING, SWING);
            }
            return pick.moment((onTheLine ? ON_THE_LINE : 0)
                    + (innings.getMatchType().isSuperOver() ? SUPER_OVER : 0) + stakes.lift());
        }

        /**
         * @return the bars, raised by anything that the ball just counted has taken past them
         */
        RecordBars raise(RecordBars before, Player bowler, BallResult ball) {
            return before.raisedBy(scores.getOrDefault(ball.batter(), 0), wicketsBy.getOrDefault(bowler, 0),
                    concededBy.getOrDefault(bowler, 0), stand.wicket(), stand.runs(), runs);
        }

        /**
         * @return whether the ball, about to be counted, could swing a chase: see {@link Swings}
         */
        boolean crunch(BallResult ball) {
            Integer target = innings.getRunsToWin();
            if (target == null || runs >= target) {
                return false;
            }
            boolean big = ball.wicket() || ball.batterRuns() >= 4;
            if (innings.getMatchType().isMultiDay()) {
                int inHand = innings.getWicketsToLose() - wickets;
                return big && (target - runs <= CRUNCH_RUNS || inHand <= CRUNCH_WICKETS);
            }
            long ballsLeft = (long) innings.getMaxOvers() * innings.getMatchType().ballsPerOver() - legalBalls;
            return ballsLeft <= EVERY_BALL_COUNTS || big && ballsLeft <= CRUNCH_BALLS;
        }

        /**
         * @param strikerScore the striker's score after the ball
         * @return the runs the batter out had made
         */
        private int dismissedScore(BallResult ball, int strikerScore) {
            return ball.nonStrikerOut() ? scores.getOrDefault(ball.nonStriker(), 0) : strikerScore;
        }

        private static boolean reviewed(BallResult ball) {
            Appeal appeal = ball.appeal();
            return appeal != null
                    && (appeal.status() == Appeal.Status.UPHELD || appeal.status() == Appeal.Status.OVERTURNED);
        }

        /**
         * @return whether the innings is a chase that could still go either way and hasn't long to run: in its last
         * overs with a rate to get that's neither a stroll nor out of reach, or down to its last wickets with few to
         * get. Either innings of a super over is
         */
        private boolean onTheLine() {
            if (innings.getMatchType().isSuperOver()) {
                return true;
            }
            Integer target = innings.getRunsToWin();
            if (target == null) {
                return false;
            }
            int needed = target - runs;
            // A multi-day innings has no limit to speak of, which must not overflow
            long ballsLeft = (long) innings.getMaxOvers() * innings.getMatchType().ballsPerOver() - legalBalls;
            if (needed <= 0 || needed > 2 * ballsLeft) {
                return false;
            }
            int inHand = innings.getWicketsToLose() - wickets;
            boolean lastOvers = ballsLeft <= LAST_BALLS && needed * 3L >= ballsLeft * 2;
            boolean lastWickets = inHand <= LAST_WICKETS && needed <= CLOSE_RUNS;
            return lastOvers || lastWickets;
        }
    }

    /**
     * What a ball is, of all the things it might be: the most telling kind, at the weight of the heaviest.
     */
    private static final class Pick {
        private Moment.Kind kind;
        private int weight;
        private Moment.Celebration celebration = Moment.Celebration.NONE;
        /** The kind the celebration came with. */
        private Moment.Kind celebrated;

        void offer(Moment.Kind kind, int weight) {
            if (this.kind == null || kind.compareTo(this.kind) < 0) {
                this.kind = kind;
            }
            this.weight = Math.max(this.weight, weight);
        }

        /**
         * @param celebration what the ball is the occasion for. Of two, the one of the more telling kind is kept,
         *                    in whatever order they're offered: a fifty that wins the match is celebrated as the win,
         *                    and one that ties it as nothing more than the end
         */
        void offer(Moment.Kind kind, int weight, Moment.Celebration celebration) {
            offer(kind, weight);
            if (celebrated == null || kind.compareTo(celebrated) <= 0) {
                celebrated = kind;
                this.celebration = celebration;
            }
        }

        Optional<Moment> moment(int lift) {
            return kind == null ? Optional.empty()
                    : Optional.of(new Moment(kind, Math.min(Moment.MAX_WEIGHT, weight + lift), celebration));
        }
    }
}
