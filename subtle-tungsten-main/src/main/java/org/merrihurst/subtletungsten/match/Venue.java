package org.merrihurst.subtletungsten.match;

import org.merrihurst.career.model.Ground;
import org.merrihurst.subtletungsten.engine.PitchPreparation;
import org.merrihurst.subtletungsten.model.ground.CricketGround;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.Objects;
import java.util.OptionalLong;
import java.util.random.RandomGenerator;

/**
 * Where a match outside a career is played: {@link #NEUTRAL}, as every such match was before, or one of the clubs'
 * grounds, which belongs to neither side, as neither national team plays there.
 *
 * @param ground  the ground as the match keeps it
 * @param leaning the sort of pitch the ground tends to produce, or {@code null} at the neutral ground, whose pitch is
 *                drawn as every match's was before grounds were kept
 * @param dayNight whether a multi-day match there is a day-night one. A ground without floodlights of its own has them
 *                 brought in for it
 */
public record Venue(MatchGround ground, PitchType leaning, boolean dayNight) {

    /**
     * A ground where a match is played by day, or as its format always is.
     */
    public Venue(MatchGround ground, PitchType leaning) {
        this(ground, leaning, false);
    }

    /** The neutral ground, where a pitch is drawn exactly as it was before grounds could be chosen. */
    public static final Venue NEUTRAL = new Venue(MatchGround.NEUTRAL, null);

    public Venue {
        Objects.requireNonNull(ground, "ground");
        if (ground.homeTeamId().isPresent()) {
            throw new IllegalArgumentException("A match outside a career is at nobody's home ground");
        }
    }

    /**
     * @return a club's ground, at which neither side is at home
     */
    public static Venue of(Ground ground) {
        CricketGround playing = CricketGround.of(ground);
        return new Venue(new MatchGround(ground.name(), playing.boundary(), OptionalLong.empty()),
                playing.pitchLeaning());
    }

    /**
     * @return the same ground with the rope brought in for a women's match, and the same pitch
     */
    public Venue forWomen() {
        return new Venue(ground.forWomen(), leaning, dayNight);
    }

    /**
     * @return the same ground, for a day-night match
     */
    public Venue underLights() {
        return new Venue(ground, leaning, true);
    }

    /**
     * Prepares the pitch. Like {@link PitchPreparation}, it must never be given the generator that decides each ball.
     *
     * @return the pitch, which at the neutral ground is drawn just as {@link PitchPreparation#draw(RandomGenerator)}
     * draws it
     */
    public PitchSurface prepare(RandomGenerator random) {
        return leaning == null ? PitchPreparation.draw(random) : PitchPreparation.draw(leaning, random);
    }
}
