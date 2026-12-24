package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import static org.junit.jupiter.api.Assertions.*;

class WindOddsTest {

    private static final Player BOWLER = Players.named("Bowler").batting(10).bowling(70).build();
    private static final Player BATTER = Players.named("Batter").batting(70).bowling(5).build();
    private static final GroundEffect TOWARDS_B = new GroundEffect(Boundary.REFERENCE, End.B);
    /** Bowled towards B, a right-hander's leg side is towards bearing 90. */
    private static final Wind TO_LEG = new Wind(16, 90);

    private static Delivery in(Wind wind) {
        return Delivery.of(BOWLER, BATTER, MatchType.TWENTY_OVER).withGround(TOWARDS_B)
                .withWeather(Weather.NEUTRAL.withWind(wind));
    }

    @Test
    void aHitWithTheWindCarriesAndOneIntoItIsHeldUp() {
        double with = WindOdds.carryM(TO_LEG, TOWARDS_B, -90, BattingHand.RIGHT);
        assertEquals(16 * WindOdds.CARRY_M_PER_MPH, with, 1e-9);
        assertEquals(-with, WindOdds.carryM(TO_LEG, TOWARDS_B, 90, BattingHand.RIGHT), 1e-9);
        assertEquals(-with, WindOdds.carryM(TO_LEG, TOWARDS_B, -90, BattingHand.LEFT), 1e-9);
        assertEquals(0, WindOdds.carryM(Wind.CALM, TOWARDS_B, -90, BattingHand.RIGHT));
        assertEquals(WindOdds.MOST_CARRY_M,
                WindOdds.carryM(new Wind(50, 90), TOWARDS_B, -90, BattingHand.RIGHT));
    }

    @Test
    void downwindThereAreMoreSixesAndFewerCatchesOnTheRope() {
        GroundOdds with = GroundOdds.of(in(TO_LEG).withTowards(Zone.SQUARE_LEG));
        GroundOdds into = GroundOdds.of(in(TO_LEG).withTowards(Zone.POINT));
        assertTrue(with.sixFactor() * with.boundaryFactor() > 1.15 && with.deepCatchFactor() < 0.9, with.toString());
        assertTrue(into.sixFactor() * into.boundaryFactor() < 0.85 && into.deepCatchFactor() > 1.1, into.toString());
    }

    @Test
    void aCalmIsTheGroundsOwnOdds() {
        for (Zone zone : Zone.values()) {
            assertEquals(GroundOdds.NEUTRAL, GroundOdds.of(in(Wind.CALM).withTowards(zone)));
            assertEquals(1, WindOdds.deepCatchFactor(Wind.CALM, TOWARDS_B, zone, BattingHand.RIGHT));
        }
        assertEquals(1, WindOdds.dropped(Wind.CALM));
    }

    @Test
    void overEveryWindAnUnaimedBallComesOutAsInACalm() {
        double sixes = 0;
        double catches = 0;
        for (int towards = 0; towards < 360; towards += 10) {
            GroundOdds odds = GroundOdds.of(in(new Wind(15, towards)));
            sixes += odds.sixFactor() * odds.boundaryFactor() / 36;
            catches += odds.deepCatchFactor() / 36;
        }
        assertEquals(1, sixes, 1e-9);
        assertEquals(1, catches, 1e-9);
    }

    @Test
    void anAttackingBatterAimsDownwindAndADefendingOneDoesNot() {
        int[] weights = ShotZones.shots(null, BattingHand.RIGHT, 80);
        int[] attacking = WindOdds.aimed(weights, in(TO_LEG).withAggression(BattingAggression.ATTACK));
        double calm = (double) weights[Zone.SQUARE_LEG.ordinal()] / weights[Zone.POINT.ordinal()];
        assertTrue((double) attacking[Zone.SQUARE_LEG.ordinal()] / attacking[Zone.POINT.ordinal()] > 1.3 * calm);
        assertSame(weights, WindOdds.aimed(weights, in(TO_LEG).withAggression(BattingAggression.DEFEND)));
        assertSame(weights, WindOdds.aimed(weights, in(Wind.CALM).withAggression(BattingAggression.ATTACK)));
        for (MatchType type : MatchType.values()) {
            int[] usual = WindOdds.aimed(weights, Delivery.of(BOWLER, BATTER, type).withGround(TOWARDS_B)
                    .withWeather(Weather.NEUTRAL.withWind(TO_LEG)));
            assertEquals(type.isMultiDay(), usual == weights, type.toString());
        }
    }

    @Test
    void onlyAStrongWindMakesHighCatchesHarder() {
        assertEquals(1, WindOdds.dropped(new Wind(WindOdds.SWIRLING_MPH, 0)));
        assertTrue(WindOdds.dropped(new Wind(25, 0)) > 1.2);
    }
}
