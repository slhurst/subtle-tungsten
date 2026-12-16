package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.FixtureSetup;
import org.merrihurst.subtletungsten.league.FixtureSimulator;
import org.merrihurst.subtletungsten.league.PlayedFixture;
import org.merrihurst.subtletungsten.league.competition.CupDraw;
import org.merrihurst.subtletungsten.league.competition.CupRound;
import org.merrihurst.subtletungsten.league.competition.CupRoundDraw;
import org.merrihurst.subtletungsten.league.competition.GroundGrading;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.PromotionRelegation;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.league.competition.SeasonMovement;
import org.merrihurst.subtletungsten.league.competition.SeasonScheduler;
import org.merrihurst.subtletungsten.league.competition.SharedGrounds;
import org.merrihurst.subtletungsten.league.finance.TierEconomics;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.merrihurst.subtletungsten.league.market.MarketClub;
import org.merrihurst.subtletungsten.league.market.MarketState;
import org.merrihurst.subtletungsten.league.market.PlayerValuation;
import org.merrihurst.subtletungsten.league.squad.Accolade;
import org.merrihurst.subtletungsten.league.squad.AfterFixture;
import org.merrihurst.subtletungsten.league.squad.CareerRecord;
import org.merrihurst.subtletungsten.league.squad.Injuries;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.league.squad.SeasonDays;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.league.world.ClubRoster;
import org.merrihurst.subtletungsten.league.world.YoungPlayers;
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
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;
import java.util.random.RandomGenerator;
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
    private static final int CUP_DRAW = 4;
    /**
     * How many of the Women's Cup's first and second rounds go through: with the 20 regional sides joining the
     * qualifiers in the first, and the 10 of the Championship in the second, the third round's 32 are left with the
     * Premier Division's 10.
     */
    private static final int FIRST_ROUND_SURVIVORS = 20;
    private static final int SECOND_ROUND_SURVIVORS = 22;
    private static final CupDraw CUP = new CupDraw();
    /** How many players' average wages a side's wage budget is, as the treasury gives a club without a target. */
    private static final int SQUAD = 22;

    private static final SeasonScheduler SCHEDULER = new SeasonScheduler();
    private static final PromotionRelegation PROMOTION = new PromotionRelegation(GroundGrading.WOMEN);

    private WomensSeason() {
    }

    /**
     * @return the share of its club's cash a women's side may spend: all of a town club's, and otherwise its central
     * money's share of the two sides'
     */
    private static double cashShare(Career career, Map.Entry<Integer, Division> side) {
        Division mens = career.competition().divisions().get(ClubIds.clubOf(side.getKey()));
        if (mens == null) {
            return 1;
        }
        double womens = TierEconomics.of(side.getValue()).centralMoney();
        return womens / (womens + TierEconomics.of(mens).centralMoney());
    }

    /**
     * @return the career with the women's game in the place of the men's: their competition and their market. Money,
     * grounds and staff are the clubs', and a side looks through to its club for them ({@link Clubs})
     */
    public static Career view(Career career) {
        Women women = career.women();
        MarketState market = women.market();
        // The market's view of the sides, as the men's is made afresh by the treasury. A side may spend its share of its
        // club's cash, by the two sides' central money, so that its business doesn't leave the men's side nothing, and
        // its board's wage budget, or a squad of its division's average wages before it has one
        List<MarketClub> sides = women.divisions().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(entry -> {
                    int club = ClubIds.clubOf(entry.getKey());
                    ClubFinances finances = career.money().finances().get(club);
                    long budget = career.management().targetsFor(entry.getKey()).map(t -> t.wageBudget())
                            .orElse(PlayerValuation.averageWage(entry.getValue()) * SQUAD);
                    return new MarketClub(entry.getKey(), entry.getValue(), budget,
                            finances == null ? 0 : Math.round(finances.balance() * cashShare(career, entry)),
                            finances != null && finances.embargoed());
                }).toList();
        World world = career.world();
        return career.withMarket(new MarketState(market.season(), market.players(), sides, market.contracts(),
                        market.loans())).withCompetition(women.competition())
                .withWorld(new World(world.amateurClubs(), world.amateurGrounds(), women.outside(), world.history()));
    }

    /**
     * @return the career as the side the user manages sees it: the women's view ({@link #view}) if it's a women's
     * side, or the career itself. The user's squad, market, picks and fixtures are read and changed through it, and a
     * change is put back with {@link #fromUser}
     */
    public static Career forUser(Career career) {
        return career.userCategory() == Category.WOMEN && career.women().founded() ? view(career) : career;
    }

    /**
     * @param whole the career a {@link #forUser} view was made of
     * @param seen  that view, as something has changed it
     * @return the whole career with the change: the women's competition, market and sides outside the pyramid from
     * the view, and everything else as the view has it
     */
    public static Career fromUser(Career whole, Career seen) {
        if (forUser(whole) == whole) {
            return seen;
        }
        Women women = new Women(seen.competition(), WomensWinter.kept(seen.market()), seen.world().amateurRosters());
        return seen.withMarket(whole.market()).withCompetition(whole.competition()).withWorld(whole.world())
                .withWomen(women);
    }

    /**
     * @return the division every side plays in, men's and women's, by side id: the job market's clubs
     */
    public static Map<Integer, Division> everySide(Career career) {
        Map<Integer, Division> sides = new HashMap<>(career.competition().divisions());
        sides.putAll(career.women().divisions());
        return sides;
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
        // The men's fixtures are made first, and a women's fixture gives way to them where the two share a ground
        List<Fixture> fixtures = SharedGrounds.arranged(SCHEDULER.schedule(career.season(), members,
                new Clubs(repository, view(career)).rivalries(), competition.lastFourDay(),
                competition.nextFixtureId(), Streams.of(career.seed(), Purpose.WOMEN, career.season(), SCHEDULE)),
                career.competition().fixtures());
        // Each woman starts the season as the men do, in a form of her own
        RandomGenerator form = Streams.of(career.seed(), Purpose.WOMEN, career.season(), FORM);
        Map<Integer, PlayerCondition> conditions = new HashMap<>(career.squads().conditions());
        women.players().map(LeaguePlayer::id).sorted()
                .forEach(id -> conditions.put(id, PlayerCondition.atStartOfSeason(form)));
        return career.withSquads(career.squads().withConditions(conditions))
                .withWomen(new Women(competition.withFixtures(fixtures)
                        .withNextFixtureId(competition.nextFixtureId() + fixtures.size()), women.market(),
                        women.outside()));
    }

    /**
     * The women's business of the career's week, done before anyone plays, men included, so that deciding the week
     * ahead comes to it too: the market's ({@link WomensWinter#business}) and the cup's draw.
     */
    static Career prepare(Career career, ClubRepository repository, YoungPlayers players) {
        return drawCup(WomensWinter.business(career, career.week(), repository, players));
    }

    /**
     * Plays the women's fixtures of the career's week, day by day as the men's are, and keeps their players'
     * conditions and records with the men's, as both are by player id. The career must have been {@link #prepare}d.
     *
     * @param decided those of the week's women's fixtures played ahead, which are taken as they are
     */
    static Career play(Career career, ClubRepository repository, FixtureSimulator simulator,
                       Matchmaking.ClubChoicesFor choices, List<DecidedFixture> decided) {
        List<Fixture> fixtures = fixtures(career);
        if (fixtures.isEmpty()) {
            return career;
        }
        Map<Long, DecidedFixture> prepared = new HashMap<>();
        decided.forEach(d -> prepared.put(d.result().fixtureId(), d));
        Playing playing = new Playing(career, repository, choices);
        Map<Integer, PlayerCondition> conditions = new HashMap<>(career.squads().conditions());
        Map<Integer, CareerRecord> records = new HashMap<>(career.squads().records());
        Map<Integer, List<Accolade>> accolades = career.squads().accolades();
        // Those decided ahead are put back in the order they'd have been in had the whole week been played now
        Set<Long> ahead = prepared.keySet();
        List<FixtureResult> results = new ArrayList<>(career.women().competition().results().stream()
                .filter(r -> !ahead.contains(r.fixtureId())).toList());
        Map<Long, FixtureResult> full = new HashMap<>();
        for (List<Fixture> day : days(fixtures)) {
            List<Fixture> todo = day.stream().filter(f -> !prepared.containsKey(f.id())).toList();
            Map<Long, PlayedFixture> played = playing.play(todo, conditions, simulator);
            for (Fixture fixture : day) {
                PlayedFixture now = played.get(fixture.id());
                DecidedFixture fixed = now == null ? prepared.get(fixture.id())
                        : new DecidedFixture(now.result(), now.injured());
                playing.after(conditions, fixture, fixed);
                records = new HashMap<>(CareerRecord.after(records, fixture, fixed.result()));
                accolades = Accolade.after(accolades, fixture, fixed.result());
                full.put(fixture.id(), fixed.result());
                results.add(fixed.result().slim());
            }
        }
        Women women = career.women();
        Competition competition = settleCup(women.competition().withResults(results), fixtures);
        Career played = Records.after(career, fixtures, full)
                .withSquads(career.squads().withConditions(conditions).withRecords(records)
                        .withAccolades(accolades))
                .withWomen(new Women(competition, women.market(), women.outside()));
        return DressingRooms.afterFixtures(played, repository, fixtures, full, career.squads().desk().picks());
    }

    /**
     * Plays what of the career's women's fixtures this week doesn't wait on the given fixtures, as
     * {@code Weekly.decideAhead} does the men's, so that {@link #play} comes to the same week. A side that has played
     * earlier in the week in a fixture that waits has its later ones wait too. The career must have been
     * {@link #prepare}d.
     *
     * @param waiting   the ids of the fixtures whose results aren't known yet
     * @param cancelled asked before each day's play whether to give up
     * @return the fixtures decided, in the order they're played, or none if cancelled
     */
    static List<DecidedFixture> decideAhead(Career career, ClubRepository repository, FixtureSimulator simulator,
                                            Matchmaking.ClubChoicesFor choices, Set<Long> waiting,
                                            BooleanSupplier cancelled) {
        List<Fixture> fixtures = fixtures(career);
        if (fixtures.isEmpty()) {
            return List.of();
        }
        Playing playing = new Playing(career, repository, choices);
        Map<Integer, PlayerCondition> conditions = new HashMap<>(career.squads().conditions());
        Set<Integer> unsettled = new HashSet<>();
        List<DecidedFixture> decided = new ArrayList<>();
        for (List<Fixture> day : days(fixtures)) {
            if (cancelled.getAsBoolean()) {
                return List.of();
            }
            List<Fixture> todo = day.stream().filter(f -> !waiting.contains(f.id())
                    && !unsettled.contains(f.homeClubId()) && !unsettled.contains(f.awayClubId())).toList();
            Map<Long, PlayedFixture> played = playing.play(todo, conditions, simulator);
            for (Fixture fixture : day) {
                PlayedFixture now = played.get(fixture.id());
                if (now == null) {
                    unsettled.add(fixture.homeClubId());
                    unsettled.add(fixture.awayClubId());
                    continue;
                }
                DecidedFixture fixed = new DecidedFixture(now.result(), now.injured());
                decided.add(fixed);
                playing.after(conditions, fixture, fixed);
            }
        }
        return decided;
    }

    /**
     * @return where each of the pyramid's women's sides starts a career founded with the seed, by side id
     */
    public static Map<Integer, Division> startingSides(ClubRepository repository, long seed, int firstSeason) {
        return WomensSides.history(repository, seed, firstSeason).startingDivisions();
    }

    /**
     * @return whether the fixture is a women's, by its id
     */
    public static boolean isWomens(long fixtureId) {
        return fixtureId >= Women.FIRST_FIXTURE_ID;
    }

    private static List<Fixture> fixtures(Career career) {
        int week = career.week();
        return career.women().competition().fixtures().stream().filter(f -> f.week() == week)
                .sorted(Comparator.comparingLong(Fixture::id)).toList();
    }

    private static Collection<List<Fixture>> days(List<Fixture> fixtures) {
        return new TreeMap<>(fixtures.stream().collect(Collectors.groupingBy(SeasonDays::start))).values();
    }

    /**
     * What playing the women's fixtures of a week needs, made once for it: the sides' picks, the players, and each
     * side's physio, which is its club's.
     */
    private static final class Playing {
        private final Career career;
        private final Matchmaking matchmaking;
        private final Map<Integer, LeaguePlayer> everyone = new HashMap<>();
        private final Map<Integer, Long> medical = new HashMap<>();
        private final Map<Integer, Double> shares = new HashMap<>();

        Playing(Career career, ClubRepository repository, Matchmaking.ClubChoicesFor choices) {
            this.career = career;
            Career view = view(career);
            matchmaking = new Matchmaking(view, new Clubs(repository, view),
                    MarketBook.open(view.market(), career.week()), choices);
            view.market().players().forEach(p -> everyone.put(p.id(), p));
            career.women().outside().forEach(r -> r.players().forEach(p -> everyone.put(p.id(), p)));
            view.competition().divisions().forEach((side, division) -> {
                var staff = career.money().staff().get(ClubIds.clubOf(side));
                if (staff != null) {
                    medical.put(side, staff.medical());
                    shares.put(side, staff.medicalShare(division));
                }
            });
        }

        Map<Long, PlayedFixture> play(List<Fixture> fixtures, Map<Integer, PlayerCondition> conditions,
                                      FixtureSimulator simulator) {
            List<PlayedFixture> played = simulator.playAll(fixtures.stream()
                    .map(f -> matchmaking.setup(f, conditions)).toList());
            Map<Long, PlayedFixture> byId = new HashMap<>();
            for (int i = 0; i < fixtures.size(); i++) {
                byId.put(fixtures.get(i).id(), played.get(i));
            }
            return byId;
        }

        /**
         * Carries a fixture into its players' conditions, injuries included, each fixture's drawn from a generator of
         * its own so that they don't depend on which others have been played.
         */
        void after(Map<Integer, PlayerCondition> conditions, Fixture fixture, DecidedFixture played) {
            Map<Integer, PlayerCondition> after = AfterFixture.conditions(conditions, everyone, fixture,
                    played.result(), shares);
            after = Injuries.ON.afterFixture(after, everyone, played.result(), played.injured(), medical,
                    Streams.of(career.seed(), Purpose.INJURIES, career.season(), fixture.week(), fixture.id()));
            conditions.clear();
            conditions.putAll(after);
        }
    }

    // The Women's Cup

    /**
     * Draws the Women's Cup's round of the career's week, if there is one. Every side outside the pyramid and the
     * amateurs start in the first qualifying round, the regional leagues join in the first round, the Championship in
     * the second and the Premier Division in the third, so that 32 are left for it, as in the men's cup.
     */
    static Career drawCup(Career career) {
        Women women = career.women();
        CupState cup = women.competition().cup();
        if (women.divisions().isEmpty() || cup.drawn() != null || cup.over()) {
            return career;
        }
        CupRound round = CupRound.of(cup.nextRound());
        if (SeasonCalendar.cupWeek(round) != career.week()) {
            return career;
        }
        List<Integer> entrants = new ArrayList<>(round == CupRound.FIRST_QUALIFYING
                ? women.outside().stream().map(ClubRoster::clubId).sorted().toList() : cup.through());
        women.competition().members().forEach((division, sides) -> {
            if (division.category() == Category.WOMEN && joining(division) == round) {
                entrants.addAll(sides);
            }
        });
        Competition competition = women.competition();
        CupRoundDraw draw = CUP.draw(round, survivors(round, entrants.size()), career.season(), entrants,
                competition.nextFixtureId(), Streams.of(career.seed(), Purpose.WOMEN, career.season(), CUP_DRAW,
                        career.week()));
        List<Fixture> fixtures = new ArrayList<>(competition.fixtures());
        fixtures.addAll(draw.ties());
        return career.withWomen(new Women(competition.withFixtures(fixtures)
                .withNextFixtureId(competition.nextFixtureId() + draw.ties().size())
                .withCup(new CupState(cup.nextRound(), cup.through(), draw, cup.reached(), 0)), women.market(),
                women.outside()));
    }

    /**
     * @return the round a women's division joins the cup in
     */
    static CupRound joining(Division division) {
        return switch (division.standing()) {
            case ONE -> CupRound.THIRD;
            case TWO -> CupRound.SECOND;
            default -> CupRound.FIRST;
        };
    }

    /**
     * @return how many of the round's entrants go through: half of the qualifiers, and then as many as make the field
     * for the next round's joiners up to the men's cup's numbers, so that the third round has 32 and the rounds from
     * there on are the men's. Where too few are entered for that, as many as can be
     */
    static int survivors(CupRound round, int entrants) {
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
     * Settles the cup's round if it was played among the fixtures.
     */
    private static Competition settleCup(Competition competition, List<Fixture> played) {
        CupState cup = competition.cup();
        CupRoundDraw drawn = cup.drawn();
        if (drawn == null || drawn.ties().stream().noneMatch(played::contains)) {
            return competition;
        }
        List<FixtureResult> results = competition.results().stream()
                .filter(r -> drawn.ties().stream().anyMatch(t -> t.id() == r.fixtureId())).toList();
        List<Integer> through = drawn.winners(results);
        Map<Integer, Integer> reached = new HashMap<>(cup.reached());
        for (Fixture tie : drawn.ties()) {
            reached.merge(tie.homeClubId(), drawn.round().number(), Math::max);
            reached.merge(tie.awayClubId(), drawn.round().number(), Math::max);
        }
        drawn.byes().forEach(side -> reached.merge(side, drawn.round().number(), Math::max));
        int winner = drawn.round() == CupRound.FINAL ? through.getFirst() : 0;
        return competition.withCup(new CupState(drawn.round().number() + 1, through, null, reached, winner));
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
        honours.add(new Honour(career.season(), champions, competition.cup().winner(), movement.moves()));
        List<Fixture> fourDay = competition.fixtures().stream()
                .filter(f -> !f.isCup() && f.format() == CompetitionFormat.FOUR_DAY).toList();
        // A side that went into administration late on starts the next season down
        Competition next = new Competition(divisions, List.of(), List.of(), competition.deductions().stream()
                .filter(d -> d.season() > career.season()).toList(), CupState.start(), fourDay,
                competition.nextFixtureId(), honours, competition.rivalries());
        Career ended = WomensMoney.prizes(career.withWomen(new Women(next, women.market(), women.outside())), tables,
                movement.moves());
        return honoured(ended, champions.values(), competition.cup().winner());
    }

    /**
     * Lifts the following of the clubs whose women's sides won a title or the cup, as a men's honour does. An amateur
     * side's club has no following to lift.
     *
     * @param champions the sides that won their divisions
     * @param cupWinner the side that won the cup, or 0 if none did
     */
    static Career honoured(Career career, Collection<Integer> champions, int cupWinner) {
        int cupClub = ClubIds.clubOf(cupWinner);
        return RolloverMoney.honoured(career, champions.stream().map(ClubIds::clubOf).toList(),
                cupWinner != 0 && cupClub < ClubIds.FIRST_AMATEUR ? cupClub : 0);
    }
}
