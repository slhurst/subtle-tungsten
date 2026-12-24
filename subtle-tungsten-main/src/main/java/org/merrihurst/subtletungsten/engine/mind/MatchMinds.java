package org.merrihurst.subtletungsten.engine.mind;

import org.merrihurst.subtletungsten.engine.BallChanges;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.OverCalculator;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.engine.ball.BatterState;
import org.merrihurst.subtletungsten.engine.ball.Pressure;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.HeadToHead;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalLong;

/**
 * The minds of both sides in an innings.
 *
 * @param batting the side batting in the innings
 * @param bowling the side bowling in it
 */
public record MatchMinds(SideMinds batting, SideMinds bowling) {

    /**
     * The share of the matches it doesn't draw or tie that a side wins at its own ground against an equal side, the
     * same in every format, which {@link #homeEdge} is tuned to ({@code HomeAdvantageCalibrationTest}).
     */
    public static final double HOME_SHARE = 0.53;

    public MatchMinds {
        Objects.requireNonNull(batting, "batting");
        Objects.requireNonNull(bowling, "bowling");
    }

    /**
     * Builds both sides' minds from the scorecard, as the players would perceive the innings before its next ball.
     * Minds aren't saved, so this is how they're brought back at the start of each request. They keep no hold on the
     * innings, so can be used once its lock is released.
     *
     * @param stage          where the match has got to: its workload says how tired the bowlers are and when the
     *                       breaks fell
     * @param battingCaptain the captain of the side batting, who isn't on the scorecard
     * @param bowlingCaptain the captain of the side bowling
     */
    public static MatchMinds of(Innings innings, MatchStage stage, Captain battingCaptain, Captain bowlingCaptain) {
        return of(innings, innings.getPartOver(), stage.workload(), battingCaptain, bowlingCaptain);
    }

    /**
     * As {@link #of(Innings, MatchStage, Captain, Captain)}, but with the over in progress given rather than taken
     * from the innings. The innings only learns of an over once it has finished or stopped, so while one is being
     * bowled it may have a new batter in, or a review decided, that the innings' part-over doesn't have yet.
     * <p>
     * Each mind reaches the state it would have from being shown every ball and break of the innings so far,
     * including those of the over in progress, as when following the innings ball by ball. Rather than show every
     * ball to all 22 minds, which costs a lot over a long innings rebuilt before every over, it works out each
     * batter's innings and the pressure once, with the same {@link BatterState#after}, {@link BatterState#afterBreak}
     * and {@link Pressure#after} that {@link PlayerMind#observe} and {@link PlayerMind#observeBreak} use.
     *
     * @param current  the over in progress, or {@code null} if the next one hasn't started. A break just before it
     *                 still counts, as the batters walk out after it
     * @param workload how tired the bowlers are, and when the breaks fell
     */
    public static MatchMinds of(Innings innings, PartOver current, Workload workload, Captain battingCaptain,
                                Captain bowlingCaptain) {
        return of(innings, current, workload, battingCaptain, bowlingCaptain, OptionalLong.empty());
    }

    /**
     * As {@link #of(Innings, PartOver, Workload, Captain, Captain)}, at a ground that may be one of the sides'.
     *
     * @param homeTeamId the team whose ground it is, if either side's (see {@code MatchGround.homeTeamId})
     */
    public static MatchMinds of(Innings innings, PartOver current, Workload workload, Captain battingCaptain,
                                Captain bowlingCaptain, OptionalLong homeTeamId) {
        return of(innings, current, workload, battingCaptain, bowlingCaptain, homeTeamId, null);
    }

    /**
     * As {@link #of(Innings, PartOver, Workload, Captain, Captain, OptionalLong)}, for a caller playing a whole
     * innings, which has followed its finished overs so far, so that they aren't read again before each over.
     *
     * @param following what has followed this innings, or {@code null} to read every over of it
     */
    public static MatchMinds of(Innings innings, PartOver current, Workload workload, Captain battingCaptain,
                                Captain bowlingCaptain, OptionalLong homeTeamId, Following following) {
        return of(innings, current, workload, battingCaptain, bowlingCaptain, homeTeamId, Map.of(), following);
    }

