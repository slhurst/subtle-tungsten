package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PressureTest {

    private static final Player BATTER = new Player("Batter", new BattingAttributes(50), new BowlingAttributes(50));
    private static final Player FIELDER = new Player("Fielder", new BattingAttributes(50), new BowlingAttributes(50));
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
}
