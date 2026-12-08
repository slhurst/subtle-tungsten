package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.api.dto.toclient.PitchMap;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.ball.PitchCondition;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import java.util.ArrayList;
import java.util.List;

/**
 * Works out the {@link PitchMap} for the latest innings of a match. It reads the mutable {@link Innings}, so call it
 * while holding the innings' lock.
 */
final class PitchMaps {

    private PitchMaps() {
    }

    static PitchMap of(Match match) {
        List<PitchMap.Mark> marks = new ArrayList<>();
        // Only what anyone can see, so that the user is told no more than the computer's captain
        MatchStage stage = MatchStage.of(match);
        List<PitchFeature> known = new ArrayList<>(stage.pitch().features());
        known.addAll(stage.patches());
        for (PitchFeature feature : known) {
            PitchMap.Kind kind = switch (feature) {
                case PitchFeature.Crack _ -> PitchMap.Kind.CRACK;
                case PitchFeature.LowPatch _ -> PitchMap.Kind.LOW_PATCH;
                case PitchFeature.HighSpot _ -> PitchMap.Kind.HIGH_SPOT;
            };
            // Cracks are closed at first, and show once the conditions panel says they've opened
            if (kind != PitchMap.Kind.CRACK || match.progress() >= PitchCondition.CRACKS_SHOW) {
                PitchArea area = feature.area();
                // Features are either there to see or not, so always stand out fully
                marks.add(new PitchMap.Mark(kind, feature.end(), area.centre().fromStumpsM(), area.centre().lineCm(),
                        area.lengthM(), area.widthCm(), 1));
            }
        }
        for (Footmarks.Rough rough : stage.footmarks().patches()) {
            if (rough.depth() >= Footmarks.Rough.VISIBLE_DEPTH) {
                marks.add(new PitchMap.Mark(PitchMap.Kind.ROUGH, rough.end(), rough.centre().fromStumpsM(),
                        rough.centre().lineCm(), 2 * Footmarks.Rough.HALF_LENGTH_M,
                        2 * Footmarks.Rough.HALF_WIDTH_CM, rough.depth()));
            }
        }
        Innings innings = match.getLatestInnings();
        int overs = innings.getOvers().size();
        int latest = innings.getPartOver() != null || overs == 0 ? overs : overs - 1;
        return new PitchMap(End.of(latest).opposite(), List.copyOf(marks));
    }
}
