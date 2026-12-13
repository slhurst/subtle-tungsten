package org.merrihurst.subtletungsten.engine.moment;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.players.BattingHand;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OutfieldTest {

    @Test
    void aRoundRopeIsTheSameWhicheverEndItsBowledTowards() {
        Vec plain = new Outfield(70, BattingHand.RIGHT).spot(30, 80);
        Vec turned = new Outfield(Boundary.round(70), End.B, BattingHand.RIGHT).spot(30, 80);
        assertEquals(plain, turned);
    }

    @Test
    void aShotThatReachesTheRopeIsOnItWhereverItIs() {
        for (End end : End.values()) {
            Outfield outfield = new Outfield(Boundary.shaped(76, 62, 6), end, BattingHand.LEFT);
            for (int angle = -160; angle <= 160; angle += 20) {
                Vec rope = outfield.spot(angle, 100);
                assertEquals(outfield.ropeM(rope), Math.hypot(rope.x(), rope.z()), 0.05, end + " " + angle);
            }
        }
    }

    @Test
    void aSixGoesFurtherOnALongSideThanAShortOne() {
        // Bowled towards A, straight past the bowler is bearing 180, at 76 metres, and square at 62 or so
        Outfield outfield = new Outfield(Boundary.shaped(76, 62, 0), End.A, BattingHand.RIGHT);
        Vec straight = outfield.spot(0, 115);
        Vec square = outfield.spot(90, 115);
        assertTrue(Math.hypot(straight.x(), straight.z()) > Math.hypot(square.x(), square.z()) + 10);
    }
}
