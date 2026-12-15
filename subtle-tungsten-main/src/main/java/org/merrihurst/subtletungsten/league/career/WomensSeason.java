package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.FixtureSetup;
import org.merrihurst.subtletungsten.league.FixtureSimulator;
import org.merrihurst.subtletungsten.league.PlayedFixture;
import org.merrihurst.subtletungsten.league.competition.GroundGrading;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.PromotionRelegation;
import org.merrihurst.subtletungsten.league.competition.SeasonMovement;
import org.merrihurst.subtletungsten.league.competition.SeasonScheduler;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.merrihurst.subtletungsten.league.market.MarketClub;
import org.merrihurst.subtletungsten.league.market.MarketState;
import org.merrihurst.subtletungsten.league.market.PlayerValuation;
import org.merrihurst.subtletungsten.league.squad.AfterFixture;
import org.merrihurst.subtletungsten.league.squad.CareerRecord;
import org.merrihurst.subtletungsten.league.squad.Injuries;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.league.squad.SeasonDays;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * The women's league season ({@code docs/womens-cricket.md}): its fixtures made as a season begins, played week by
 * week, computer against computer, and promotion and relegation at its end.
 * <p>
 * Each looks at the women's game as a career of its own ({@link #view}), so the rules the men's season uses (the
 * scheduler, the tables, matchmaking, the captains) work on it unchanged, and only what they change is taken back. It
 * draws from {@link Purpose#WOMEN}'s generators and its fixtures' own, so the men's season is as it was.
 */
public final class WomensSeason {

    /** The women's generators' second argument after the season, for what each is drawn for. */
    private static final int SCHEDULE = 1;
    private static final int FORM = 2;
    /** How many players' average wages a side's wage budget is, as the treasury gives a club without a target. */
    private static final int SQUAD = 22;

    private static final SeasonScheduler SCHEDULER = new SeasonScheduler();
    private static final PromotionRelegation PROMOTION = new PromotionRelegation(GroundGrading.WOMEN);

    private WomensSeason() {
    }

    /**
     * @return the career with the women's game in the place of the men's: their competition and their market. Money,
     * grounds and staff are the clubs', and a side looks through to its club for them ({@link Clubs})
     */
    public static Career view(Career career) {
        Women women = career.women();
        MarketState market = women.market();
        // The market's view of the sides, as the men's is made afresh by the treasury: a side's cash is its club's, and a
        // town club, whose money isn't kept until the women's money is, has none
        List<MarketClub> sides = women.divisions().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(entry -> {
                    ClubFinances finances = career.money().finances().get(ClubIds.clubOf(entry.getKey()));
                    return new MarketClub(entry.getKey(), entry.getValue(),
                            PlayerValuation.averageWage(entry.getValue()) * SQUAD,
                            finances == null ? 0 : finances.balance(), finances != null && finances.embargoed());
                }).toList();
        return career.withMarket(new MarketState(market.season(), market.players(), sides, market.contracts(),
                market.loans())).withCompetition(women.competition());
    }

    /**
     * Makes the women's fixtures for the season the career is starting, if it has women's sides and they have none yet.
     */
    static Career begin(Career career, ClubRepository repository) {
        Women women = career.women();
        Competition competition = women.competition();
        if (women.divisions().isEmpty() || !competition.fixtures().isEmpty()) {
            return career;
        }
        Map<Division, List<Integer>> members = new EnumMap<>(Division.class);
        competition.members().forEach((division, sides) -> {
            if (division.category() == Category.WOMEN) {
                members.put(division, sides);
            }
        });
        List<Fixture> fixtures = SCHEDULER.schedule(career.season(), members,
                new Clubs(repository, view(career)).rivalries(), competition.lastFourDay(),
                competition.nextFixtureId(), Streams.of(career.seed(), Purpose.WOMEN, career.season(), SCHEDULE));
        // Each woman starts the season as the men do, in a form of her own
        java.util.random.RandomGenerator form = Streams.of(career.seed(), Purpose.WOMEN, career.season(), FORM);
        Map<Integer, PlayerCondition> conditions = new HashMap<>(career.squads().conditions());
        women.players().map(LeaguePlayer::id).sorted()
                .forEach(id -> conditions.put(id, PlayerCondition.atStartOfSeason(form)));
        return career.withSquads(career.squads().withConditions(conditions))
                .withWomen(new Women(competition.withFixtures(fixtures)
                        .withNextFixtureId(competition.nextFixtureId() + fixtures.size()), women.market(),
                        women.outside()));
    }

    /**
     * Plays the women's fixtures of the career's week, day by day as the men's are, and keeps their players'
     * conditions and records with the men's, as both are by player id.
     */
    static Career play(Career career, ClubRepository repository, FixtureSimulator simulator,
                       Matchmaking.ClubChoicesFor choices) {
        int week = career.week();
        List<Fixture> fixtures = career.women().competition().fixtures().stream().filter(f -> f.week() == week)
                .sorted(Comparator.comparingLong(Fixture::id)).toList();
        if (fixtures.isEmpty()) {
            return career;
        }
        Career view = view(career);
        Clubs clubs = new Clubs(repository, view);
        Matchmaking matchmaking = new Matchmaking(view, clubs, MarketBook.open(view.market(), week), choices);
        Map<Integer, LeaguePlayer> everyone = new HashMap<>();
        view.market().players().forEach(p -> everyone.put(p.id(), p));
        // A side's physio is its club's
        Map<Integer, Long> medical = new HashMap<>();
        Map<Integer, Double> shares = new HashMap<>();
        view.competition().divisions().forEach((side, division) -> {
            var staff = career.money().staff().get(ClubIds.clubOf(side));
            if (staff != null) {
                medical.put(side, staff.medical());
                shares.put(side, staff.medicalShare(division));
            }
        });

        Map<Integer, PlayerCondition> conditions = new HashMap<>(career.squads().conditions());
        Map<Integer, CareerRecord> records = new HashMap<>(career.squads().records());
        List<FixtureResult> results = new ArrayList<>(view.competition().results());
        Map<Integer, List<Fixture>> days = new TreeMap<>(fixtures.stream()
                .collect(Collectors.groupingBy(SeasonDays::start)));
        for (List<Fixture> day : days.values()) {
            List<FixtureSetup> setups = day.stream().map(f -> matchmaking.setup(f, conditions)).toList();
            List<PlayedFixture> played = simulator.playAll(setups);
            for (int i = 0; i < day.size(); i++) {
                Fixture fixture = day.get(i);
                FixtureResult result = played.get(i).result();
                Map<Integer, PlayerCondition> after = AfterFixture.conditions(conditions, everyone, fixture, result,
                        shares);
                after = Injuries.ON.afterFixture(after, everyone, result, played.get(i).injured(), medical,
                        Streams.of(career.seed(), Purpose.INJURIES, career.season(), fixture.week(), fixture.id()));
                conditions.clear();
                conditions.putAll(after);
                records = new HashMap<>(CareerRecord.after(records, fixture, result));
                results.add(result.slim());
            }
        }
        Women women = career.women();
        return career.withSquads(career.squads().withConditions(conditions).withRecords(records))
                .withWomen(new Women(women.competition().withResults(results), women.market(), women.outside()));
    }

    /**
     * Ends the women's season: promotion and relegation, and the season's honours. The fixtures and results go, as
     * the men's do, but the four-day ones, which the next season's home sides follow.
     */
    static Career end(Career career, ClubRepository repository) {
        Women women = career.women();
        if (women.divisions().isEmpty()) {
            return career;
        }
        Career view = view(career);
        Clubs clubs = new Clubs(repository, view);
        Map<Division, LeagueTable> tables = Tables.all(view, Category.WOMEN);
        Map<Integer, Club> sides = new HashMap<>();
        Map<Integer, Ground> grounds = new HashMap<>();
        for (int side : women.divisions().keySet()) {
            // Its club's own, whose id the northing knows it by
            sides.put(side, repository.club(ClubIds.clubOf(side)));
            grounds.put(side, clubs.ground(side));
        }
        SeasonMovement movement = PROMOTION.settle(Category.WOMEN, tables, sides, grounds, repository.northing());
        Map<Integer, Division> divisions = new HashMap<>();
        movement.divisions().forEach((division, members) -> members.forEach(id -> divisions.put(id, division)));
        Map<Division, Integer> champions = new EnumMap<>(Division.class);
        tables.forEach((division, table) -> champions.put(division, table.clubIds().getFirst()));
        Competition competition = women.competition();
        List<Honour> honours = new ArrayList<>(competition.honours());
        honours.add(new Honour(career.season(), champions, 0, movement.moves()));
        List<Fixture> fourDay = competition.fixtures().stream()
                .filter(f -> !f.isCup() && f.format() == CompetitionFormat.FOUR_DAY).toList();
        Competition next = new Competition(divisions, List.of(), List.of(), List.of(), CupState.start(), fourDay,
                competition.nextFixtureId(), honours, competition.rivalries());
        return career.withWomen(new Women(next, women.market(), women.outside()));
    }
}
