package org.merrihurst.subtletungsten.model.ground;

import java.util.Objects;
import java.util.OptionalLong;

/**
 * Where a match is played, as the match keeps it: chosen when the match is made and saved with it, as its weather and
 * pitch are, so that it's known for as long as the match is, not only while a career can say. Nothing about the ground
 * changes how a ball is decided yet ({@code docs/grounds.md}).
 *
 * @param name       the ground's name
 * @param boundary   where its rope is
 * @param homeTeamId the team whose ground it is, if either side's: empty at a neutral ground, such as the cup final's,
 *                   and outside a career
 */
public record MatchGround(String name, Boundary boundary, OptionalLong homeTeamId) {

    /**
     * Where every match was played before grounds were kept: a round ground of the reference size that belongs to
     * neither side.
     */
    public static final MatchGround NEUTRAL = new MatchGround("Neutral ground", Boundary.REFERENCE, OptionalLong.empty());

    public MatchGround {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(boundary, "boundary");
        Objects.requireNonNull(homeTeamId, "homeTeamId");
    }

    /**
     * @return the same ground with its rope brought in for a women's match (see {@link Boundary#forWomen})
     */
    public MatchGround forWomen() {
        return new MatchGround(name, boundary.forWomen(), homeTeamId);
    }
}
