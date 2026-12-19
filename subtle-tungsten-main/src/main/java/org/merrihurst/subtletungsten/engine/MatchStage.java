package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.HeadToHead;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchWear;

import java.util.List;
import java.util.Objects;

/**
 * What the computer's captain can see of where a match has got to, from which it judges the conditions. It's
 * deliberately not how the pitch is playing. The format, the weather, the sort of pitch, its cracks and the rough are
 * there for anyone to see, and some of its patches are given away by what the ball has done on them.
 *
 * @param progress     how far through its scheduled time the match is, from 0 at the start to 1 at the end
 * @param firstSession whether the next over is in the first session of a day, when there's moisture in the pitch
 * @param workload     how much the fielding side's bowlers have bowled, so how tired they are
 * @param matchType    the format, which decides how old the ball is and what counts as pressure
 * @param weather      the weather for the next over
 * @param pitch        the pitch as it looks: its type, and only the features that can be seen (see
 *                     {@link PitchSurface#visible()})
 * @param footmarks    the rough bowlers have scuffed into it
 * @param patches      the low patches and high spots found out about so far (see {@link Match#learntPatches()})
 * @param inMatch      whether the innings is part of a match, rather than played on its own as the batch simulator
 *                     plays one to check the odds, where only the bowlers and the conditions count
 * @param boundary     where the ground's rope is, which anyone can see, so a captain can put fielders where it's short
 * @param category     whose game it is, which says how quick a bowler is for it
 */
