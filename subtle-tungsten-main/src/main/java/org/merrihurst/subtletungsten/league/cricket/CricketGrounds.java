package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.world.Draws;
import org.merrihurst.subtletungsten.league.world.GroundGenerator;
import org.merrihurst.subtletungsten.model.ground.CricketGround;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Cricket's {@link GroundGenerator}: an amateur ground leans to any sort of pitch alike, and its rope is 55 to 65 metres
 * away all round.
 */
@Component
public final class CricketGrounds implements GroundGenerator {

    /** For tests and for callers outside Spring; it holds nothing, so either serves. */
    public static final CricketGrounds INSTANCE = new CricketGrounds();

    private static final List<PitchType> PITCHES = List.of(PitchType.values());

    @Override
    public Ground.Playing amateur(RandomGenerator random) {
        // The leaning is drawn before the rope, as the world drew them
        PitchType leaning = Draws.pick(PITCHES, random);
        return new CricketGround(leaning, Draws.between(55, 65, random));
    }
}