    /**
     * As {@link #of(Innings, PartOver, Workload, Captain, Captain, OptionalLong, Following)}, on an occasion its
     * players feel.
     *
     * @param nerves by player name, how much the occasion weighs on each (see {@link PlayerMind#nerves()}). Anyone not
     *               listed feels nothing of it
     */
    public static MatchMinds of(Innings innings, PartOver current, Workload workload, Captain battingCaptain,
                                Captain bowlingCaptain, OptionalLong homeTeamId, Map<String, Double> nerves,
                                Following following) {
        return of(innings, current, workload, battingCaptain, bowlingCaptain, homeTeamId, nerves, Map.of(),
                following);
    }

    /**
     * As {@link #of(Innings, PartOver, Workload, Captain, Captain, OptionalLong, Map, Following)}, for players who
     * bring their form from the matches before into this one.
     *
     * @param confidence by player name, how sure of themselves each is from those matches (see
     *                   {@link PlayerMind#confidence()}). Anyone not listed has nothing to be sure or unsure of
     */
    public static MatchMinds of(Innings innings, PartOver current, Workload workload, Captain battingCaptain,
                                Captain bowlingCaptain, OptionalLong homeTeamId, Map<String, Double> nerves,
                                Map<String, Double> confidence, Following following) {
        return of(innings, current, workload, battingCaptain, bowlingCaptain, homeTeamId, nerves, confidence,
                HeadToHead.NONE, following);
    }

    /**
     * As {@link #of(Innings, PartOver, Workload, Captain, Captain, OptionalLong, Map, Map, Following)}, for bowlers
     * who remember whom they've got out before.
     *
     * @param history who has got whom out in matches before this one (see {@code MatchFitness.history})
     */
    public static MatchMinds of(Innings innings, PartOver current, Workload workload, Captain battingCaptain,
                                Captain bowlingCaptain, OptionalLong homeTeamId, Map<String, Double> nerves,
                                Map<String, Double> confidence, HeadToHead history, Following following) {
        Objects.requireNonNull(history, "history");
        Objects.requireNonNull(nerves, "nerves");
        Objects.requireNonNull(confidence, "confidence");
        List<Over> overs = innings.getOvers();
        if (following != null) {
            following.catchUp(innings, overs, workload);
            Map<Player, BatterState> batters = new HashMap<>(following.batters);
            Map<Player, Integer> order = new HashMap<>(following.order);
            Map<Player, RecentBalls> bowled = new HashMap<>(following.bowled);
            Pressure pressure = following.pressure;
            // A break just before the over in progress still counts, as the batters walk out after it
            if (!overs.isEmpty() && workload.oversBeforeLatestBreak(overs.size()) == overs.size()) {
                batters.replaceAll((_, state) -> state.afterBreak());
            }
            if (current != null) {
                for (BallResult ball : current.balls()) {
                    batters.put(ball.batter(), batters.getOrDefault(ball.batter(), BatterState.NEW).after(ball));
                    pressure = pressure.after(ball);
                    comeIn(order, ball);
                }
                comeIn(order, current);
                bowl(bowled, current.bowler(), current.balls());
            }
            return following.mindsFor(innings, overs, workload, battingCaptain, bowlingCaptain, homeTeamId, nerves,
                    confidence, history, batters, order, bowled, pressure);
        }
        List<List<BallResult>> balls = new ArrayList<>();
        overs.forEach(o -> balls.add(o.ballResults()));
        balls.add(current == null ? List.of() : current.balls());
        int oversBeforeBreak = workload.oversBeforeLatestBreak(overs.size());
        // Only the batters who have faced a ball are listed, as a break leaves one who hasn't as new as before
        Map<Player, BatterState> batters = new HashMap<>();
        Map<Player, Integer> order = new HashMap<>();
        Pressure pressure = Pressure.NONE;
        for (int i = 0; i < balls.size(); i++) {
            // Only the latest break matters, as each one starts the count again. One before the first over is no
            // break for the batters, who haven't faced a ball yet
            if (i == oversBeforeBreak && i > 0) {
                batters.replaceAll((_, state) -> state.afterBreak());
            }
            for (BallResult ball : balls.get(i)) {
                batters.put(ball.batter(), batters.getOrDefault(ball.batter(), BatterState.NEW).after(ball));
                pressure = pressure.after(ball);
                comeIn(order, ball);
            }
        }
        Map<Player, RecentBalls> bowled = new HashMap<>();
        overs.forEach(o -> bowl(bowled, o.bowler(), o.ballResults()));
        if (current != null) {
            comeIn(order, current);
            bowl(bowled, current.bowler(), current.balls());
        }

        return of(innings, overs, workload, battingCaptain, bowlingCaptain, homeTeamId, nerves, confidence, history,
                batters, order, bowled, pressure, new Workload.Following());
    }

