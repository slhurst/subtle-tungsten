package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.InningsScore;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.merrihurst.subtletungsten.league.cricket.SideScore;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.stream.Collectors;

/**
 * A played fixture's scores as cricket writes them, for every career page that lists results: each side's inningses
 * joined, e.g. {@code 245 & 180/6} in a four-day match or {@code 231/7 (48.2 ov)} in a one-day one.
 */
final class FixtureScores {

    private FixtureScores() {
    }

    /**
     * @return the home side's score, then the away side's, e.g. {@code 245 & 180/6 v 310 & 116}
     */
    static String of(Fixture fixture, FixtureResult result) {
        if (!ScoreSummary.of(result).conceded().isEmpty()) {
            return "conceded";
        }
        return side(fixture, result, Sides.home(fixture), ScoreSummary.of(result).home()) + " v "
                + side(fixture, result, Sides.away(fixture), ScoreSummary.of(result).away());
    }

    /**
     * @param total what the side scored altogether, which is all a result kept without its inningses has
     */
    static String side(Fixture fixture, FixtureResult result, int clubId, SideScore total) {
        if (ScoreSummary.of(result).innings().isEmpty()) {
            return total.runs() + "/" + total.wickets();
        }
        String scores = ScoreSummary.of(result).innings().stream().filter(i -> i.clubId() == clubId)
                .map(i -> innings(i, isLimitedOvers(fixture)))
                .collect(Collectors.joining(" & "));
        // A side that never batted, because rain or an innings win got there first
        return scores.isEmpty() ? "did not bat" : scores;
    }

    /**
     * @param withOvers whether to say how many overs it lasted, which matters when there's a limit to them
     */
    static String innings(InningsScore innings, boolean withOvers) {
        if (innings.declared() && innings.balls() == 0) {
            return "forfeited";
        }
        // All out, a side has no wickets left to say it lost
        String score = innings.allOut() ? Integer.toString(innings.runs())
                : innings.runs() + "/" + innings.wickets();
        if (innings.declared()) {
            score += " dec";
        }
        return withOvers ? score + " (" + Scorecard.formatOvers(innings.balls()) + " ov)" : score;
    }

    static boolean isLimitedOvers(Fixture fixture) {
        return !CricketFormats.FOUR_DAY.equals(fixture.format());
    }
}
