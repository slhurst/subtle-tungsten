package org.merrihurst.subtletungsten.league.versus;

import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.model.league.Classification;
import org.merrihurst.subtletungsten.model.league.Classification.Status;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

/**
 * How a fixture between two sides ended, as cricket names it. A result keeps only its {@link Classification}, which is
 * what a sport of any number of entrants has; this is what the two-sided case derives from it, with the fixture to say
 * which side was at home and the format to say whether an unfinished match was drawn.
 */
public enum Outcome {
    HOME_WIN,
    AWAY_WIN,
    TIE,
    /** A multi-day match that was played but not won, including one abandoned after play started. */
    DRAW,
    /** A limited-overs match with some play but too little for a result. */
    NO_RESULT,
    /** Washed out without a ball bowled. */
    ABANDONED;

    public static Outcome of(Fixture fixture, FixtureResult result) {
        return of(fixture, result.classification());
    }

    public static Outcome of(Fixture fixture, Classification classification) {
        return switch (classification.status()) {
            case FINISHED -> {
                if (classification.tied()) {
                    yield TIE;
                } else if (classification.won(fixture.homeClubId())) {
                    yield HOME_WIN;
                } else if (classification.won(fixture.awayClubId())) {
                    yield AWAY_WIN;
                }
                throw new IllegalArgumentException("Neither side of " + fixture + " won: " + classification);
            }
            case UNFINISHED -> LeagueTable.canBeDrawn(fixture.format()) ? DRAW : NO_RESULT;
            case NOT_STARTED -> ABANDONED;
        };
    }

    /**
     * @return the classification of a fixture between the two sides that ended this way
     */
    public Classification between(int home, int away) {
        return switch (this) {
            case HOME_WIN -> Classification.finished(home, away);
            case AWAY_WIN -> Classification.finished(away, home);
            case TIE -> Classification.level(Status.FINISHED, home, away);
            case DRAW, NO_RESULT -> Classification.level(Status.UNFINISHED, home, away);
            case ABANDONED -> Classification.level(Status.NOT_STARTED, home, away);
        };
    }

    /**
     * @return the classification of the fixture, had it ended this way
     */
    public Classification classify(Fixture fixture) {
        return between(fixture.homeClubId(), fixture.awayClubId());
    }

    /**
     * @return whether a side won
     */
    public boolean decided() {
        return this == HOME_WIN || this == AWAY_WIN;
    }
}