public record MatchStage(double progress, boolean firstSession, Workload workload, MatchType matchType,
                         Weather weather, PitchSurface pitch, Footmarks footmarks, List<PitchFeature> patches,
                         boolean inMatch, Boundary boundary, Category category, HeadToHead history) {

    /**
     * The stage to assume when an innings isn't part of a match: halfway, and not in any particular session, so it
     * favours neither seam nor spin, with every bowler fresh at the start of the innings and no breaks, in neutral
     * weather on a neutral pitch. It's taken to be a Test unless told otherwise.
     */
    public static final MatchStage NO_MATCH = new MatchStage(0.5, false, Workload.NONE, MatchType.TEST, Weather.NEUTRAL,
            PitchSurface.NEUTRAL, Footmarks.NONE, List.of(), false, Boundary.REFERENCE,
            Category.MEN, HeadToHead.NONE);

    public MatchStage {
        Objects.requireNonNull(history, "history");
        Objects.requireNonNull(workload, "workload");
        Objects.requireNonNull(matchType, "matchType");
        Objects.requireNonNull(weather, "weather");
        pitch = Objects.requireNonNull(pitch, "pitch").visible();
        Objects.requireNonNull(footmarks, "footmarks");
        patches = List.copyOf(patches);
        Objects.requireNonNull(boundary, "boundary");
        Objects.requireNonNull(category, "category");
    }

    /**
     * A stage of a men's match.
     */
    public MatchStage(double progress, boolean firstSession, Workload workload, MatchType matchType, Weather weather,
                      PitchSurface pitch, Footmarks footmarks, List<PitchFeature> patches, boolean inMatch,
                      Boundary boundary) {
        this(progress, firstSession, workload, matchType, weather, pitch, footmarks, patches, inMatch, boundary,
                Category.MEN, HeadToHead.NONE);
    }

    /**
     * A stage without its ground, at the reference ground's round rope.
     */
    public MatchStage(double progress, boolean firstSession, Workload workload, MatchType matchType, Weather weather,
                      PitchSurface pitch, Footmarks footmarks, List<PitchFeature> patches, boolean inMatch) {
        this(progress, firstSession, workload, matchType, weather, pitch, footmarks, patches, inMatch,
                Boundary.REFERENCE);
    }

    /**
     * A stage of a Test in neutral weather on a neutral pitch.
     */
    public MatchStage(double progress, boolean firstSession, Workload workload) {
        this(progress, firstSession, workload, MatchType.TEST, Weather.NEUTRAL, PitchSurface.NEUTRAL,
                Footmarks.NONE, List.of(), true, Boundary.REFERENCE);
    }

    /**
     * A stage whose bowlers start the innings fresh, with no breaks.
     */
    public MatchStage(double progress, boolean firstSession) {
        this(progress, firstSession, Workload.NONE);
    }

    public static MatchStage of(Match match) {
        return of(match, Workload.of(match));
    }

    /**
     * As {@link #of(Match)}, for a caller that has the workload already, so that it isn't worked out from every over of
     * the match a second time.
     */
    public static MatchStage of(Match match, Workload workload) {
        return new MatchStage(match.progress(), match.isFirstSessionOfDay(), workload, match.type(),
                match.weatherNow(), match.surface(), match.footmarks(), match.learntPatches(), true,
                match.ground().boundary(), match.category(), match.fitness().history());
    }

    /**
     * As {@link #of(Match, Workload)}, for a caller playing a whole match, whose tracker has followed the pitch's wear
     * so far, so that it isn't worked out from every ball of the match before each over.
     *
     * @param wear the tracker of this match's wear, made for its surface
     */
    public static MatchStage of(Match match, Workload workload, PitchWear.Tracker wear) {
        return new MatchStage(match.progress(), match.isFirstSessionOfDay(), workload, match.type(),
                match.weatherNow(), match.surface(), wear.footmarks(match.inningses()),
                wear.learntPatches(match.inningses()), true, match.ground().boundary(), match.category(),
                match.fitness().history());
    }

    /**
     * @return this stage, with this history between the players
     */
    public MatchStage withHistory(HeadToHead history) {
        return new MatchStage(progress, firstSession, workload, matchType, weather, pitch, footmarks, patches,
                inMatch, boundary, category, history);
    }

    /**
     * @return this stage, with the bowlers' workload replaced
     */
    public MatchStage withWorkload(Workload workload) {
        return new MatchStage(progress, firstSession, workload, matchType, weather, pitch, footmarks, patches,
                inMatch, boundary, category, history);
    }

    /**
     * @return this stage, in a match of the given format
     */
    public MatchStage withMatchType(MatchType matchType) {
        return new MatchStage(progress, firstSession, workload, matchType, weather, pitch, footmarks, patches,
                inMatch, boundary, category, history);
    }

    /**
     * @return this stage, with the weather replaced
     */
    public MatchStage withWeather(Weather weather) {
        return new MatchStage(progress, firstSession, workload, matchType, weather, pitch, footmarks, patches,
                inMatch, boundary, category, history);
    }

    /**
     * @return this stage, on the given pitch, of which only what can be seen is kept
     */
    public MatchStage withPitch(PitchSurface pitch) {
        return new MatchStage(progress, firstSession, workload, matchType, weather, pitch, footmarks, patches,
                inMatch, boundary, category, history);
    }

    /**
     * @return this stage, with this rough on the pitch
     */
    public MatchStage withFootmarks(Footmarks footmarks) {
        return new MatchStage(progress, firstSession, workload, matchType, weather, pitch, footmarks, patches,
                inMatch, boundary, category, history);
    }

    /**
     * @return this stage, with these patches found out about
     */
    public MatchStage withPatches(List<PitchFeature> patches) {
        return new MatchStage(progress, firstSession, workload, matchType, weather, pitch, footmarks, patches,
                inMatch, boundary, category, history);
    }

    /**
     * @return this stage, at a ground whose rope is there
     */
    public MatchStage withBoundary(Boundary boundary) {
        return new MatchStage(progress, firstSession, workload, matchType, weather, pitch, footmarks, patches,
                inMatch, boundary, category, history);
    }

    /**
     * @return this stage, in a match of the given category
     */
    public MatchStage withCategory(Category category) {
        return new MatchStage(progress, firstSession, workload, matchType, weather, pitch, footmarks, patches,
                inMatch, boundary, category, history);
    }
}
