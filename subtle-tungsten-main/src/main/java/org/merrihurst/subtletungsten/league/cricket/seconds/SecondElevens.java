package org.merrihurst.subtletungsten.league.cricket.seconds;

import org.merrihurst.career.Career;
import org.merrihurst.career.competition.LeagueTable;
import org.merrihurst.career.extension.Extension;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.squad.CareerRecord;
import org.merrihurst.subtletungsten.league.cricket.CricketLine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.function.IntPredicate;

/**
 * The clubs' second elevens: this season's fixtures and results, and everyone's figures for them, season by season.
 * Who plays for a second eleven isn't kept, as it follows each week from who the first team didn't pick
 * ({@link SecondElevenWeek}). The figures are kept apart from the first team's ({@code Squads.records}), so a second
 * eleven's runs and wickets count to no career total, season's leaders, award or record.
 * <p>
 * {@code docs/second-eleven.md} has the design.
 *
 * @param season   the season the fixtures and results are of, or 0 before any season's have been played
 * @param fixtures that season's fixtures, in the order they're played
 * @param results  those played so far, as a fixture list needs them ({@link FixtureResult#slim}); a fixture without one
 *                 hasn't been played, or wasn't because a side couldn't be raised
 * @param figures  each player's figures for a second eleven, by player id, for each season, club and format, as a
 *                 first-team record is kept
 */
public record SecondElevens(int season, List<Fixture> fixtures, List<FixtureResult> results,
                            Map<Integer, CareerRecord> figures) {

    public static final SecondElevens NONE = new SecondElevens(0, List.of(), List.of(), Map.of());

    /**
     * The second elevens' slot on a career, which only cricket's careers have.
     */
    public static final Extension<SecondElevens> EXTENSION = new Extension<>("secondElevens", SecondElevens.class,
            NONE);

    public SecondElevens {
        fixtures = fixtures == null ? List.of() : List.copyOf(fixtures);
        results = results == null ? List.of() : List.copyOf(results);
        figures = figures == null ? Map.of() : Map.copyOf(figures);
    }

    /**
     * @return the career's second elevens
     */
    public static SecondElevens of(Career career) {
        return career.extension(EXTENSION);
    }

    /**
     * @return the second elevens starting a new season with its fixtures, remembering the figures only of those still
     * in the game, so that a long career's save doesn't keep every player who has ever played for one
     */
    SecondElevens startingSeason(int newSeason, List<Fixture> newFixtures, IntPredicate inGame) {
        Map<Integer, CareerRecord> kept = new HashMap<>();
        figures.forEach((player, record) -> {
            if (inGame.test(player)) {
                kept.put(player, record);
            }
        });
        return new SecondElevens(newSeason, newFixtures, List.of(), kept);
    }

    /**
     * @return these with the results and figures of fixtures just played added
     */
    SecondElevens with(List<FixtureResult> played, Map<Integer, CareerRecord> newFigures) {
        List<FixtureResult> all = new ArrayList<>(results);
        played.forEach(r -> all.add(r.slim()));
        return new SecondElevens(season, fixtures, all, newFigures);
    }

    /**
     * @return the career season's fixtures: those kept, once its first week has been played, and until then those it
     * will be given, which are worked out from its divisions alone
     */
    public static List<Fixture> fixtures(Career career) {
        SecondElevens seconds = of(career);
        return seconds.season() == career.season() ? seconds.fixtures()
                : SecondElevenSchedule.of(career.season(), career.competition().divisions());
    }

    /**
     * @return the career season's results so far, by fixture id
     */
    public static Map<Long, FixtureResult> results(Career career) {
        SecondElevens seconds = of(career);
        Map<Long, FixtureResult> byId = new HashMap<>();
        if (seconds.season() == career.season()) {
            seconds.results().forEach(r -> byId.put(r.fixtureId(), r));
        }
        return byId;
    }

    /**
     * @return the table of the second elevens of the clubs in the division this season, which counts as the first
     * team's does
     */
    public static LeagueTable table(Career career, Division division) {
        List<Integer> clubs = career.competition().members(career.sport().pyramid())
                .getOrDefault(division, List.of());
        // The same lots each time it's looked at, and none of the career's own generators
        return LeagueTable.of(division, clubs, fixtures(career), results(career).values(), List.of(),
                career.sport().points(), career.sport().table(), new SplittableRandom(career.seed() * 31 + career.season()));
    }

    /**
     * @return the player's figures for second elevens, every season's
     */
    public CareerRecord figuresOf(int playerId) {
        return figures.getOrDefault(playerId, CareerRecord.NONE);
    }

    /**
     * How many second-eleven matches a player played in a season, which is what a rule about a young player's
     * development would count beside their first-team appearances.
     */
    public int appearances(int playerId, int inSeason) {
        return figuresOf(playerId).of(inSeason).stream().mapToInt(e -> CricketLine.of(e.line()).matches()).sum();
    }

    /**
     * @return the player's second-eleven appearances in the season, as {@link #appearances(int, int)}
     */
    public static int appearances(Career career, int playerId, int inSeason) {
        return of(career).appearances(playerId, inSeason);
    }
}
