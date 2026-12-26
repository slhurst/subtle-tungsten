package org.merrihurst.subtletungsten.match;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.common.collect.ImmutableList;
import jakarta.annotation.PreDestroy;
import org.merrihurst.subtletungsten.api.dto.toclient.ChanceReport;
import org.merrihurst.subtletungsten.engine.chance.Chance;
import org.merrihurst.subtletungsten.engine.chance.NativeWinSimulator;
import org.merrihurst.subtletungsten.engine.chance.WinSimulator;
import org.merrihurst.subtletungsten.engine.moment.MomentRule;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * The chances of each result at any ball of a match (docs/win-probability.md), from {@link WinSimulator}, or
 * {@link NativeWinSimulator} where the app is given the Rust port. Nothing is saved: the chances are a function of the scorecard, so they're worked out when asked for and kept while the match
 * is in memory.
 * <p>
 * The methods that take a match read its inningses, so call them while holding the latest innings' lock, apart from
 * {@link #report} and {@link #warm}, which take it themselves and work from a copy.
 * <p>
 * A chart worked out only when the end page asks for it keeps the user waiting, as it plays the rest of the match out
 * from every point at once. So {@link #warm} works its points out as the overs are played, on a thread of its own,
 * which leaves the end page the last of them to find.
 */
@Service
public class WinChances {

    /** Works out nothing: no ball swings anything, and no moment says what the chances were. */
    public static final WinChances NONE = new WinChances(0);

    /** A ball that moves a chance this far is a moment. */
    static final double SWING = 0.2;

    /** A turning point has to move a chance at least this far to be worth naming. */
    static final double TURNING_POINT = 0.1;

    /** A multi-day match is long and each of its runs slow, so its chart has a point this many overs apart. */
    static final int MULTI_DAY_OVERS = 10;

    /** The most positions kept of one side's matches, which is several matches' worth. */
    private static final int MOST_KEPT = 5_000;

    private static final Logger LOG = LoggerFactory.getLogger(WinChances.class);

    private final int runs;
    private final Simulator simulator;

    /**
     * One thread, so that a match's points are worked out one at a time, in order. It only hands the positions to
     * the simulator, whose own threads play them, and it's a daemon, so it never keeps the app from stopping.
     */
    private final ExecutorService warming = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "win-chances");
        thread.setDaemon(true);
        return thread;
    });

    /** The matches waiting to be warmed, so that overs played faster than they're worked out don't queue one each. */
    private final Set<Waiting> waiting = ConcurrentHashMap.newKeySet();

    /**
     * @param side the match's player team, by identity, as two clients' matches can share an id
     */
    private record Waiting(long matchId, Identity side) {
    }

    /**
     * By the identity of the side, so that a match's chances go when it's no longer in memory.
     */
    private final Cache<Team, Cache<Key, Chance>> known = CacheBuilder.newBuilder().weakKeys().build();

    /**
     * @param history a hash of every ball before the position, so that a changed ball, such as one reviewed, is
     *                worked out afresh
     * @param opponents the other side, by identity, as {@code Team} equality is by id alone
     */
    private record Key(long matchId, Identity opponents, int innings, int balls, long history) {
    }

    private record Identity(Team team) {
        @Override
        public boolean equals(Object other) {
            return other instanceof Identity(Team same) && same == team;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(team);
        }
    }

    /**
     * @param runs       how many times to play each position out, or 0 to work nothing out
     * @param nativePort the Rust port, if the app is given it
     */
    @Autowired
    public WinChances(@Value("${subtletungsten.win-chance-runs:200}") int runs,
                      Optional<NativeWinSimulator> nativePort) {
        this.runs = runs;
        this.simulator = nativePort.<Simulator>map(port -> port::chance).orElse(WinSimulator::chance);
    }

    /**
     * The chances as this engine finds them.
     */
    public WinChances(int runs) {
        this(runs, Optional.empty());
    }

    private interface Simulator {
        Chance chance(Match match, int innings, int balls, int runs);
    }

    /**
     * @param innings which innings, counting from 0
     * @param balls   how many of its deliveries had been bowled
     */
    Chance at(Match match, int innings, int balls) {
        Key key = new Key(match.id(), new Identity(match.opposingTeam()), innings, balls,
                history(match, innings, balls));
        Cache<Key, Chance> ofSide = known.asMap().computeIfAbsent(match.playerTeam(),
                _ -> CacheBuilder.newBuilder().maximumSize(MOST_KEPT).build());
        Chance chance = ofSide.getIfPresent(key);
        if (chance == null) {
            // Not a loading cache, which would hold up others while it's worked out, and twice gives the same answer
            int times = match.type().isMultiDay() ? Math.max(1, runs * 2 / 3) : runs;
            chance = simulator.chance(match, innings, balls, times);
            ofSide.put(key, chance);
        }
        return chance;
    }

    /**
     * @return which balls of an innings swung the chances
     */
    MomentRule.Swings swings(Match match, int innings) {
        if (runs == 0) {
            return MomentRule.Swings.NONE;
        }
        return (over, ball) -> {
            int before = match.inningses().get(innings).getOvers().stream().limit(over)
                    .mapToInt(o -> o.ballResults().size()).sum() + ball;
            try {
                return at(match, innings, before + 1).swingFrom(at(match, innings, before)) >= SWING;
            } catch (RuntimeException e) {
                // The chances are only for information, so mustn't cost the user their reply
                LOG.warn("Couldn't work out the chances in match {}", match.id(), e);
                return false;
            }
        };
    }

    /**
     * @param before how many of the innings' deliveries came before the ball
     * @return how the ball moved the chances, in words, or {@code null} if nothing is worked out
     */
    String moved(Match match, int innings, int before) {
        if (runs == 0) {
            return null;
        }
        try {
            return describe(match, at(match, innings, before), at(match, innings, before + 1));
        } catch (RuntimeException e) {
            LOG.warn("Couldn't work out the chances in match {}", match.id(), e);
            return null;
        }
    }

    /**
     * @return the chance that moved furthest, e.g. {@code "Surrey's win chance: 32% to 61%"}
     */
    static String describe(Match match, Chance before, Chance after) {
        // The side that gained is named, even if another chance fell further, as a gain is what people follow
        double win = after.win() - before.win();
        double draw = after.draw() - before.draw();
        double loss = after.loss() - before.loss();
        if (win >= draw && win >= loss) {
            return moved(match.playerTeam().name() + "'s win chance", before.win(), after.win());
        }
        return loss >= draw ? moved(match.opposingTeam().name() + "'s win chance", before.loss(), after.loss())
                : moved("Chance of a draw", before.draw(), after.draw());
    }

    private static String moved(String name, double from, double to) {
        return name + ": " + percent(from) + "% to " + percent(to) + "%";
    }

    private static int percent(double chance) {
        return (int) Math.round(chance * 100);
    }

    /**
     * Works out, in the background, the chances the match's chart will ask for that more play can't move: the start,
     * each finished over the chart has a point for, the end of each finished innings, and the balls of the stretch
     * that has moved the chances furthest so far, which the turning point is found among unless a later one moves
     * them further. For a finished match that is the whole report. The over in progress, and in a multi-day match
     * the latest over when it isn't one the chart shows, will have been bowled past by the time the chart is drawn.
     * <p>
     * Call it once an over has been played, and never while holding a lock, though it takes none itself until its
     * thread runs.
     * <p>
     * It reads the match when its turn comes, not when it's asked, so a match asked about twice before then is worked
     * out once, as it then stands. The match is held only until then.
     *
     * @return what's done when the points are known, or already if nothing is worked out or the match is waiting
     */
    public CompletableFuture<Void> warm(Match match) {
        Waiting key = new Waiting(match.id(), new Identity(match.playerTeam()));
        if (runs == 0 || !waiting.add(key)) {
            return CompletableFuture.completedFuture(null);
        }
        try {
            return CompletableFuture.runAsync(() -> {
                // Before the match is read, so that an over played from here on asks again
                waiting.remove(key);
                try {
                    report(detached(match), true);
                } catch (RuntimeException e) {
                    // The chart will work out whatever is missing when it's asked for
                    LOG.warn("Couldn't work out the chances in match {} ahead of its chart", match.id(), e);
                }
            }, warming);
        } catch (RejectedExecutionException e) {
            // The app is stopping. Warming is only a head start, so it must never cost the user the reply to the
            // over they played, nor leave the match waiting for a turn that won't come
            waiting.remove(key);
            return CompletableFuture.completedFuture(null);
        }
    }

    /**
     * @return the balls of each finished over of the innings, without the over in progress, which {@link #overs}
     * adds
     */
    private static List<List<BallResult>> finished(Innings innings) {
        List<List<BallResult>> overs = new ArrayList<>();
        innings.getOvers().forEach(o -> overs.add(o.ballResults()));
        return overs;
    }

    /**
     * @return how many overs apart the chart's points are
     */
    private static int every(Match match) {
        return match.type().isMultiDay() ? MULTI_DAY_OVERS : 1;
    }

    /**
     * @return whether the chances at a position have been worked out and are still kept
     */
    boolean known(Match match, int innings, int balls) {
        Cache<Key, Chance> ofSide = known.getIfPresent(match.playerTeam());
        return ofSide != null && ofSide.getIfPresent(new Key(match.id(), new Identity(match.opposingTeam()), innings,
                balls, history(match, innings, balls))) != null;
    }

    @PreDestroy
    void shutDown() {
        warming.shutdownNow();
    }

    /**
     * @return the chances over the match so far, and for a finished one the ball they turned on
     */
    public ChanceReport report(Match match) {
        return report(detached(match), false);
    }

    /**
     * @param copy    a copy of the match that nothing else changes
     * @param settled whether to leave out what more play would move, as {@link #warm} does: the latest overs of an
     *                innings in progress that aren't yet a point of the chart. The turning point is then found for a
     *                match in progress too, for the sake of working out the chances it's found from
     */
    private ChanceReport report(Match copy, boolean settled) {
        List<ChanceReport.Point> points = new ArrayList<>();
        if (runs == 0 || copy.inningses().isEmpty()) {
            return new ChanceReport(copy.playerTeam().name(), copy.opposingTeam().name(), points, null);
        }
        int every = every(copy);
        double oversBefore = 0;
        // The stretch between points that moved the chances furthest
        int turnInnings = 0;
        int turnFrom = 0;
        int turnTo = 0;
        double turned = -1;
        Chance previous = at(copy, 0, 0);
        points.add(point(0, previous));
        for (int i = 0; i < copy.inningses().size(); i++) {
            Innings innings = copy.inningses().get(i);
            // The latest over of an innings still going is a point only until the next is bowled
            boolean toItsEnd = !settled || innings.getStatus() == InningsStatus.COMPLETE;
            List<List<BallResult>> overs = toItsEnd ? overs(innings) : finished(innings);
            int balls = 0;
            int from = 0;
            for (int o = 0; o < overs.size(); o++) {
                balls += overs.get(o).size();
                if ((o + 1) % every == 0 || (toItsEnd && o == overs.size() - 1)) {
                    Chance chance = at(copy, i, balls);
                    points.add(point(oversBefore + o + Math.min(1, (double) Over.legalBalls(overs.get(o)) / copy.type().ballsPerOver()), chance));
                    if (chance.swingFrom(previous) > turned) {
                        turned = chance.swingFrom(previous);
                        turnInnings = i;
                        turnFrom = from;
                        turnTo = balls;
                    }
                    previous = chance;
                    from = balls;
                }
            }
            oversBefore += overs.size();
        }
        String turningPoint = copy.isComplete() || settled ? turningPoint(copy, turnInnings, turnFrom, turnTo) : null;
        return new ChanceReport(copy.playerTeam().name(), copy.opposingTeam().name(), List.copyOf(points),
                turningPoint);
    }

    private static ChanceReport.Point point(double overs, Chance chance) {
        int win = percent(chance.win());
        // Both rounding up mustn't make more than a hundred
        int loss = Math.min(percent(chance.loss()), 100 - win);
        return new ChanceReport.Point(overs, win, Math.max(0, 100 - win - loss), loss);
    }

    /**
     * Narrows the stretch that moved the chances furthest to its over that did, and that over to its ball.
     */
    private String turningPoint(Match match, int innings, int from, int to) {
        List<List<BallResult>> overs = overs(match.inningses().get(innings));
        int before = 0;
        int overStart = 0;
        int overNumber = 0;
        double most = -1;
        for (int o = 0; o < overs.size(); o++) {
            int end = before + overs.get(o).size();
            if (before >= from && end <= to) {
                double swing = at(match, innings, end).swingFrom(at(match, innings, before));
                if (swing > most) {
                    most = swing;
                    overStart = before;
                    overNumber = o;
                }
            }
            before = end;
        }
        if (most < 0) {
            return null;
        }
        List<BallResult> over = overs.get(overNumber);
        int turn = 0;
        double furthest = -1;
        int legal = 0;
        int legalBalls = 0;
        for (int b = 0; b < over.size(); b++) {
            legal += over.get(b).isLegal() ? 1 : 0;
            double swing = at(match, innings, overStart + b + 1).swingFrom(at(match, innings, overStart + b));
            if (swing > furthest) {
                furthest = swing;
                turn = b;
                legalBalls = over.get(b).isLegal() ? legal : legal + 1;
            }
        }
        if (furthest < TURNING_POINT) {
            return null;
        }
        BallResult ball = over.get(turn);
        Innings played = match.inningses().get(innings);
        String bowler = overNumber < played.getOvers().size() ? played.getOvers().get(overNumber).bowler().name()
                : played.getPartOver().bowler().name();
        String what = ball.wicket() ? "WICKET, " + ball.dismissed().name() + " out"
                : ball.penaltyRuns() > 0 ? ball.runs() + " penalty runs"
                : ball.runs() == 0 ? "no run" : ball.runs() == 1 ? "1 run" : ball.runs() + " runs";
        return Highlights.inningsName(innings + 1) + ", " + overNumber + "." + legalBalls + ": " + bowler + " to "
                + ball.batter().name() + ", " + what + ". " + describe(match, at(match, innings, overStart + turn),
                at(match, innings, overStart + turn + 1)) + ".";
    }

    private static List<List<BallResult>> overs(Innings innings) {
        List<List<BallResult>> overs = new ArrayList<>();
        innings.getOvers().forEach(o -> overs.add(o.ballResults()));
        PartOver partOver = innings.getPartOver();
        if (partOver != null && !partOver.balls().isEmpty()) {
            overs.add(partOver.balls());
        }
        return overs;
    }

    /**
     * @return a hash of what the position was played from: every ball before it, and who bowled each of their overs.
     * Nothing after it counts, so the position is still known once more has been bowled
     */
    private static long history(Match match, int innings, int balls) {
        long hash = 17;
        for (int i = 0; i <= innings; i++) {
            int left = i == innings ? balls : Integer.MAX_VALUE;
            Innings played = match.inningses().get(i);
            List<Over> finished = played.getOvers();
            PartOver partOver = played.getPartOver();
            int overs = finished.size() + (partOver != null && !partOver.balls().isEmpty() ? 1 : 0);
            for (int o = 0; o < overs && left > 0; o++) {
                boolean bowled = o < finished.size();
                List<BallResult> over = bowled ? finished.get(o).ballResults() : partOver.balls();
                hash = 31 * hash + (bowled ? finished.get(o).bowler() : partOver.bowler()).name().hashCode();
                for (int b = 0; b < over.size() && left > 0; b++, left--) {
                    BallResult ball = over.get(b);
                    hash = 31 * hash + Objects.hash(ball.runs(), ball.wicket(), String.valueOf(ball.extra()),
                            ball.batter().name(), ball.awaitingReview());
                    if (ball.rareCall() != null) {
                        // Who is on strike, and what the next innings opens with, can turn on it
                        hash = 31 * hash + ball.rareCall().name().hashCode();
                    }
                }
            }
        }
        return hash;
    }

    /**
     * @return a copy of the match that can be read without its lock
     */
    private static Match detached(Match match) {
        List<Innings> copies = match.inningses().stream()
                .map(innings -> MatchService.locked(innings, () -> innings.copyAt(innings.getOvers().size(),
                        innings.getPartOver(), _ -> false)))
                .toList();
        return new Match(match.id(), ImmutableList.copyOf(copies), match.playerTeam(),
                match.opposingTeam(), match.type(), match.toss(), match.weather(), match.surface(), match.fitness(),
                match.ground(), match.category(), match.reserves()).withTieBreak(match.tieBreak())
                .withDayNight(match.dayNight());
    }
}
