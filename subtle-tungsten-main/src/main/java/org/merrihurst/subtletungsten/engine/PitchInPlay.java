package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;

import java.util.List;
import java.util.Objects;

/**
 * The pitch as balls are landed on it: its type and features, the rough bowled into it, and how far it has worn. It's a
 * snapshot, good for the over being bowled: the rough that over adds is at the bowler's own end, not the one its balls
 * land at.
 *
 * @param progress how far through the match it is, from 0 to 1
 * @param days     as for {@link PitchSurface#at(End, PitchSpot, double, int)}
 */
public record PitchInPlay(PitchSurface surface, Footmarks footmarks, double progress, int days) {

    /** How far through a match its cracks have opened enough for a bowler to aim at them. */
    static final double CRACKS_OPEN = 0.25;

    public PitchInPlay {
        Objects.requireNonNull(surface, "surface");
        Objects.requireNonNull(footmarks, "footmarks");
    }

    /**
     * Reads the latest innings, so call it while holding that innings' lock.
     */
    public static PitchInPlay of(Match match) {
        return new PitchInPlay(match.surface(), match.footmarks(), match.progress(), match.pitchDays());
    }

    /**
     * @param end the end the spot is at, which is the one the ball is bowled towards
     * @return how the pitch plays there, with any features and rough
     */
    public PitchAttributes at(End end, PitchSpot spot) {
        return footmarks.apply(surface.at(end, spot, progress, days), end, spot, progress);
    }

    List<Footmarks.Rough> roughAt(End end) {
        return footmarks.patches().stream().filter(r -> r.end() == end).toList();
    }

    /**
     * @return where the cracks a bowler can see at this end are. Low and high patches can't be seen
     */
    List<PitchArea> cracksAt(End end) {
        if (progress < CRACKS_OPEN) {
            return List.of();
        }
        return surface.features().stream()
                .filter(f -> f instanceof PitchFeature.Crack && f.end() == end)
                .map(PitchFeature::area)
                .toList();
    }
}
