package org.merrihurst.subtletungsten.engine.mind;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.BowlingSituation;
import org.merrihurst.subtletungsten.engine.TargetChooser;
import org.merrihurst.subtletungsten.engine.ball.BatterState;
import org.merrihurst.subtletungsten.engine.ball.Pressure;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.merrihurst.subtletungsten.model.players.BattingAggression.ATTACK;
import static org.merrihurst.subtletungsten.model.players.BattingAggression.NEUTRAL;

class PlayerMindTest {

    private final Player batter = player("Batter");
    private final Player partner = player("Partner");

    private static Player player(String name) {
        return new Player(name, new BattingAttributes(50), new BowlingAttributes(50), false);
    }

    @Test
    void startsHavingSeenNothing() {
        PlayerMind mind = new PlayerMind(batter, NEUTRAL, 0);

        assertSame(batter, mind.player());
        assertEquals(BatterState.NEW, mind.batterState());
        assertEquals(Pressure.NONE, mind.pressure());
    }

    @Test
    void battersDoAsTheCaptainSays() {
        assertEquals(ATTACK, new PlayerMind(batter, ATTACK, 0).intent());
    }

    @Test
    void fatigueIsWhatItWasGiven() {
        assertEquals(2.5, new PlayerMind(batter, NEUTRAL, 2.5).fatigue());
    }

    @Test
    void bowlersPlanByTheRulebook() {
        BowlingSituation situation = BowlingSituation.of(batter, partner);

        assertEquals(TargetChooser.choose(situation), new PlayerMind(batter, NEUTRAL, 0).plan(situation));
    }

    @Test
    void cannotPlanAnotherBowlersBall() {
        PlayerMind mind = new PlayerMind(partner, NEUTRAL, 0);

        assertThrows(IllegalArgumentException.class, () -> mind.plan(BowlingSituation.of(batter, partner)));
    }

    @Test
    void fatigueCannotBeNegative() {
        assertThrows(IllegalArgumentException.class, () -> new PlayerMind(batter, NEUTRAL, -1));
    }

    @Test
    void batterCountsOnlyTheBallsTheyFace() {
        PlayerMind mind = new PlayerMind(batter, NEUTRAL, 0);
        BallResult four = new BallResult(4, false, batter, null);
        BallResult single = new BallResult(1, false, partner, null);

        mind.observe(four);
        mind.observe(single);

        assertEquals(BatterState.NEW.after(four), mind.batterState());
    }

    @Test
    void everyoneFeelsThePressure() {
        PlayerMind mind = new PlayerMind(batter, NEUTRAL, 0);
        BallResult dot = new BallResult(0, false, partner, null);
        BallResult out = new BallResult(0, true, partner, WicketType.BOWLED);

        mind.observe(dot);
        mind.observe(out);

        assertEquals(Pressure.NONE.after(dot).after(out), mind.pressure());
    }

    @Test
    void breakUnsettlesASetBatter() {
        PlayerMind mind = new PlayerMind(batter, NEUTRAL, 0);
        mind.observe(new BallResult(2, false, batter, null));
        mind.observe(new BallResult(0, false, batter, null));

        mind.observeBreak();

        assertEquals(new BatterState(2, 0, 2), mind.batterState());
    }
}
