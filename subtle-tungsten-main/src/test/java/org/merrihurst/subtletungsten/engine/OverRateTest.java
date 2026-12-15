package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldRestrictions;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class OverRateTest {

    private static final Player BATTER = Players.player("Batter");
    private static final Player QUICK = bowler("Quick", BowlingStyle.FAST);
    private static final Player SPINNER = bowler("Spinner", BowlingStyle.FINGER_SPIN);

    private static Player bowler(String name, BowlingStyle style) {
        return Players.named(name).batting(10).bowling(70, BowlingArm.RIGHT, style).build();
    }

    private static Over over(Player bowler, BallResult... balls) {
        return new Over(bowler, ImmutableList.copyOf(balls), BATTER, BATTER);
    }

    private static Over dots(Player bowler) {
        BallResult dot = new BallResult(0, false, BATTER, null);
        return over(bowler, dot, dot, dot, dot, dot, dot);
    }

    @Test
    void aQuickBowlersOverTakesLongerThanASpinners() {
        assertTrue(OverRate.minutes(dots(QUICK), MatchType.TWENTY_OVER)
                > OverRate.minutes(dots(SPINNER), MatchType.TWENTY_OVER));
    }

    @Test
    void aRedBallOverIsQuickerThanAWhiteBallOne() {
        assertEquals(OverRate.minutes(dots(QUICK), MatchType.TWENTY_OVER) - OverRate.RED_BALL_SAVING,
                OverRate.minutes(dots(QUICK), MatchType.FOUR_DAY), 1e-9);
    }

    @Test
    void ballsBowledAgainAndBoundariesTakeTime() {
        BallResult dot = new BallResult(0, false, BATTER, null);
        double plain = OverRate.minutes(dots(QUICK), MatchType.TEST);
        Over eventful = over(QUICK, BallResult.extra(Extra.WIDE, 5, BATTER), BallResult.extra(Extra.NO_BALL, 7, BATTER),
                new BallResult(4, false, BATTER, null), dot, dot, dot, dot, dot);
        assertEquals(plain + 2 * OverRate.EXTRA_BALL_MINUTES + 3 * OverRate.BOUNDARY_MINUTES,
                OverRate.minutes(eventful, MatchType.TEST), 1e-9);
        // A wicket's time is allowed for
        assertEquals(plain, OverRate.minutes(over(QUICK, new BallResult(0, true, BATTER, null), dot, dot, dot, dot,
                dot), MatchType.TEST), 1e-9);
    }

    @Test
    void aT20SideFallsBehindOnceItsOversHaveTakenLongerThanTheInningsShould() {
        List<Over> quick = new ArrayList<>(Collections.nCopies(19, dots(QUICK)));
        // 4.5 minutes an over: 85.5 minutes by the end of the 19th, past the 85 the innings has
        assertFalse(OverRate.behind(MatchType.TWENTY_OVER, 20, quick.subList(0, 18)));
        assertTrue(OverRate.behind(MatchType.TWENTY_OVER, 20, quick));
        // A shortened innings has its time cut in proportion
        assertTrue(OverRate.behind(MatchType.TWENTY_OVER, 10, quick.subList(0, 10)));
        assertFalse(OverRate.behind(MatchType.TWENTY_OVER, 20, Collections.nCopies(19, dots(SPINNER))));
    }

    @Test
    void onlyAT20PenalisesTheFieldForTheOverRate() {
        List<Over> slow = Collections.nCopies(49, dots(QUICK));
        assertFalse(OverRate.behind(MatchType.FIFTY_OVER, 50, slow));
        assertFalse(OverRate.behind(MatchType.TEST, 90, slow));
    }

    @Test
    void aChampionshipSideIsShortByTheOversItDidntBowlInItsTime() {
        assertEquals(0, OverRate.oversShort(List.of()));
        assertEquals(0, OverRate.oversShort(Collections.nCopies(100, dots(SPINNER))));
        // 3.95 minutes an over is 395 minutes for 100, in which 16 an hour is 105.3
        assertEquals(5, OverRate.oversShort(Collections.nCopies(100, dots(QUICK))));
    }

    @Test
    void bringingAFielderInLeavesOneFewerOutsideAndKeepsTheOtherRules() {
        for (BowlingStyle style : BowlingStyle.values()) {
            Field death = FieldPreset.STANDARD.field(InningsPhase.DEATH_OVERS, style);
            Field broughtIn = OverRate.broughtIn(death);
            assertEquals(death.count(Position::isOutsideCircle) - 1, broughtIn.count(Position::isOutsideCircle));
            assertEquals(java.util.Optional.empty(), FieldRestrictions.check(broughtIn, MatchType.TWENTY_OVER,
                    InningsPhase.DEATH_OVERS, true), style.toString());
        }
        // With short fine leg taken, long leg has nowhere behind square to come in to, so comes in in front of it
        Field fineLegTaken = Field.of(Position.FIRST_SLIP, Position.POINT, Position.COVER,
                Position.MID_OFF, Position.MID_ON, Position.MIDWICKET, Position.SQUARE_LEG, Position.SHORT_FINE_LEG,
                Position.LONG_LEG);
        assertEquals(fineLegTaken.move(Position.LONG_LEG, Position.SHORT_THIRD_MAN), OverRate.broughtIn(fineLegTaken));
        Field nobodyOut = Field.of(Position.FIRST_SLIP, Position.SECOND_SLIP, Position.GULLY, Position.POINT,
                Position.COVER, Position.MID_OFF, Position.MID_ON, Position.MIDWICKET, Position.SQUARE_LEG);
        assertSame(nobodyOut, OverRate.broughtIn(nobodyOut));
    }
}