    /**
     * Adds an over's balls to what its bowler has bowled lately. {@link OverCalculator} counts them for the bowler of an
     * over as it's bowled, with the same {@link RecentBalls#after}.
     */
    private static void bowl(Map<Player, RecentBalls> bowled, Player bowler, List<BallResult> balls) {
        RecentBalls lately = bowled.getOrDefault(bowler, RecentBalls.NONE);
        for (BallResult ball : balls) {
            lately = lately.after(ball);
        }
        bowled.put(bowler, lately);
    }

    /**
     * Counts the batters of a ball as come in, in the order they did: the striker before the non-striker, which only
     * matters for the openers, who share a role. One already in keeps their place, as a batter who retired hurt does
     * when they come back.
     *
     * @param order by batter, where each came in, from 1 for the first opener
     */
    private static void comeIn(Map<Player, Integer> order, BallResult ball) {
        comeIn(order, ball.batter());
        comeIn(order, ball.nonStriker());
    }

    /**
     * Counts the batters at the crease for the over in progress as come in, as one chosen after a wicket is there
     * before they face a ball.
     */
    private static void comeIn(Map<Player, Integer> order, PartOver current) {
        comeIn(order, current.striker());
        comeIn(order, current.nonStriker());
    }

    private static void comeIn(Map<Player, Integer> order, Player batter) {
        // An end can be empty, or not known for a ball built outside OverCalculator
        if (batter != null) {
            order.putIfAbsent(batter, order.size() + 1);
        }
    }

    /**
     * @param order by batter, where each who has come in did
     * @return the rating points the player plays above themselves for where they bat: where they came in, or for one
     * yet to, where the next in will bat. Anyone without a preference gets 0, without the order being asked. Nobody has a place of their own in a super over, so there everyone gets 0
     */
    private static double roleFit(Innings innings, Player player, Map<Player, Integer> order) {
        if (player.preference().none() || innings.getMatchType().isSuperOver()) {
            return 0;
        }
        Integer position = order.get(player);
        return player.preference().ratingPoints(position == null ? order.size() + 1 : position);
    }

    /**
     * Follows one innings as it's played, keeping where each batter's innings and the pressure had got to after its
     * finished overs, for whoever plays a whole innings over by over. It isn't safe to share between threads.
     * <p>
     * It unsettles the batters at every break as it comes, where reading the whole innings only does at the latest.
     * Those come to the same, as a break only starts the count of balls since one again, so long as the breaks don't
     * move. If it's shown another innings, a workload whose breaks may fall elsewhere, or overs that don't carry on
     * from the ones it has counted, it starts again.
     * <p>
     * It keeps the innings' minds too, and gives the same ones before every over, each left as one built afresh
     * would be ({@link PlayerMind#settle}). So the minds it gave for one over mustn't be read once it has been asked
     * for the next.
     */
    public static final class Following {
        private Innings innings;
        private Workload workload;
        private int counted;
        private Over lastCounted;
        private final Map<Player, BatterState> batters = new HashMap<>();
        /** Where each batter who had come in after the same overs did, from 1 for the first opener. */
        private final Map<Player, Integer> order = new HashMap<>();
        /** What each bowler had bowled lately, after the same overs. */
        private final Map<Player, RecentBalls> bowled = new HashMap<>();
        private Pressure pressure = Pressure.NONE;
        /** How tired the bowlers were after the same overs. */
        private final Workload.Following bowlersTiredness = new Workload.Following();
        /** The minds given for the last over, which are the next over's too if it's the same innings and captains. */
        private MatchMinds minds;
        private OptionalLong homeTeamId;
        private Map<String, Double> nerves;
        private Map<String, Double> confidence;
        private HeadToHead history;
        /**
         * The changes of ball after the same overs. Not a mind's, but the one thing kept from over to over that
         * {@link org.merrihurst.subtletungsten.engine.InningsCalculator} is given, so it follows the innings here.
         */
        private final BallChanges.Following ballChanges = new BallChanges.Following();

