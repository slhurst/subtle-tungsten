package org.merrihurst.subtletungsten.league.competition;

import org.merrihurst.subtletungsten.model.league.Classification;
import org.merrihurst.subtletungsten.model.league.Fixture;

/**
 * What one of a standing's entrants takes from an event towards it. Cricket pays by how the match ended and its format
 * ({@link PointsSystem}); a race pays by place; and a constructors' standing, whose entrants are teams that aren't in a
 * race's classification themselves, adds up their drivers' points.
 */
@FunctionalInterface
public interface PointsRule {

    /**
     * @param entrant one of the standing's entrants, who needn't be in the event, and then usually takes nothing
     */
    int points(Fixture event, Classification finish, int entrant);
}
