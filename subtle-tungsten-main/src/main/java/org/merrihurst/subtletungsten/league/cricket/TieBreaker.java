package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.engine.Delivering;
import org.merrihurst.subtletungsten.engine.Fielding;
import org.merrihurst.subtletungsten.engine.Fumbling;
import org.merrihurst.subtletungsten.engine.InningsCalculator;
import org.merrihurst.subtletungsten.engine.Knocks;
import org.merrihurst.subtletungsten.engine.OverCalculator;
import org.merrihurst.subtletungsten.engine.Strokeplay;
import org.merrihurst.subtletungsten.engine.Umpiring;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.mind.Captain;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * Settles a cup tie that the match didn't: by a super over, or by a bowl-out if there's no playing one, or if super
 * overs keep being tied. Everything comes from the tie-break's own generator.
 */
final class TieBreaker {
    private static final int SUPER_OVERS_BEFORE_A_BOWL_OUT = 3;
    private static final int SUPER_OVER_WICKETS = 2;
    private static final int BOWL_OUT_BALLS = 5;

    private final RandomGenerator random;
    private final Set<Player> unfit;
    private final Weather weather;

    /**
     * @param weather the weather the super overs are played in, which is the match's once it's over (see
     *                {@link org.merrihurst.subtletungsten.model.Match#weatherAfterPlay()}), so any dew that fell
     *                on the chase is on the super overs too
     */
    TieBreaker(RandomGenerator random, Set<Player> unfit, Weather weather) {
        this.random = random;
        this.unfit = unfit;
        this.weather = weather;
    }

    /**
     * @param winner the side that won
     * @param how    how it did, to follow its name, e.g. {@code won the super over}
     */
    record Won(Team winner, String how) {
    }

    /**
     * @param first    the side to bat first in a super over
     * @param playable whether the weather allows one
     */
    Won settle(Team first, Team second, boolean playable) {
        for (int i = 0; playable && i < SUPER_OVERS_BEFORE_A_BOWL_OUT; i++) {
            int target = superOver(first, second, null) + 1;
            int reply = superOver(second, first, target);
            if (reply != target - 1) {
                return new Won(reply >= target ? second : first, "won the super over");
            }
        }
        return bowlOut(first, second);
    }

    /**
     * One over, which ends early at the second wicket or once the target is passed. The best three batters go in. It's
     * open to the package so that a test can play one alone.
     *
     * @return the runs scored
     */
    int superOver(Team batting, Team bowling, Integer runsToWin) {
        List<Player> order = batting.players().stream()
                .sorted(Comparator.comparingInt((Player p) -> p.battingAttributes().overallRating()).reversed())
                .toList();
        Team lineUp = new Team(order, batting.name(), batting.id(), batting.wicketkeeper(), batting.captain());
        Innings innings = new Innings(bowling, lineUp, _ -> false, MatchType.TWENTY_OVER);
        innings.setMaxOvers(1);
        innings.setRunsToWin(runsToWin);
        Captain captain = new RulebookCaptain();
        AttributeBasedBallCalculator balls = new AttributeBasedBallCalculator(random.nextInt());
        long fieldingSeed = random.nextLong();
        // Fumbles come from a stream derived from fielding's seed rather than another draw, so the super over and the
        // bowl-out draw what they did before fielders fumbled
        InningsCalculator calculator = new InningsCalculator(new OverCalculator(balls,
                Fielding.seeded(new java.util.SplittableRandom(fieldingSeed)), Umpiring.perfect(),
                Delivering.unseeded(), Strokeplay.unseeded(), Knocks.unseeded(),
                Fumbling.seeded(new java.util.SplittableRandom(fieldingSeed).split())));
        captain.instructBatters(innings);
        calculator.calculateNextOver(innings, bowlers(bowling).getFirst(), InningsCalculator.Captains.both(captain),
                PitchAttributes.MIDWAY, Workload.NONE, weather);
        int runs = 0;
        int wickets = 0;
        for (Over over : innings.getOvers()) {
            for (BallResult ball : over.ballResults()) {
                if (wickets == SUPER_OVER_WICKETS) {
                    break;
                }
                runs += ball.runs();
                wickets += ball.wicket() ? 1 : 0;
            }
        }
        return runs;
    }

    /**
     * @return the side's bowlers who are fit, best first
     */
    private List<Player> bowlers(Team team) {
        return team.players().stream()
                .filter(p -> !p.equals(team.wicketkeeper()) && !unfit.contains(p))
                .sorted(Comparator.comparingInt((Player p) -> p.bowlingAttributes().overallRating()).reversed())
                .toList();
    }

    /**
     * Five bowlers from each side bowl a ball each at unguarded stumps, then one each in turn until a side is ahead.
     */
    private Won bowlOut(Team first, Team second) {
        List<Player> firstBowlers = new ArrayList<>(bowlers(first));
        List<Player> secondBowlers = new ArrayList<>(bowlers(second));
        int firstHits = 0;
        int secondHits = 0;
        for (int ball = 0; ball < BOWL_OUT_BALLS || firstHits == secondHits; ball++) {
            firstHits += hits(firstBowlers.get(ball % firstBowlers.size())) ? 1 : 0;
            secondHits += hits(secondBowlers.get(ball % secondBowlers.size())) ? 1 : 0;
        }
        return new Won(firstHits > secondHits ? first : second, "won the bowl-out "
                + Math.max(firstHits, secondHits) + "-" + Math.min(firstHits, secondHits));
    }

    private boolean hits(Player bowler) {
        return random.nextDouble() < 0.2 + 0.004 * bowler.bowlingAttributes().overallRating();
    }
}
