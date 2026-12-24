package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.engine.mind.RecentBalls;
import org.merrihurst.subtletungsten.model.MatchType;

import java.util.Objects;

/**
 * What decides whether a bowler bowls something other than their stock ball, beyond the rest of the situation (see
 * {@link VariationChooser}).
 *
 * @param tempo  how the format is played, as variations are worth more to a batter who has to hit out
 * @param recent what the bowler has bowled lately, which their mind remembers
 * @param whim   how much the bowler feels like mixing it up, from 0, when they'd bowl any variation they ever do, to 1,
 *               when they bowl none. {@link Variations} draws it, so that the choice itself draws nothing
 */
public record Variety(MatchType.Tempo tempo, RecentBalls recent, double whim) {

    /** A bowler who sticks to their stock ball. */
    public static final Variety NONE = new Variety(MatchType.Tempo.LONG, RecentBalls.NONE, 1);

    public Variety {
        Objects.requireNonNull(tempo, "tempo");
        Objects.requireNonNull(recent, "recent");
        if (!(whim >= 0 && whim <= 1)) {
            throw new IllegalArgumentException("A whim must be from 0 to 1: " + whim);
        }
    }

    public Variety withRecent(RecentBalls recent) {
        return new Variety(tempo, recent, whim);
    }
}
