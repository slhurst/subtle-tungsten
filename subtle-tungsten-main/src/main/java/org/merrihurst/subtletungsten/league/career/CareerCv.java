package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.board.ManagementState;
import org.merrihurst.subtletungsten.league.board.SeasonOutcome;
import org.merrihurst.subtletungsten.league.board.UserSeason;

import java.util.List;
import java.util.OptionalInt;

/**
 * Keeps the user's CV as seasons end.
 */
final class CareerCv {

    private CareerCv() {
    }

    /**
     * Adds the season just played to the CV of the user's club as it was before the board's verdicts, which may have
     * sacked them.
     *
     * @param before   the career as the season ended, with the user in the job they ended it in
     * @param after    the management once the boards have given their verdicts
     * @param outcomes how each club's season went
     */
    static ManagementState afterSeason(Career before, ManagementState after, List<SeasonOutcome> outcomes) {
        OptionalInt club = before.userClub();
        if (club.isEmpty()) {
            return after;
        }
        int clubId = club.getAsInt();
        return outcomes.stream().filter(o -> o.clubId() == clubId).findFirst().map(outcome -> after.withSeason(
                UserSeason.of(before.season(), before.competition().divisions().get(clubId), outcome,
                        before.management().targetsFor(clubId).map(t -> t.targetFinish()).orElse(0)))).orElse(after);
    }
}
