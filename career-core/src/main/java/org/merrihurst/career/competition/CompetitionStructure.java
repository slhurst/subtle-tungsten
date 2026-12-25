package org.merrihurst.career.competition;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.function.IntFunction;
import java.util.function.IntUnaryOperator;
import java.util.function.ToDoubleFunction;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;

import org.merrihurst.career.Career;
import org.merrihurst.career.finance.GroundRequirement;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.Club;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.Ground;
import org.merrihurst.career.model.Rivalry;

/**
 * How a sport's competitions are made up, as the career's core asks it: what fixtures a season has, how its cup is
 * drawn, and how clubs move between divisions when a season ends. Each is asked of the men's or the women's game
 * ({@link Category}), which may be made up differently. The core keeps what these give (the fixtures, a round's draw,
 * a season's movement) and never asks how they were made.
 * <p>
 * A two-sided sport's comes from the versus layer: cricket's is home and away within each division, the Challenge
 * Cup's knockout and promotion and relegation by grounds that meet the division's standard. A motorsport's would
 * schedule a calendar of races with every team in each, have no cup ({@link #cupRounds} of none), and move no team,
 * since it's drivers who move up a ladder of series.
 */
public interface CompetitionStructure {

    /**
     * @return how many rounds the cup has, the last being its final; none for a sport without one, which then needn't
     * say anything else of a cup
     */
    default int cupRounds() {
        return 0;
    }

    /**
     * @return what the cup of the men's or the women's game is called, as "Challenge Cup"; a sport without a cup never
     * asks
     */
    default String cupName(Category category) {
        throw new IllegalStateException("There's no cup to name");
    }

    /**
     * @param round the round's number, from 1
     * @return what the round is called, as "Quarter-finals"
     */
    default String cupRoundLabel(int round) {
        throw new IllegalStateException("There's no cup, so no round " + round);
    }

    /**
     * @return whether the cup's round is its final
     */
    default boolean isFinal(int round) {
        return round == cupRounds();
    }

    /**
     * Draws a round of the cup.
     *
     * @param through        those who came through the round before; none for the first
     * @param outside        the clubs outside the divisions, which enter at the start
     * @param members        the clubs in each division this season
     * @param firstFixtureId the id of the round's first tie; the rest count up from it
     */
    default CupRoundDraw drawCup(Category category, int round, int season, List<Integer> through,
                                 List<Integer> outside, Map<Division, List<Integer>> members, long firstFixtureId,
                                 RandomGenerator random) {
        throw new IllegalStateException("There's no cup to draw a round " + round + " of");
    }

    /**
     * @param round the cup's round as a fixture has it, from 1
     * @return the week the round is played in
     * @throws IllegalStateException for a sport with no cup, as {@link #drawCup} does
     */
    default int cupWeek(int round) {
        throw new IllegalStateException("There's no cup to play a round " + round + " of");
    }

    /**
     * Numbers the event's days from 0 on the season's first Monday, so that rest between events can be counted and
     * events put in the order they're played.
     *
     * @return the event's days, the first of them first: unless the sport says otherwise, as many as its format lasts
     * from the format's usual day of its week
     */
    default List<Integer> days(Fixture fixture) {
        CompetitionFormat.Traits traits = fixture.format().traits();
        int first = (fixture.week() - 1) * 7 + traits.usualDay().getValue() - 1;
        return IntStream.range(first, first + traits.days()).boxed().toList();
    }

    /**
     * @return the event's first day ({@link #days})
     */
    default int startDay(Fixture fixture) {
        return days(fixture).getFirst();
    }

    /**
     * @return the structure as the career's season has it: itself, unless the sport's governing body changes how its
     * competitions are made up between seasons, as cricket's may play fewer rounds of a format
     * ({@code docs/rule-changes.md})
     */
    default CompetitionStructure forSeason(Career career) {
        return this;
    }

    /**
     * Makes a season's fixtures in the divisions.
     *
     * @param rivalries   the rivalries between clubs, which a schedule may set apart
     * @param carried     what the structure kept of last season's fixtures ({@link #carriedOver})
     * @param alongside   fixtures already made that these must fit around, as the women's give way to the men's at
     *                    a shared ground
     */
    List<Fixture> schedule(Category category, int season, Map<Division, List<Integer>> members,
                           List<Rivalry> rivalries, List<Fixture> carried, List<Fixture> alongside,
                           long firstFixtureId, RandomGenerator random);

    /**
     * @return what of a season's fixtures the next season's schedule follows from, kept over the winter: none unless the
     * sport's schedule follows on, as cricket's four-day home sides alternate from one season to the next
     */
    default List<Fixture> carriedOver(List<Fixture> season) {
        return List.of();
    }

    /**
     * Moves players between clubs at the end of a season, as a ladder of series moves its champions up: none in a sport
     * whose clubs move instead ({@link #settle}). It's asked only of a sport that keeps a {@link PlayerChampionship}.
     *
     * @param players each division's championship of players, as it finished
     * @param members the clubs in each division this season
     * @param rosters the players under contract at each club
     * @param ability how good each player is, as the market sees them
     */
    default List<PlayerMove> climb(Category category, Map<Division, Standings> players,
                                   Map<Division, List<Integer>> members, Map<Integer, List<Integer>> rosters,
                                   IntUnaryOperator ability) {
        return List.of();
    }

    /**
     * Settles who moves between the divisions at the end of a season.
     *
     * @param clubs   every club, by id
     * @param grounds each division club's ground, which a move may depend on
     * @param northing how far north a club is, which may decide a regional division
     */
    SeasonMovement settle(Category category, Map<Division, LeagueTable> tables, Map<Integer, Club> clubs,
                          Map<Integer, Ground> grounds, ToDoubleFunction<Club> northing);

    /**
     * What a season did to the clubs' rivalries.
     *
     * @param before    the rivalries the season began with
     * @param geography the static data's rivalries
     * @param tables    the season's final tables
     * @param fixtures  its fixtures, league and cup, and their results
     * @param next      each club's division next season
     * @return the rivalries for the next season
     */
    Rivalries afterSeason(Rivalries before, List<Rivalry> geography, Collection<LeagueTable> tables,
                          List<Fixture> fixtures, Collection<FixtureResult> results, Map<Integer, Division> next);

    /**
     * @return what a ground needs to host the division's fixtures
     */
    GroundRequirement requirementOf(Division division);

    /**
     * @return the entrant whose ground the event is played at, if one is: none at a neutral venue, and never one for
     * a sport whose events belong to the calendar rather than to a club, as a motorsport's races do. It's who takes
     * the gate and prepares the venue
     */
    OptionalInt host(Fixture fixture);

    /**
     * @return whether the club hosts the event
     */
    default boolean hosts(Fixture fixture, int clubId) {
        OptionalInt host = host(fixture);
        return host.isPresent() && host.getAsInt() == clubId;
    }

    /**
     * @param names each entrant's name, by club id
     * @return the event as a fixture list bills it: a match by its sides, as "Kent v Surrey", where a motorsport's
     * would name the race
     */
    String billing(Fixture fixture, IntFunction<String> names);
}