        /**
         * @return the changes of ball made in the innings being followed, which it keeps from over to over too
         */
        public BallChanges.Following ballChanges() {
            return ballChanges;
        }

        /**
         * The minds for the next over. An innings keeps its minds, as making 22 before every over costs a simulated
         * match a good deal, so the ones given before are no longer the minds of the over they were given for.
         * Whatever they've observed since, each is left as one built afresh would be.
         */
        private MatchMinds mindsFor(Innings innings, List<Over> overs, Workload workload, Captain battingCaptain,
                                    Captain bowlingCaptain, OptionalLong homeTeamId, Map<String, Double> nerves,
                                    Map<String, Double> confidence, HeadToHead history,
                                    Map<Player, BatterState> batters, Map<Player, Integer> order,
                                    Map<Player, RecentBalls> bowled, Pressure pressure) {
            // Asked only once catchUp has seen the innings, which drops the minds of any other, so only the captains,
            // the ground, the nerves, the confidence and the batting side are left to compare. A captain is compared
            // by identity: another one is another captain, however alike. An innings' sides are the same eleven
            // throughout, unless a concussed batter is replaced, when the replacement needs a mind of their own
            if (minds == null || minds.batting().captain() != battingCaptain
                    || minds.bowling().captain() != bowlingCaptain || !homeTeamId.equals(this.homeTeamId)
                    || !nerves.equals(this.nerves) || !confidence.equals(this.confidence)
                    || !history.equals(this.history)
                    || !sameEleven(minds.batting().team(), innings.getBattingTeam())) {
                this.homeTeamId = homeTeamId;
                this.nerves = nerves;
                this.confidence = confidence;
                this.history = history;
                minds = of(innings, overs, workload, battingCaptain, bowlingCaptain, homeTeamId, nerves, confidence,
                        history, batters, order, bowled, pressure, bowlersTiredness);
                return minds;
            }
            for (PlayerMind mind : minds.batting().minds()) {
                Player player = mind.player();
                mind.settle(innings.getAggression(player), 0, batters.getOrDefault(player, BatterState.NEW), pressure,
                        roleFit(innings, player, order));
            }
            Map<Player, Workload.Tiredness> tiredness = workload.tiredness(innings.getBowlingTeam().players(), overs,
                    bowlersTiredness);
            for (PlayerMind mind : minds.bowling().minds()) {
                Player player = mind.player();
                mind.settle(innings.getAggression(player), Workload.ratingCost(tiredness.get(player).total()),
                        batters.getOrDefault(player, BatterState.NEW), pressure, 0,
                        bowled.getOrDefault(player, RecentBalls.NONE));
            }
            return minds;
        }

        private static boolean sameEleven(Team minds, Team side) {
            return minds == side || minds.players().equals(side.players());
        }

        private void catchUp(Innings innings, List<Over> overs, Workload workload) {
            // The same workload has the same breaks. In an innings it's the very same one, so this seldom compares them
            boolean sameBreaks = workload == this.workload || workload.equals(this.workload);
            // The same overs with more added: the last one counted is still in its place
            boolean carriesOn = overs.size() >= counted && (counted == 0 || overs.get(counted - 1) == lastCounted);
            if (innings != this.innings) {
                // Another innings has other sides, or the same ones the other way round
                minds = null;
            }
            if (innings != this.innings || !sameBreaks || !carriesOn) {
                this.innings = innings;
                this.workload = workload;
                counted = 0;
                batters.clear();
                order.clear();
                bowled.clear();
                pressure = Pressure.NONE;
            }
            for (int i = counted; i < overs.size(); i++) {
                // One before the first over is no break for the batters, who haven't faced a ball yet. It has to be
                // left out by hand, as no overs have been bowled before the latest break when there hasn't been one
                if (i > 0 && workload.oversBeforeLatestBreak(i) == i) {
                    batters.replaceAll((_, state) -> state.afterBreak());
                }
                for (BallResult ball : overs.get(i).ballResults()) {
                    batters.put(ball.batter(), batters.getOrDefault(ball.batter(), BatterState.NEW).after(ball));
                    pressure = pressure.after(ball);
                    comeIn(order, ball);
                }
                bowl(bowled, overs.get(i).bowler(), overs.get(i).ballResults());
            }
            counted = overs.size();
            lastCounted = overs.isEmpty() ? null : overs.getLast();
        }
    }

