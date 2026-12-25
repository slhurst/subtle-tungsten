package org.merrihurst.subtletungsten.league.cricket;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.function.IntFunction;
import java.util.function.ToDoubleFunction;
import java.util.random.RandomGenerator;

import org.merrihurst.career.Career;
import org.merrihurst.career.competition.CompetitionStructure;
import org.merrihurst.career.competition.CupRoundDraw;
import org.merrihurst.career.competition.LeagueTable;
import org.merrihurst.career.competition.Rivalries;
import org.merrihurst.career.competition.SeasonMovement;
import org.merrihurst.career.finance.GroundRequirement;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.Club;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.Ground;
import org.merrihurst.career.model.Rivalry;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.subtletungsten.league.cricket.rules.SeasonRules;

/**
 * Cricket's competitions, made up from the versus layer's rules: each division plays home and away, the Challenge
 * Cup and the Women's Cup are knockouts that the divisions join round by round, and clubs are promoted and relegated
 * where their grounds meet the standard, and a season heats the rivalries it made races and close finishes of. The women's pyramid asks less of a ground than the men's, and its fixtures
 * give way to the men's where a club's two sides share a ground ({@code docs/womens-cricket.md}).
 */
public final class CricketCompetitions implements CompetitionStructure {

    public static final CricketCompetitions INSTANCE = new CricketCompetitions(SeasonRules.STANDARD);

    /**
     * How many of the Women's Cup's first and second rounds go through: with the 20 regional sides joining the
     * qualifiers in the first, and the 10 of the Championship in the second, the third round's 32 are left with the
     * Premier Division's 10.
     */
    private static final int FIRST_ROUND_SURVIVORS = 20;
    private static final int SECOND_ROUND_SURVIVORS = 22;

    private static final CupDraw CUP = new CupDraw();
    private static final SeasonScheduler SCHEDULER = new SeasonScheduler();
    private static final PromotionRelegation MENS_PROMOTION = new PromotionRelegation(GroundGrading.STANDARD);
    private static final PromotionRelegation WOMENS_PROMOTION = new PromotionRelegation(GroundGrading.WOMEN);

    /** The League's rules for the season, of which only how many rounds of each format are played matter here. */
    private final SeasonRules rules;

    private CricketCompetitions(SeasonRules rules) {
        this.rules = rules;
    }

    /**
     * The competitions with as many rounds of each format as the League's rules for the career's season allow.
     */
    @Override
    public CompetitionStructure forSeason(Career career) {
        SeasonRules season = SeasonRules.of(career);
        return season.sameRounds(rules) ? this : new CricketCompetitions(season);
    }

    @Override
    public int cupRounds() {
        return CupRound.values().length;
    }

    @Override
    public String cupRoundLabel(int round) {
        return CupRound.of(round).label();
    }

    @Override
    public CupRoundDraw drawCup(Category category, int round, int season, List<Integer> through,
                                List<Integer> outside, Map<Division, List<Integer>> members, long firstFixtureId,
                                RandomGenerator random) {
        CupRound cupRound = CupRound.of(round);
        if (category == Category.MEN) {
            return CUP.draw(cupRound, season, CUP.entrants(cupRound, through, members, outside), firstFixtureId,
                    random);
        }
        List<Integer> entrants = new ArrayList<>(cupRound == CupRound.FIRST_QUALIFYING ? outside : through);
        members.forEach((division, sides) -> {
            if (division.category() == Category.WOMEN && joining(division) == cupRound) {
                entrants.addAll(sides);
            }
        });
        return CUP.draw(cupRound, survivors(cupRound, entrants.size()), season, entrants, firstFixtureId, random);
    }

    /**
     * @return the round a women's division joins the cup in
     */
    public static CupRound joining(Division division) {
        return switch (division.level()) {
            case 1 -> CupRound.THIRD;
            case 2 -> CupRound.SECOND;
            default -> CupRound.FIRST;
        };
    }

    /**
     * @return how many of the Women's Cup round's entrants go through: half of the qualifiers, and then as many as
     * make the field for the next round's joiners up to the men's cup's numbers, so that the third round has 32 and the
     * rounds from there on are the men's. Where too few are entered for that, as many as can be
     */
    public static int survivors(CupRound round, int entrants) {
        int wanted = switch (round) {
            case FIRST_QUALIFYING, SECOND_QUALIFYING -> (entrants + 1) / 2;
            case FIRST -> FIRST_ROUND_SURVIVORS;
            case SECOND -> SECOND_ROUND_SURVIVORS;
            default -> round.survivors();
        };
        // A round can't have more ties than half its entrants
        return Math.max(wanted, (entrants + 1) / 2);
    }

    /**
     * Last season's four-day fixtures, whose home sides this season's swap.
     */
    @Override
    public List<Fixture> carriedOver(List<Fixture> season) {
        return season.stream().filter(f -> !f.isCup() && CricketFormats.FOUR_DAY.equals(f.format())).toList();
    }

    @Override
    public List<Fixture> schedule(Category category, int season, Map<Division, List<Integer>> members,
                                  List<Rivalry> rivalries, List<Fixture> carried, List<Fixture> alongside,
                                  long firstFixtureId, RandomGenerator random) {
        List<Fixture> fixtures = SCHEDULER.schedule(season, members, rivalries, carried, firstFixtureId, random,
                rules::rounds);
        // The men's fixtures are made first, and a women's fixture gives way to them where the two share a ground
        return category == Category.WOMEN ? SharedGrounds.arranged(fixtures, alongside) : fixtures;
    }

    @Override
    public SeasonMovement settle(Category category, Map<Division, LeagueTable> tables, Map<Integer, Club> clubs,
                                 Map<Integer, Ground> grounds, ToDoubleFunction<Club> northing) {
        return category == Category.WOMEN
                ? WOMENS_PROMOTION.settle(Category.WOMEN, tables, clubs, grounds, northing)
                : MENS_PROMOTION.settle(tables, clubs, grounds, northing);
    }

    @Override
    public Rivalries afterSeason(Rivalries before, List<Rivalry> geography, Collection<LeagueTable> tables,
                                 List<Fixture> fixtures, Collection<FixtureResult> results,
                                 Map<Integer, Division> next) {
        return RivalryHeat.afterSeason(before, geography, tables, fixtures, results, next);
    }

    @Override
    public GroundRequirement requirementOf(Division division) {
        return (division.category() == Category.WOMEN ? GroundGrading.WOMEN : GroundGrading.STANDARD)
                .requirementOf(division);
    }

    @Override
    public String cupName(Category category) {
        return category == Category.WOMEN ? "Women's Cup" : "Challenge Cup";
    }

    @Override
    public int cupWeek(int round) {
        return CricketCalendar.cupWeek(round);
    }

    @Override
    public List<Integer> days(Fixture fixture) {
        return CricketCalendar.days(fixture);
    }

    @Override
    public OptionalInt host(Fixture fixture) {
        return fixture.neutralVenue() ? OptionalInt.empty() : OptionalInt.of(Sides.home(fixture));
    }

    @Override
    public String billing(Fixture fixture, IntFunction<String> names) {
        return names.apply(Sides.home(fixture)) + " v " + names.apply(Sides.away(fixture));
    }
}
