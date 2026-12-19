package org.merrihurst.subtletungsten.match;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.PitchPreparation;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.ground.CricketGround;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.List;
import java.util.OptionalLong;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.*;

class VenueTest {

    @Test
    void theNeutralGroundDrawsItsPitchAsBefore() {
        for (long seed = 0; seed < 50; seed++) {
            assertEquals(PitchPreparation.draw(new SplittableRandom(seed)),
                    Venue.NEUTRAL.prepare(new SplittableRandom(seed)));
        }
    }

    @Test
    void aClubsGroundDrawsItsPitchFromItsLeaning() {
        Venue venue = Venue.of(new Ground(4, "Fenside", List.of(), false, 2, 1, new CricketGround(PitchType.ROAD, 66)));
        for (long seed = 0; seed < 50; seed++) {
            assertEquals(PitchPreparation.draw(PitchType.ROAD, new SplittableRandom(seed)),
                    venue.prepare(new SplittableRandom(seed)));
        }
    }

    @Test
    void aClubsGroundIsNeitherSidesHome() {
        Venue venue = Venue.of(new Ground(4, "Fenside", List.of(), false, 2, 1, new CricketGround(PitchType.ROAD, 66)));
        assertEquals(new MatchGround("Fenside", Boundary.round(66), OptionalLong.empty()), venue.ground());
        assertEquals(PitchType.ROAD, venue.leaning());
        assertThrows(IllegalArgumentException.class,
                () -> new Venue(new MatchGround("Fenside", Boundary.round(66), OptionalLong.of(4)), PitchType.ROAD));
    }
}
