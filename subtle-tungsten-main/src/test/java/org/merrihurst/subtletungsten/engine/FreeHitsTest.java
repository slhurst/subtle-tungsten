package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.ball.Delivery;
import org.merrihurst.subtletungsten.engine.mind.MatchMinds;
import org.merrihurst.subtletungsten.engine.mind.PlayerMind;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.engine.mind.SideMinds;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

/**
 * How {@link OverCalculator} bowls the free hit after a no-ball.
 */
class FreeHitsTest {

    private final Team batting = Teams.numbered("Batting", 1, "Batter ", (_, b) -> b.batting(50).bowling(10));
    private final Team bowling = Teams.numbered("Bowling", 2, "Bowler ", (_, b) -> b.batting(10).bowling(50));
    private final Player bowler = bowling.players().get(5);
    private final Player striker = batting.players().get(0);
    private final Player nonStriker = batting.players().get(1);
    /** Every ball the umpire was asked about. */
    private final List<BallResult> umpired = new ArrayList<>();

    /**
     * Plays the results in order, one a ball, then dot balls, keeping every delivery it was asked to bowl.
     */
    private static final class Scripted implements BallCalculator {
        private final Deque<Function<Player, BallResult>> script;
        private final List<Delivery> bowled = new ArrayList<>();

        @SafeVarargs
        Scripted(Function<Player, BallResult>... script) {
            this.script = new ArrayDeque<>(List.of(script));
        }

        @Override
        public BallResult calculateBall(Delivery delivery) {
            bowled.add(delivery);
            Function<Player, BallResult> next = script.poll();
            return next == null ? new BallResult(0, false, delivery.batter(), null) : next.apply(delivery.batter());
        }
    }

    private static Function<Player, BallResult> noBall() {
        return batter -> BallResult.extra(Extra.NO_BALL, 1, batter);
    }

    private static Function<Player, BallResult> wide() {
        return batter -> BallResult.extra(Extra.WIDE, 1, batter);
    }

    private static Function<Player, BallResult> out(WicketType type) {
        return batter -> type == WicketType.RUN_OUT ? BallResult.runOut(1, batter, false)
                : new BallResult(0, true, batter, type);
    }

    private Over bowl(Scripted calculator, MatchType type, boolean freeHits) {
        Umpiring umpire = (ball, _, _) -> {
            umpired.add(ball);
            return ball;
        };
        OverCalculator overCalculator = new OverCalculator(calculator, Fielding.unseeded(), umpire);
        MatchMinds minds = new MatchMinds(
                new SideMinds(batting, new RulebookCaptain(), p -> new PlayerMind(p, BattingAggression.DEFEND, 0)),
                new SideMinds(bowling, new RulebookCaptain(), p -> new PlayerMind(p, BattingAggression.NEUTRAL, 0)));
        OverCalculator.Conditions conditions = OverCalculator.Conditions.of(type,
                batting.players().subList(2, batting.players().size()), null, OptionalInt.empty(),
                OverCalculator.OnWicket.SEND_IN_NEXT, PitchAttributes.MIDWAY, minds).withFreeHits(freeHits);
        OverCalculator.Result result = overCalculator.bowl(PartOver.start(bowler, striker, nonStriker), conditions);
        return ((OverCalculator.Result.Finished) result).over();
    }

    @Test
    void theBallAfterANoBallIsAFreeHitTheBatterSwingsAt() {
        Scripted calculator = new Scripted(noBall());
        bowl(calculator, MatchType.TWENTY_OVER, true);
        assertFalse(calculator.bowled.get(0).freeHit());
        Delivery freeHit = calculator.bowled.get(1);
        assertTrue(freeHit.freeHit());
        // Told to defend, but with nothing to lose
        assertEquals(BattingAggression.ATTACK, freeHit.aggression());
        assertFalse(calculator.bowled.get(2).freeHit());
        assertEquals(BattingAggression.DEFEND, calculator.bowled.get(2).aggression());
    }

    @Test
    void aBatterBowledOffAFreeHitIsNotOut() {
        Over over = bowl(new Scripted(noBall(), out(WicketType.BOWLED)), MatchType.TWENTY_OVER, true);
        BallResult freeHit = over.ballResults().get(1);
        assertFalse(freeHit.wicket());
        assertEquals(0, freeHit.runs());
        assertEquals(striker, freeHit.batter());
        // Nothing off it could be LBW or caught behind, so the umpire isn't asked
        assertEquals(over.ballResults().size() - 1, umpired.size());
    }

    @Test
    void aBatterCanBeRunOutOffAFreeHit() {
        Over over = bowl(new Scripted(noBall(), out(WicketType.RUN_OUT)), MatchType.FIFTY_OVER, true);
        BallResult freeHit = over.ballResults().get(1);
        assertTrue(freeHit.wicket());
        assertEquals(WicketType.RUN_OUT, freeHit.wicketType());
    }

    @Test
    void aWideOffAFreeHitLeavesTheNextBallAFreeHit() {
        Scripted calculator = new Scripted(noBall(), wide(), out(WicketType.CAUGHT));
        Over over = bowl(calculator, MatchType.TWENTY_OVER, true);
        assertTrue(calculator.bowled.get(2).freeHit());
        assertFalse(over.ballResults().get(2).wicket());
        assertFalse(calculator.bowled.get(3).freeHit());
    }

    @Test
    void aTestHasNoFreeHits() {
        Scripted calculator = new Scripted(noBall(), out(WicketType.BOWLED));
        Over over = bowl(calculator, MatchType.TEST, true);
        assertFalse(calculator.bowled.get(1).freeHit());
        assertTrue(over.ballResults().get(1).wicket());
    }

    @Test
    void withoutFreeHitsTheBallAfterANoBallIsLikeAnyOther() {
        Scripted calculator = new Scripted(noBall(), out(WicketType.LBW));
        Over over = bowl(calculator, MatchType.TWENTY_OVER, false);
        assertFalse(calculator.bowled.get(1).freeHit());
        assertEquals(BattingAggression.DEFEND, calculator.bowled.get(1).aggression());
        assertTrue(over.ballResults().get(1).wicket());
    }

    @Test
    void onlyTheBowlersWicketsAreTakenAwayOffAFreeHit() {
        BallResult dot = new BallResult(2, false, striker, null);
        assertSame(dot, OverCalculator.offAFreeHit(dot));
        BallResult obstructing = new BallResult(0, true, striker, WicketType.OBSTRUCTING_THE_FIELD);
        assertSame(obstructing, OverCalculator.offAFreeHit(obstructing));
        assertFalse(OverCalculator.offAFreeHit(new BallResult(0, true, striker, WicketType.STUMPED)).wicket());
        assertFalse(OverCalculator.offAFreeHit(new BallResult(0, true, striker, null)).wicket());
    }
}
