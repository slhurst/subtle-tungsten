package org.merrihurst.career.competition;

import org.merrihurst.career.Career;
import org.merrihurst.career.model.Classification;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;

/**
 * What one of a standing's entrants takes from an event towards it. Cricket pays by how the match ended and its format
 * ({@code league.cricket.PointsSystem}); a race pays by place; and a constructors' standing, whose entrants are teams that aren't in a
 * race's classification themselves, adds up their drivers' points.
 */
@FunctionalInterface
public interface PointsRule {

    /**
     * @param entrant one of the standing's entrants, who needn't be in the event, and then usually takes nothing
     */
    int points(Fixture event, Classification finish, int entrant);

    /**
     * What an entrant of a division's table takes from one of its events, which the table asks with the whole result.
     * A rule paid by the classification alone, as cricket's is, needn't say; one whose entrants share a result's
     * performances, as a team's cars share a race's points, reads them here.
     */
    default int points(Fixture event, FixtureResult result, int entrant) {
        return points(event, result.classification(), entrant);
    }

    /**
     * @return the most one entrant can take from the event, which a run-in adds up to see who can still be caught: a
     * win in cricket, and in a constructors' standing what its cars take for finishing first and second
     */
    default int most(Fixture event) {
        throw new UnsupportedOperationException(getClass().getSimpleName() + " doesn't say the most an event pays");
    }

    /**
     * @return the rule as the career's season has it: itself, unless the sport's governing body changes what a result
     * is worth between seasons, as cricket's may the points for a draw ({@code docs/rule-changes.md})
     */
    default PointsRule forSeason(Career career) {
        return this;
    }
}
