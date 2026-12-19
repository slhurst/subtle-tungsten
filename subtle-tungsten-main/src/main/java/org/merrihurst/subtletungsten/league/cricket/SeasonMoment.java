package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.engine.moment.SeasonScene;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.Objects;

/**
 * Something the user's club did in the season just ended that the hub celebrates
 * ({@code docs/3d-moments.md}, "Season moments").
 *
 * @param season     the season it was done in
 * @param division   the division won, or for a promotion the one the club goes up to; {@code null} for the cup
 * @param promotedTo for a title, the division the club goes up to as well, or {@code null} if it stays where it is
 */
public record SeasonMoment(SeasonScene.Kind kind, int season, int clubId, Division division, Division promotedTo) {

    public SeasonMoment {
        Objects.requireNonNull(kind, "kind");
        if (kind != SeasonScene.Kind.CUP) {
            Objects.requireNonNull(division, "division");
        }
    }

    /**
     * @return what it is in a line, e.g. {@code Champions of Division One, 1987}
     */
    public String title() {
        return switch (kind) {
            case LEAGUE -> "Champions of " + division.inSentence() + ", " + season;
            case CUP -> "Challenge Cup winners, " + season;
            case PROMOTION -> "Promoted to " + division.inSentence() + ", " + season;
        };
    }

    /**
     * @return what the script's variety comes from: the season, the club and the kind, so each looks the same however
     * often it's watched, and a title and a cup in one season don't look alike
     */
    public int seed() {
        return (season * 1_009 + clubId) * 31 + kind.ordinal();
    }
}
