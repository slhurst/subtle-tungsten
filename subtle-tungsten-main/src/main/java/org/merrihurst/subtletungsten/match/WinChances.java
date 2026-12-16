package org.merrihurst.subtletungsten.match;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.api.dto.toclient.ChanceReport;
import org.merrihurst.subtletungsten.engine.chance.Chance;
import org.merrihurst.subtletungsten.engine.chance.WinSimulator;
import org.merrihurst.subtletungsten.engine.moment.MomentRule;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The chances of each result at any ball of a match (docs/win-probability.md), from {@link WinSimulator}. Nothing is
 * saved: the chances are a function of the scorecard, so they're worked out when asked for and kept while the match
 * is in memory.
 * <p>
 * The methods that take a match read its inningses, so call them while holding the latest innings' lock, apart from
 * {@link #report}, which takes it itself and works from a copy.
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
     * @param runs how many times to play each position out, or 0 to work nothing out
     */
    public WinChances(@Value("${subtletungsten.win-chance-runs:200}") int runs) {
        this.runs = runs;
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
            chance = WinSimulator.chance(match, innings, balls, times);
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
     * @return the chances over the match so far, and for a finished one the ball they turned on
     */
    public ChanceReport report(Match match) {
        Match copy = detached(match);
        List<ChanceReport.Point> points = new ArrayList<>();
        if (runs == 0 || copy.inningses().isEmpty()) {
            return new ChanceReport(copy.playerTeam().name(), copy.opposingTeam().name(), points, null);
        }
        int every = copy.type().isMultiDay() ? MULTI_DAY_OVERS : 1;
        double oversBefore = 0;
        // The stretch between points that moved the chances furthest
        int turnInnings = 0;
        int turnFrom = 0;
        int turnTo = 0;
        double turned = -1;
        Chance previous = at(copy, 0, 0);
        points.add(point(0, previous));
        for (int i = 0; i < copy.inningses().size(); i++) {
            List<List<BallResult>> overs = overs(copy.inningses().get(i));
            int balls = 0;
            int from = 0;
            for (int o = 0; o < overs.size(); o++) {
                balls += overs.get(o).size();
                if ((o + 1) % every == 0 || o == overs.size() - 1) {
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
        String turningPoint = copy.isComplete() ? turningPoint(copy, turnInnings, turnFrom, turnTo) : null;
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

    private static long history(Match match, int innings, int balls) {
        long hash = 17;
        for (int i = 0; i <= innings; i++) {
            int left = i == innings ? balls : Integer.MAX_VALUE;
            Innings played = match.inningses().get(i);
            hash = 31 * hash + played.getOvers().stream().map(o -> o.bowler().name()).toList().hashCode();
            for (List<BallResult> over : overs(played)) {
                for (int b = 0; b < over.size() && left > 0; b++, left--) {
                    BallResult ball = over.get(b);
                    hash = 31 * hash + Objects.hash(ball.runs(), ball.wicket(), String.valueOf(ball.extra()),
                            ball.batter().name(), ball.awaitingReview());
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
                match.ground(), match.category(), match.reserves());
    }
}
