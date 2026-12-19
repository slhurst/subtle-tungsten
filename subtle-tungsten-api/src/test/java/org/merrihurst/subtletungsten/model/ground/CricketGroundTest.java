package org.merrihurst.subtletungsten.model.ground;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class CricketGroundTest {

    @Test
    void aGroundPlaysAsItsCricketSays() {
        CricketGround playing = new CricketGround(PitchType.ROAD, 66);
        Ground ground = new Ground(4, "Fenside", List.of(), false, 2, 1, playing);
        assertSame(playing, CricketGround.of(ground));
        assertEquals(66, CricketGround.of(ground).boundaryMetres());
    }

    @Test
    void aGroundThatKeepsNoCricketPlaysAsTheReference() {
        Ground factory = Ground.venue(7, "The Works", List.of());
        assertSame(CricketGround.REFERENCE, CricketGround.of(factory));
        assertEquals(PitchType.BALANCED, CricketGround.of(factory).pitchLeaning());
    }
}
