package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.RollerEffect;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The pitch as balls are landed on it: its type and features, the rough bowled into it, and how far it has worn. It's a
 * snapshot, good for the over being bowled: the rough that over adds is at the bowler's own end, not the one its balls
 * land at.
 *
 * @param learnt   the low patches and high spots bowlers have found out about, so can aim at
 * @param progress how far through the match it is, from 0 to 1
 * @param days     as for {@link PitchSurface#at(End, PitchSpot, double, int)}
 * @param rolled   what the rollers used on it are doing to it
 */
public record PitchInPlay(PitchSurface surface, Footmarks footmarks, double progress, int days,
                          List<PitchFeature> learnt, RollerEffect rolled) {

    /** How far through a match its cracks have opened enough for a bowler to aim at them. */
    static final double CRACKS_OPEN = 0.25;

    public PitchInPlay {
        Objects.requireNonNull(surface, "surface");
        Objects.requireNonNull(footmarks, "footmarks");
        learnt = List.copyOf(learnt);
        Objects.requireNonNull(rolled, "rolled");
    }

    /**
     * A pitch no roller has been used on.
     */
    public PitchInPlay(PitchSurface surface, Footmarks footmarks, double progress, int days,
                       List<PitchFeature> learnt) {
        this(surface, footmarks, progress, days, learnt, RollerEffect.NONE);
    }

    /**
     * Reads the latest innings, so call it while holding that innings' lock.
     */
    public static PitchInPlay of(Match match) {
        return new PitchInPlay(match.surface(), match.footmarks(), match.progress(), match.pitchDays(),
                match.learntPatches(), match.rolled());
    }

    /**
     * As {@link #of(Match)}, for a caller that has the match's stage already, so that the rough and the patches aren't
     * worked out from every ball of the match a second time.
     *
     * @param stage the stage of this match as it stands
     */
    public static PitchInPlay of(Match match, MatchStage stage) {
        return new PitchInPlay(match.surface(), stage.footmarks(), match.progress(), match.pitchDays(),
                stage.patches(), match.rolled());
    }

    /**
     * @return this pitch as a home side's bowlers know it: they've played on their own ground's pitches, so know
     * where its low patches and high spots are from the start, where visitors only find them out as balls land on them
     */
    public PitchInPlay knowingEveryPatch() {
        return new PitchInPlay(surface, footmarks, progress, days, surface.features().stream()
                .filter(feature -> !(feature instanceof PitchFeature.Crack))
                .toList(), rolled);
    }

    /**
     * @return how the pitch as a whole is playing, which is the match's own {@link Match#pitch()} when this was made
     * {@linkplain #of(Match) of it}, with its stage or without: asked here by a simulator, it saves working out the match's progress and its
     * rollers a second time for every over
     */
    public PitchAttributes overall() {
        return rolled.apply(surface.type().at(progress, days));
    }

    /**
     * @param end the end the spot is at, which is the one the ball is bowled towards
     * @return how the pitch plays there, with any features and rough, as the roller has left them
     */
    public PitchAttributes at(End end, PitchSpot spot) {
        return rolled.apply(footmarks.apply(surface.at(end, spot, progress, days), end, spot, progress));
    }

    /**
     * @return which way a patch at this spot, found out about or not, tends to make the ball bounce, or
     * {@link Bounce#TRUE} where there's none
     */
    Bounce bounceBiasAt(End end, PitchSpot spot) {
        for (PitchFeature feature : surface.featuresAt(end, spot)) {
            Bounce bias = feature.bounceBias();
            if (bias != Bounce.TRUE) {
                return bias;
            }
        }
        return Bounce.TRUE;
    }

    /**
     * @return where the patches a bowler has found out about at this end are
     */
    List<PitchArea> patchesAt(End end) {
        // Not streams, here or below, as a simulated match asks all three before every over
        List<PitchArea> areas = new ArrayList<>();
        for (PitchFeature feature : learnt) {
            if (feature.end() == end) {
                areas.add(feature.area());
            }
        }
        return List.copyOf(areas);
    }

    List<Footmarks.Rough> roughAt(End end) {
        List<Footmarks.Rough> rough = new ArrayList<>();
        for (Footmarks.Rough patch : footmarks.patches()) {
            if (patch.end() == end) {
                rough.add(patch);
            }
        }
        return List.copyOf(rough);
    }

    /**
     * @return where the cracks a bowler can see at this end are. Low and high patches can't be seen,
     * so are only had from {@link #patchesAt}
     */
    List<PitchArea> cracksAt(End end) {
        if (progress < CRACKS_OPEN) {
            return List.of();
        }
        List<PitchArea> cracks = new ArrayList<>();
        for (PitchFeature feature : surface.features()) {
            if (feature instanceof PitchFeature.Crack && feature.end() == end) {
                cracks.add(feature.area());
            }
        }
        return List.copyOf(cracks);
    }
}