    private static MatchMinds of(Innings innings, List<Over> overs, Workload workload, Captain battingCaptain,
                                 Captain bowlingCaptain, OptionalLong homeTeamId, Map<String, Double> nerves,
                                 Map<String, Double> confidence, HeadToHead history,
                                 Map<Player, BatterState> batters, Map<Player, Integer> order,
                                 Map<Player, RecentBalls> bowled, Pressure pressure,
                                 Workload.Following tired) {
        Pressure sharedPressure = pressure;
        double groundEdge = groundEdge(innings, homeTeamId);
        // Only the side bowling in this innings can tire from it, and Workload only counts that side's overs
        // The batting side's edge is the opposite of the bowling side's. Nothing reads it while they bat, but it keeps
        // every mind's view of the ground the same whichever end of the innings it's built from
        Team battingTeam = innings.getBattingTeam();
        SideMinds batting = new SideMinds(battingTeam, battingCaptain,
                p -> new PlayerMind(p, innings.getAggression(p), 0, -groundEdge, nerves.getOrDefault(p.name(), 0.0),
                        confidence.getOrDefault(p.name(), 0.0), Captaincy.lift(battingTeam, p),
                        batters.getOrDefault(p, BatterState.NEW), sharedPressure, Map.of(),
                        roleFit(innings, p, order)));
        // Worked out for the whole side from one reading of the overs, rather than one a player
        Map<Player, Workload.Tiredness> tiredness = workload.tiredness(innings.getBowlingTeam().players(), overs,
                tired);
        Team bowlingTeam = innings.getBowlingTeam();
        SideMinds bowling = new SideMinds(bowlingTeam, bowlingCaptain,
                p -> new PlayerMind(p, innings.getAggression(p), Workload.ratingCost(tiredness.get(p).total()),
                        groundEdge, nerves.getOrDefault(p.name(), 0.0), confidence.getOrDefault(p.name(), 0.0),
                        Captaincy.lift(bowlingTeam, p), batters.getOrDefault(p, BatterState.NEW), sharedPressure,
                        history.against(p.name()), 0, bowled.getOrDefault(p, RecentBalls.NONE)));
        return new MatchMinds(batting, bowling);
    }

    /**
     * The bowling rating points a side's bowlers gain at their own ground, and its visitors' bowlers lose there (see
     * {@link PlayerMind#bowlingRatingLost()}), so that a home side wins {@link #HOME_SHARE} of its decided matches.
     * Knowing the pitch's hidden patches and its type at the toss is worth half a point of that share by itself. A
     * point of edge counts for more balls in a long match, so the edge is smallest there, and largest in a 50-over
     * match, where a point does least.
     */
    public static double homeEdge(MatchType type) {
        return switch (type.tempo()) {
            case LONG -> 0.6;
            case ONE_DAY -> 1.2;
            case TWENTY20 -> 1.0;
        };
    }

    /**
     * @return the bowling rating points the side bowling in the innings gains from where it's played: the home
     * edge for the home side, as much taken off for the visitors, and nothing at a ground that's neither side's
     */
    private static double groundEdge(Innings innings, OptionalLong homeTeamId) {
        if (homeTeamId.isEmpty()) {
            return 0;
        }
        long home = homeTeamId.getAsLong();
        double edge = homeEdge(innings.getMatchType());
        if (innings.getBowlingTeam().id() == home) {
            return edge;
        }
        return innings.getBattingTeam().id() == home ? -edge : 0;
    }

    /**
     * Players are equal by name, so a name on both XIs finds the batting side's player, as the side batting is
     * looked at first.
     *
     * @throws IllegalArgumentException if the player is in neither side's XI
     */
    public PlayerMind mind(Player player) {
        return batting.includes(player) ? batting.mind(player) : bowling.mind(player);
    }

    /**
     * @return the minds of the side batting or bowling, for example to ask the side that could review an appeal,
     * whose captain makes the call for the side as it now stands
     */
    public SideMinds sideOf(Appeal.Side side) {
        return side == Appeal.Side.BATTING ? batting : bowling;
    }

    /**
     * Shows the ball to every player on both sides.
     */
    public void observe(BallResult ball) {
        batting.observe(ball);
        bowling.observe(ball);
    }

    /**
     * Tells every player on both sides that play has resumed after a break.
     */
    public void observeBreak() {
        batting.observeBreak();
        bowling.observeBreak();
    }
}
