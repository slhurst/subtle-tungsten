package org.merrihurst.subtletungsten.league.cricket.history;

import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.GroundGrading;
import org.merrihurst.subtletungsten.league.competition.PointsSystem;
import org.merrihurst.subtletungsten.league.competition.PointsSystem.FormatPoints;
import org.merrihurst.subtletungsten.league.finance.GroundRequirement;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * How the League was run in a season of its history: which formats it played, how the points were worth, how many
 * divisions it had and how much ground it asked of a promoted club.
 *
 * @param threeDay      whether the long match was a three-day one, as it was until after the war
 * @param formats       the formats a pair of clubs met in, the long one first
 * @param longLegs      how often a pair met in the long format: twice, home and away, in the early League
 * @param points        what each result is worth
 * @param grading       the ground a club must have to be promoted
 * @param divisions     how many divisions the League had, from one to four
 * @param leagueClubs   how many clubs were in it, which is what the first division grew to and the rest are made of
 * @param nonLeague     whether the clubs outside the League played in regional leagues of their own
 */
record Era(boolean threeDay, List<CompetitionFormat> formats, int longLegs, PointsSystem points, GroundGrading grading,
           int divisions, int leagueClubs, boolean nonLeague) {

    static final int FIRST_SEASON = 1890;
    /** The season a career starts in, after the last of the history. */
    static final int PRESENT = 2026;
    static final int CLUBS_PER_DIVISION = 12;

    private static final int ONE_DAY_FROM = 1905;
    private static final int T20_FROM = 1935;
    private static final int FOUR_DAY_FROM = 1946;
    private static final int SECOND_DIVISION = 1902;
    private static final int THIRD_DIVISION = 1920;
    private static final int NON_LEAGUE_FROM = 1925;
    private static final int FOURTH_DIVISION = FOUR_DAY_FROM;
    private static final int FIRST_DIVISION_FULL = 1892;
    private static final int OPENING_CLUBS = 10;
    private static final int GROUNDS_ASKED_FROM = FOUR_DAY_FROM;
    private static final int FLOODLIGHTS_ASKED_FROM = 1970;

    private static final PointsSystem EARLY = new PointsSystem(new FormatPoints(2, 1, 1, 1),
            new FormatPoints(2, 1, 0, 1), new FormatPoints(2, 1, 0, 1));
    private static final PointsSystem BETWEEN_THE_WARS = new PointsSystem(new FormatPoints(4, 2, 2, 1),
            new FormatPoints(2, 1, 0, 1), new FormatPoints(2, 1, 0, 1));
    private static final PointsSystem WAR_YEARS = new PointsSystem(new FormatPoints(6, 3, 2, 1),
            new FormatPoints(3, 2, 0, 1), new FormatPoints(2, 1, 0, 1));
    private static final PointsSystem POST_WAR = new PointsSystem(new FormatPoints(8, 4, 3, 1),
            new FormatPoints(4, 2, 0, 2), new FormatPoints(3, 2, 0, 1));
    private static final int STANDARD_FROM = 1976;

    /**
     * The ground asked of a promoted club in the years when only the size of a ground mattered.
     */
    private static final GroundGrading SIZE_ONLY;
    private static final GroundGrading NONE = new GroundGrading(Map.of());

    static {
        Map<Division, GroundRequirement> sizes =
                new TreeMap<>();
        GroundGrading.STANDARD.requirements().forEach((division, needed) ->
                sizes.put(division, new GroundRequirement(needed.capacity() / 2, false, 1)));
        SIZE_ONLY = new GroundGrading(sizes);
    }

    static Era of(int season) {
        List<CompetitionFormat> formats = season >= T20_FROM
                ? List.of(CricketFormats.FOUR_DAY, CricketFormats.ONE_DAY, CricketFormats.T20)
                : season >= ONE_DAY_FROM
                ? List.of(CricketFormats.FOUR_DAY, CricketFormats.ONE_DAY)
                : List.of(CricketFormats.FOUR_DAY);
        PointsSystem points = season >= STANDARD_FROM ? PointsSystem.STANDARD
                : season >= FOUR_DAY_FROM ? POST_WAR
                : season >= T20_FROM ? WAR_YEARS
                : season >= ONE_DAY_FROM ? BETWEEN_THE_WARS
                : EARLY;
        GroundGrading grading = season >= FLOODLIGHTS_ASKED_FROM ? GroundGrading.STANDARD
                : season >= GROUNDS_ASKED_FROM ? SIZE_ONLY
                : NONE;
        int divisions = season >= FOURTH_DIVISION ? 4 : season >= THIRD_DIVISION ? 3 : season >= SECOND_DIVISION ? 2 : 1;
        int clubs = divisions > 1 || season >= FIRST_DIVISION_FULL ? divisions * CLUBS_PER_DIVISION : OPENING_CLUBS;
        return new Era(season < FOUR_DAY_FROM, formats, season < FOUR_DAY_FROM ? 2 : 1, points, grading, divisions,
                clubs, season >= NON_LEAGUE_FROM);
    }

    /**
     * @return the format the cup was played in: the long match until the one-day game came in
     */
    CompetitionFormat cupFormat() {
        return formats.contains(CricketFormats.ONE_DAY) ? CricketFormats.ONE_DAY : CricketFormats.FOUR_DAY;
    }
}
