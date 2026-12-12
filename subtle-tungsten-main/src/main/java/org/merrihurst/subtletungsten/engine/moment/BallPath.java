package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Keyframe;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.TreeSet;

/**
 * The ball's whole path: its legs, each starting where and when the one before ended.
 */
record BallPath(List<Leg> legs) {

    /** The page joins keyframes with straight lines, so they're this close for the path to look like a curve. */
    static final int SAMPLE_MS = 40;

    BallPath {
        legs = List.copyOf(legs);
        if (legs.isEmpty()) {
            throw new IllegalArgumentException("A path needs a leg");
        }
        for (int i = 1; i < legs.size(); i++) {
            if (legs.get(i).fromMs() != legs.get(i - 1).toMs()) {
                throw new IllegalArgumentException("Legs must follow on from each other: " + legs);
            }
        }
    }

    int fromMs() {
        return legs.getFirst().fromMs();
    }

    int toMs() {
        return legs.getLast().toMs();
    }

    /**
     * @return where the ball is at that time: before its release where it's released, and after its last leg where
     * that ended
     */
    Vec at(int ms) {
        for (Leg leg : legs) {
            if (ms <= leg.toMs()) {
                return leg.at(ms);
            }
        }
        return legs.getLast().at(ms);
    }

    /**
     * @param also times that must have a keyframe of their own, which those outside the path don't get
     * @return the path sampled closely, with a keyframe exactly where each leg ends and at each of those times
     */
    List<Keyframe> keyframes(Collection<Integer> also) {
        TreeSet<Integer> times = new TreeSet<>();
        for (int ms = fromMs(); ms < toMs(); ms += SAMPLE_MS) {
            times.add(ms);
        }
        legs.forEach(leg -> times.add(leg.toMs()));
        also.stream().filter(ms -> ms >= fromMs() && ms <= toMs()).forEach(times::add);
        List<Keyframe> keyframes = new ArrayList<>(times.size());
        for (int ms : times) {
            Vec place = at(ms);
            keyframes.add(Keyframe.at(ms, place.x(), place.y(), place.z()));
        }
        return keyframes;
    }
}
