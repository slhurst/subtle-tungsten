package org.merrihurst.subtletungsten.model.pitch;

import org.merrihurst.subtletungsten.model.PitchAttributes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * The pitch a match is played on, chosen when the match is made.
 *
 * @param type     the sort of pitch, which says how it plays as a whole
 * @param features the places that play differently, at either end
 */
public record PitchSurface(PitchType type, List<PitchFeature> features) {

    /**
     * The pitch of a match from before pitches differed: balanced, and the same everywhere.
     */
    public static final PitchSurface NEUTRAL = new PitchSurface(PitchType.BALANCED, List.of());

    public PitchSurface {
        Objects.requireNonNull(type, "type");
        features = List.copyOf(Objects.requireNonNull(features, "features"));
    }

    /**
     * @return this pitch with only what can be seen by looking at it: its cracks. Low patches and high spots show only
     * in what the ball does there
     */
    public PitchSurface visible() {
        // Not a stream, as a simulated match asks this of its pitch before every over
        List<PitchFeature> cracks = new ArrayList<>();
        for (PitchFeature feature : features) {
            if (feature instanceof PitchFeature.Crack) {
                cracks.add(feature);
            }
        }
        // A pitch with nothing hidden is already what can be seen of it
        return cracks.size() == features.size() ? this : new PitchSurface(type, cracks);
    }

    /**
     * @return the features under a spot at this end
     */
    public List<PitchFeature> featuresAt(End end, PitchSpot spot) {
        // Not a stream, as this is asked more than once a ball, and most spots have no feature under them
        List<PitchFeature> under = null;
        for (int i = 0; i < features.size(); i++) {
            PitchFeature feature = features.get(i);
            if (feature.end() == end && feature.area().contains(spot)) {
                if (under == null) {
                    under = new ArrayList<>();
                }
                under.add(feature);
            }
        }
        return under == null ? List.of() : Collections.unmodifiableList(under);
    }

    /**
     * {@link #at(End, PitchSpot, double, int)} for a match played in a single day.
     */
    public PitchAttributes at(End end, PitchSpot spot, double progress) {
        return at(end, spot, progress, 1);
    }

    /**
     * How the pitch plays at a spot: as the pitch as a whole does, changed by every feature there.
     *
     * @param end      the end the spot is at, which is the one the ball is bowled towards
     * @param progress how far through the match it is, from 0 to 1
     * @param days     how many days the match is scheduled for, as for {@link PitchAttributes#at(double, int)}
     */
    public PitchAttributes at(End end, PitchSpot spot, double progress, int days) {
        PitchAttributes surface = type.at(progress, days);
        for (PitchFeature feature : featuresAt(end, spot)) {
            surface = feature.affect(surface, progress);
        }
        return surface;
    }
}
