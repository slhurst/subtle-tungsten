package org.merrihurst.subtletungsten.league.world;

import org.merrihurst.subtletungsten.model.league.Ground;

import java.util.random.RandomGenerator;

/**
 * How a sport's generated grounds play: the world draws an amateur club's ground (its name and its bank of grass) and
 * asks the sport for the rest. Cricket's draws the pitch's leaning and the rope; a sport whose amateur clubs play on
 * nothing the career keeps draws nothing ({@link #NONE}).
 */
public interface GroundGenerator {

    /** A sport whose grounds the career keeps nothing of. */
    GroundGenerator NONE = _ -> Ground.Playing.NONE;

    /**
     * @param random the world's generator, which the draw goes on from, so that the world is drawn as before
     */
    Ground.Playing amateur(RandomGenerator random);
}
