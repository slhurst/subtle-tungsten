package org.merrihurst.subtletungsten.league.cricket.groundspeople;

import org.merrihurst.career.competition.PointsDeduction;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.InningsScore;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.merrihurst.subtletungsten.league.cricket.rules.SeasonRules;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.Optional;

/**
 * The League's pitch inspector, who stops the pitch a club asks for being a free advantage. A league fixture on a
 * pitch made for one sort of cricket is looked at when it was over too soon: a four-day match won inside two days, or
 * a limited-overs match whose first innings was bowled out cheaply. The home club is then docked points, twice as
 * many for a second offence in the season. How many points is the League's to rule ({@link SeasonRules#pitchPenalty}),
 * and these constants are what it starts with.
 * <p>
 * The inspector reads only the scorecard and the pitch, so draws nothing. A balanced pitch is never marked down,
 * however the cricket went, and nor is a cup tie, which has no table to dock.
 */
public final class PitchInspector {

    /** The most days a four-day match can be won in before it's looked at. */
    static final int SHORT_MATCH_DAYS = 2;
    /** At or below these totals, a first innings bowled out is a collapse worth looking at. */
    static final int CHEAP_ONE_DAY = 150;
    static final int CHEAP_T20 = 100;
    /** The points a first offence costs. */
    public static final int FOUR_DAY_POINTS = 8;
    public static final int LIMITED_OVERS_POINTS = 2;
    /** Why a deduction for a pitch is made, by which the season's offences are counted. */
    public static final String REASON = "Poor pitch";

    private PitchInspector() {
    }

    /**
     * @param pitch    the type of the pitch the fixture was played on
     * @param offences how many times the home club has been marked down already this season
     * @return the deduction, if the pitch is marked down
     */
    public static Optional<PointsDeduction> inspect(Fixture fixture, FixtureResult result, PitchType pitch,
                                                    int offences) {
        return inspect(fixture, result, pitch, offences, SeasonRules.STANDARD);
    }

    /**
     * As {@link #inspect(Fixture, FixtureResult, PitchType, int)}, docking what the season's rules say.
     */
    public static Optional<PointsDeduction> inspect(Fixture fixture, FixtureResult result, PitchType pitch,
                                                    int offences, SeasonRules rules) {
        if (fixture.isCup() || pitch == PitchType.BALANCED || !tooQuick(fixture.format(), result)) {
            return Optional.empty();
        }
        int points = rules.pitchPenalty(fixture.format());
        return Optional.of(new PointsDeduction(Sides.home(fixture), offences > 0 ? 2 * points : points, REASON));
    }

    static boolean tooQuick(CompetitionFormat format, FixtureResult result) {
        // A match conceded was over soonest of all, but not because of the pitch
        if (!ScoreSummary.of(result).conceded().isEmpty()) {
            return false;
        }
        if (CricketFormats.FOUR_DAY.equals(format)) {
            boolean won = result.classification().decided();
            return won && result.daysPlayed() <= SHORT_MATCH_DAYS;
        }
        if (ScoreSummary.of(result).innings().isEmpty()) {
            return false;
        }
        InningsScore first = ScoreSummary.of(result).innings().getFirst();
        int cheap = CricketFormats.T20.equals(format) ? CHEAP_T20 : CHEAP_ONE_DAY;
        return first.allOut() && first.runs() <= cheap;
    }
}
