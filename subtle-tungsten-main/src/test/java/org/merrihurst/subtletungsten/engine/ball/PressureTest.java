package org.merrihurst.subtletungsten.engine.ball;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PressureTest {

    private static final Player BATTER = Players.player("Batter");
    private static final Player FIELDER = Players.player("Fielder");
    private static final BallResult DOT = new BallResult(0, false, BATTER, null);
    private static final BallResult SINGLE = new BallResult(1, false, BATTER, null);

    @Test
    void anInningsStartsWithNoPressure() {
        assertEquals(Pressure.NONE, Pressure.of(List.of()));
    }

    @Test
    void dotBallsBuildUpUntilARunIsScored() {
        assertEquals(new Pressure(3, 3), Pressure.of(List.of(DOT, DOT, DOT)));
        assertEquals(new Pressure(1, 5), Pressure.of(List.of(DOT, DOT, DOT, SINGLE, DOT)));
    }

    @Test
    void extrasRelieveThePressureAsTheScoreMoves() {
        assertEquals(new Pressure(0, 3), Pressure.of(List.of(DOT, DOT, BallResult.extra(Extra.LEG_BYE, 1, BATTER))));
        assertEquals(new Pressure(0, 2), Pressure.of(List.of(DOT, DOT, BallResult.extra(Extra.WIDE, 1, BATTER))));
    }

    @Test
    void aWideIsntPartOfThePartnershipsBallsButANoBallIs() {
        assertEquals(1, new Pressure(0, 0).after(BallResult.extra(Extra.NO_BALL, 1, BATTER)).partnershipBalls());
        assertEquals(0, new Pressure(0, 0).after(BallResult.extra(Extra.WIDE, 1, BATTER)).partnershipBalls());
    }

    @Test
    void aWicketEndsThePartnershipButNotTheRunOfDots() {
        BallResult bowled = new BallResult(0, true, BATTER, WicketType.BOWLED);
        assertEquals(new Pressure(3, 0), Pressure.of(List.of(DOT, DOT, bowled)));
    }

    @Test
    void aRunOutAfterARunEndsBoth() {
        assertEquals(new Pressure(0, 0), Pressure.of(List.of(DOT, DOT, BallResult.runOut(1, BATTER, false))));
    }

    @Test
    void aDroppedCatchIsADotBall() {
        BallResult dropped = BallResult.missedChance(BATTER, new MissedChance(WicketType.CAUGHT, FIELDER));
        assertEquals(new Pressure(2, 2), Pressure.of(List.of(DOT, dropped)));
    }

    @Test
    void pressureCantBeNegative() {
        assertThrows(IllegalArgumentException.class, () -> new Pressure(-1, 0));
        assertThrows(IllegalArgumentException.class, () -> new Pressure(0, -1));
    }

    private static Over over(BallResult... balls) {
        return new Over(FIELDER, ImmutableList.copyOf(balls), BATTER, BATTER);
    }

    @Test
    void theLastRunAndTheLastWicketMayBeOversBack() {
        BallResult bowled = new BallResult(0, true, BATTER, WicketType.BOWLED);
        // A wicket, then a run two balls later, then two maidens either side of an over nobody bowled a ball of
        List<Over> overs = List.of(over(SINGLE, SINGLE, SINGLE), over(DOT, bowled, DOT, SINGLE, DOT, DOT),
                over(DOT, DOT, DOT, DOT, DOT, DOT), over(), over(DOT, DOT, DOT, DOT, DOT, DOT));

        assertEquals(new Pressure(14, 16), Pressure.afterOvers(overs));
        // Nothing before the wicket and the run is read, so what was there makes no difference
        assertEquals(new Pressure(14, 16), Pressure.afterOvers(overs.subList(1, overs.size())));
    }

    @Test
    void readBackFromTheLastOverItIsWhatEveryBallFromTheFirstGives() {
        List<BallResult> kinds = List.of(DOT, DOT, DOT, SINGLE, new BallResult(4, false, BATTER, null),
                BallResult.extra(Extra.WIDE, 1, BATTER), BallResult.extra(Extra.NO_BALL, 1, BATTER),
                BallResult.extra(Extra.LEG_BYE, 1, BATTER), new BallResult(0, true, BATTER, WicketType.BOWLED),
                BallResult.runOut(1, BATTER, false),
                BallResult.missedChance(BATTER, new MissedChance(WicketType.CAUGHT, FIELDER)));
        Random random = new Random(5);
        List<Over> overs = new ArrayList<>();
        List<BallResult> all = new ArrayList<>();
        assertEquals(Pressure.NONE, Pressure.afterOvers(overs));

        for (int over = 0; over < 300; over++) {
            List<BallResult> balls = new ArrayList<>();
            // Some overs are all dots, so that a run of them or a partnership goes back over several
            boolean quiet = random.nextInt(3) == 0;
            for (int ball = 0; ball < 6; ball++) {
                balls.add(quiet ? DOT : kinds.get(random.nextInt(kinds.size())));
            }
            overs.add(new Over(FIELDER, ImmutableList.copyOf(balls), BATTER, BATTER));
            all.addAll(balls);

            assertEquals(Pressure.of(all), Pressure.afterOvers(overs), "after " + (over + 1) + " overs");
        }
    }

    @Test
    void aBattersNervesLastThroughTheBalls() {
        Pressure nervous = Pressure.NONE.feeling(0.1);
        assertEquals(new Pressure(1, 1, 0.1), nervous.after(DOT));
        assertEquals(new Pressure(0, 2, 0.1), nervous.after(DOT).after(SINGLE));
        assertEquals(Pressure.NONE, Pressure.NONE.feeling(0));
        assertThrows(IllegalArgumentException.class, () -> new Pressure(0, 0, -0.1));
    }
}
