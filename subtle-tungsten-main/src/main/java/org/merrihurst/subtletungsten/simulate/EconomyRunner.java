package org.merrihurst.subtletungsten.simulate;

import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.career.UserEvents;
import org.merrihurst.subtletungsten.league.cricket.CricketGrounds;
import org.merrihurst.subtletungsten.league.cricket.CricketTable;
import org.jooq.CloseableDSLContext;
import org.jooq.impl.DSL;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.career.Advance;
import org.merrihurst.career.CareerEngine;
import org.merrihurst.career.choices.ComputerChoices;
import org.merrihurst.career.Decision;
import org.merrihurst.career.honours.Honour;
import org.merrihurst.career.MoneyObserver;
import org.merrihurst.subtletungsten.league.cricket.history.PreHistoryBeginnings;
import org.merrihurst.career.choices.UserClubChoices;
import org.merrihurst.career.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.cricket.PointsSystem;
import org.merrihurst.career.competition.SeasonCalendar;
import org.merrihurst.career.competition.Standing;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketAthletes;
import org.merrihurst.subtletungsten.league.cricket.CricketEvents;
import org.merrihurst.subtletungsten.league.cricket.CricketLineUp;
import org.merrihurst.subtletungsten.league.cricket.CricketSport;
import org.merrihurst.subtletungsten.league.cricket.MatchDayTakings;
import org.merrihurst.subtletungsten.league.cricket.FixtureSimulator;
import org.merrihurst.career.finance.Administration;
import org.merrihurst.career.finance.LedgerCategory;
import org.merrihurst.career.finance.LedgerLine;
import org.merrihurst.career.finance.LedgerEntry;
import org.merrihurst.subtletungsten.league.cricket.history.PreHistory;
import org.merrihurst.career.market.MarketBook;
import org.merrihurst.career.market.PlayerValuation;
import org.merrihurst.career.competition.ClubMove;
import org.merrihurst.career.world.ClubIds;
import org.merrihurst.career.world.PlayerGenerator;
import org.merrihurst.career.world.WorldGenerator;
import org.merrihurst.career.world.YoungPlayers;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Contract;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.IntStream;

/**
 * Plays careers headless with computer managers everywhere, and prints the {@link EconomyReport}. Run it with
 * {@code [seasons [careers]]}; it defaults to 20 seasons of 4 careers. Careers are independent, each from its own seed,
 * so they play in parallel and the report is the same whatever order they finish in.
 */
public final class EconomyRunner {

    static final int DEFAULT_SEASONS = 20;
    static final int DEFAULT_CAREERS = 4;
    private static final long FIRST_SEED = 1000;
    /** The club a headless career is founded at, by its id in {@code clubs.sql}, which never changes. */
    static final int KENT = 18;

    /**
     * What a club's ledger counts as earned, as opposed to borrowed or got by selling a player.
     */
    private static final Set<LedgerCategory> OPERATING_INCOME = EnumSet.of(LedgerCategory.GATE,
            LedgerCategory.MEMBERSHIP, LedgerCategory.CENTRAL, LedgerCategory.GROUNDS_GRANT, LedgerCategory.MERIT,
            LedgerCategory.PRIZE, LedgerCategory.PARACHUTE, LedgerCategory.SPONSORSHIP, LedgerCategory.SPONSOR_BONUS,
            LedgerCategory.HOSPITALITY, LedgerCategory.CATERING, LedgerCategory.MERCHANDISE, LedgerCategory.CUP_PRIZE,
            LedgerCategory.CUP_GATE);

    /**
     * Money that isn't earned or spent on running the club: what a club borrows, repays, or gets for selling a player
     * or losing its manager, and what its owners take out.
     */
    private static final Set<LedgerCategory> EXCLUDED_FROM_NET = EnumSet.of(LedgerCategory.BORROWING,
            LedgerCategory.LOAN_REPAYMENT, LedgerCategory.LOAN_INTEREST, LedgerCategory.TRANSFER_FEE_IN, LedgerCategory.TRANSFER_FEE_OUT,
            LedgerCategory.LOAN_FEE_IN, LedgerCategory.LOAN_FEE_OUT, LedgerCategory.BUILDING,
            LedgerCategory.MANAGER_COMPENSATION_IN, LedgerCategory.MANAGER_COMPENSATION_OUT, LedgerCategory.DIVIDEND);

    private EconomyRunner() {
    }

    public static void main(String[] args) {
        int seasons = args.length > 0 ? Integer.parseInt(args[0]) : DEFAULT_SEASONS;
        int careers = args.length > 1 ? Integer.parseInt(args[1]) : DEFAULT_CAREERS;
        System.out.print(run(seasons, careers).render());
    }

    static EconomyReport run(int seasons, int careers) {
        CareerEngine engine = engine();
        return new EconomyReport(IntStream.range(0, careers).parallel()
                .mapToObj(i -> play(engine, FIRST_SEED + i, seasons)).toList());
    }

    static CareerEngine engine() {
        ClubRepository clubs;
        try (CloseableDSLContext create = DSL.using("jdbc:sqlite::resource:db/static-data.db?open_mode=1")) {
            clubs = new ClubRepository(create);
        }
        PlayerGenerator players = new PlayerGenerator(CricketAthletes.INSTANCE);
        ComputerChoices computer = new ComputerChoices(clubs, CricketLineUp.INSTANCE);
        FixtureSimulator simulator = new FixtureSimulator(new RainForecast());
        return new CareerEngine(clubs, new YoungPlayers(players), CricketSport.SPORT,
                new WorldGenerator(players, CricketGrounds.INSTANCE),
                new CricketEvents(simulator), new MatchDayTakings(clubs, simulator),
                new PreHistoryBeginnings(new PreHistory(players), clubs),
                computer, new UserClubChoices(computer));
    }

    /**
     * What the weeks' ledgers showed, which a computer club's doesn't keep.
     */
    private static final class Ledgers implements MoneyObserver {
        final Map<Integer, Map<Integer, Map<LedgerLine, Long>>> bySeason = new HashMap<>();
        /** The women's sides' lines, by their club, and every line of a town club, which has only a women's side. */
        final Map<Integer, Map<Integer, Map<LedgerLine, Long>>> womenBySeason = new HashMap<>();
        final Map<Integer, Integer> feeCounts = new HashMap<>();
        final Map<Integer, Integer> lastSeen = new HashMap<>();
        final Set<String> administrations = new HashSet<>();

        @Override
        public void weekSettled(int season, int week, org.merrihurst.career.Money money) {
            money.finances().forEach((club, finances) -> {
                int seen = lastSeen.getOrDefault(club, 0);
                int newest = seen;
                for (LedgerEntry entry : finances.ledger().entries()) {
                    int when = entry.season() * 100 + entry.week();
                    if (when <= seen) {
                        continue;
                    }
                    newest = Math.max(newest, when);
                    boolean women = entry.side() == Category.WOMEN
                            || ClubIds.isTown(club);
                    (women ? womenBySeason : bySeason).computeIfAbsent(entry.season(), _ -> new HashMap<>())
                            .computeIfAbsent(club, _ -> new TreeMap<>(LedgerLine.ORDER))
                            .merge(entry.category(), entry.amount(), Long::sum);
                    if (entry.category() == LedgerCategory.TRANSFER_FEE_IN) {
                        feeCounts.merge(entry.season(), 1, Integer::sum);
                    }
                }
                lastSeen.put(club, newest);
                Administration administration = finances.administration();
                if (administration != null) {
                    if (administrations.add(club + "/" + administration.season()) && System.getProperty("econ.debug") != null) {
                        System.err.println("ADMIN club " + club + " season " + administration.season() + " week "
                                + administration.week() + " balance " + finances.balance() + " loans "
                                + finances.debt() + " " + bySeason.getOrDefault(administration.season(), Map.of())
                                .getOrDefault(club, Map.of()));
                    }
                }
            });
        }

        long total(int season, LedgerCategory category) {
            return bySeason.getOrDefault(season, Map.of()).values().stream()
                    .mapToLong(m -> m.getOrDefault(category, 0L)).sum();
        }
    }

    /**
     * What was seen of a season before the next one's ledgers could finish it.
     */
    private record Seen(int season, double meanWage, Map<Integer, Division> divisions, Map<Integer, Division> women,
                        EconomyReport.Shares shares, Honour honour, int loans, double headroom,
                        Map<Integer, Double> popularity, Map<Integer, Long> balances, Map<Integer, Integer> capacities,
                        Map<Integer, Long> bestPaid, UserSeen user) {
    }

    /**
     * What was seen of the user's club at a season's end, before its ledger was finished.
     */
    private record UserSeen(int clubId, Division division, long balance, long wageBudget, long wageBill,
                            int players) {
    }

    /**
     * Plays one career for the seasons asked, and a season over so that the last one's off-season is in its ledgers.
     */
    public static EconomyReport.Career play(CareerEngine base, long seed, int seasons) {
        Ledgers ledgers = new Ledgers();
        CareerEngine engine = base.observing(ledgers);
        org.merrihurst.career.Career career = engine.found("Economy", OptionalInt.of(KENT), seed);
        List<Seen> seen = new ArrayList<>();
        FreeAgents freeAgents = new FreeAgents();
        // The season's last week, and the career before it, which the season is reported from once it has rolled over:
        // a tick may hold the season's end for the hub to show the user's last matches, and end it at the next
        List<FixtureResult> lastWeek = List.of();
        org.merrihurst.career.Career beforeLastWeek = career;
        while (seen.size() < seasons + 1) {
            org.merrihurst.career.Career before = career;
            freeAgents.windowOpens(before);
            Advance advance = engine.advance(career, UserEvents.NONE, 1);
            career = advance.career();
            if (advance.decision() instanceof Decision.OwnFixture own) {
                career = engine.simulateOwn(career, own.fixture().id());
            }
            freeAgents.signed(before, career);
            // A tick from the last week that didn't stop for the user's fixture is the one that played it
            if (!(advance.decision() instanceof Decision.OwnFixture) && before.week() == SeasonCalendar.WEEKS) {
                lastWeek = advance.played().stream().map(Advance.Result::result).toList();
                beforeLastWeek = before;
            }
            if (career.season() != before.season()) {
                // The season has rolled over, which has its honours
                seen.add(new Seen(beforeLastWeek.season(), meanWage(beforeLastWeek),
                        beforeLastWeek.competition().divisions(), beforeLastWeek.women().divisions(),
                        shares(beforeLastWeek, lastWeek),
                        career.competition().honours().getLast(), beforeLastWeek.market().loans().size(),
                        headroom(beforeLastWeek), popularity(beforeLastWeek), balances(career),
                        capacities(career), bestPaid(beforeLastWeek), user(beforeLastWeek, career)));
            }
        }
        List<EconomyReport.Season> played = new ArrayList<>();
        List<EconomyReport.UserClub> user = new ArrayList<>();
        for (int i = 0; i < seasons; i++) {
            played.add(season(seen.get(i), i + 1, ledgers, freeAgents.of(seen.get(i).season())));
            UserSeen club = seen.get(i).user();
            if (club != null) {
                Map<LedgerLine, Long> lines = ledgers.bySeason.getOrDefault(seen.get(i).season(), Map.of())
                        .getOrDefault(club.clubId(), Map.of());
                user.add(new EconomyReport.UserClub(club.division(), club.balance(),
                        lines.entrySet().stream().filter(e -> OPERATING_INCOME.contains(e.getKey()))
                                .mapToLong(Map.Entry::getValue).sum(),
                        -lines.getOrDefault(LedgerCategory.WAGES, 0L),
                        lines.entrySet().stream().filter(e -> !EXCLUDED_FROM_NET.contains(e.getKey()))
                                .mapToLong(Map.Entry::getValue).sum(),
                        club.wageBudget(), club.wageBill(), club.players()));
            }
        }
        return new EconomyReport.Career(seed, played, user);
    }

    /**
     * @param end   the career in the season's last week, whose market still holds the season's budgets
     * @param after the career once the season has rolled over, whose balances are after the winter
     * @return the user's club as the season left it, or null if there's none
     */
    private static UserSeen user(org.merrihurst.career.Career end, org.merrihurst.career.Career after) {
        if (end.userClub().isEmpty()) {
            return null;
        }
        int club = end.userClub().getAsInt();
        Division division = end.competition().divisions().get(club);
        var state = end.market().clubs().stream().filter(c -> c.clubId() == club).findFirst();
        var finances = after.money().finances().get(club);
        if (division == null || state.isEmpty() || finances == null) {
            return null;
        }
        List<Contract> contracts = end.market().contracts().stream().filter(c -> c.clubId() == club).toList();
        return new UserSeen(club, division, finances.balance(), state.get().wageBudget(),
                contracts.stream().mapToLong(Contract::annualWage).sum(), contracts.size());
    }

    private static Map<Integer, Long> balances(org.merrihurst.career.Career career) {
        Map<Integer, Long> balances = new HashMap<>();
        career.money().finances().forEach((club, finances) -> balances.put(club, finances.balance()));
        return balances;
    }

    /**
     * @return each club's highest wage, which says what the best players cost
     */
    private static Map<Integer, Long> bestPaid(org.merrihurst.career.Career career) {
        Map<Integer, Long> best = new HashMap<>();
        career.market().contracts().forEach(c -> best.merge(c.clubId(), c.annualWage(), Math::max));
        return best;
    }

    private static Map<Integer, Integer> capacities(org.merrihurst.career.Career career) {
        Map<Integer, Integer> capacities = new HashMap<>();
        career.money().stadiums().forEach((club, stadium) -> capacities.put(club, stadium.ground().capacity()));
        return capacities;
    }

    private static Map<Integer, Double> popularity(org.merrihurst.career.Career career) {
        Map<Integer, Double> scores = new HashMap<>();
        career.money().popularity().forEach((club, popularity) -> scores.put(club, popularity.score()));
        return scores;
    }

    /**
     * @return the share of full-time clubs whose wage bill is within the budget the board gave the market
     */
    private static double headroom(org.merrihurst.career.Career career) {
        Map<Integer, Long> bills = new HashMap<>();
        career.market().contracts().forEach(c -> bills.merge(c.clubId(), c.annualWage(), Long::sum));
        var clubs = career.market().clubs().stream().filter(c -> c.division().professional()).toList();
        return clubs.isEmpty() ? 0 : clubs.stream().filter(c -> bills.getOrDefault(c.clubId(), 0L) <= c.wageBudget())
                .count() / (double) clubs.size();
    }

    private static double meanWage(org.merrihurst.career.Career career) {
        return career.market().contracts().stream().filter(c -> c.fullTime()).mapToLong(Contract::annualWage)
                .average().orElse(0);
    }

    /**
     * Each division's table by format, at the end of a season whose last week's results aren't in the career yet.
     */
    private static EconomyReport.Shares shares(org.merrihurst.career.Career career,
                                               List<FixtureResult> lastWeek) {
        List<FixtureResult> results = new ArrayList<>(career.competition().results());
        results.addAll(lastWeek);
        List<EconomyReport.Shares> shares = new ArrayList<>();
        career.competition().members(career.sport().pyramid()).forEach((division, members) -> {
            if (members.size() < 2) {
                return;
            }
            Map<Integer, double[]> points = new HashMap<>();
            members.forEach(club -> points.put(club, new double[3]));
            for (CompetitionFormat format : CricketFormats.ALL) {
                List<Fixture> fixtures = career.competition().fixtures().stream()
                        .filter(f -> f.format() == format).toList();
                LeagueTable table = LeagueTable.of(division, members, fixtures, results, List.of(),
                        PointsSystem.STANDARD, CricketTable.RULES, new java.util.Random(0));
                for (Standing standing : table.standings()) {
                    points.get(standing.clubId())[format.rank()] = standing.points();
                }
            }
            shares.add(EconomyReport.sharesOf(points.values().stream()
                    .map(p -> new EconomyReport.FormatPoints(p[CricketFormats.FOUR_DAY.rank()],
                            p[CricketFormats.ONE_DAY.rank()], p[CricketFormats.T20.rank()])).toList()));
        });
        return EconomyReport.average(shares);
    }

    /**
     * What the free-agent market held when the user's windows opened, and who the computer clubs signed from it. A
     * free signing is seen as a player who joins a computer club from no contract, or from one that has run out.
     */
    private static final class FreeAgents {
        final Map<Integer, int[]> pools = new HashMap<>();
        final Map<Integer, Integer> signings = new HashMap<>();
        final Map<Integer, Integer> beforeLooking = new HashMap<>();
        final Map<Integer, Set<Integer>> signingClubs = new HashMap<>();
        final Map<Integer, Integer> computerClubs = new HashMap<>();

        void windowOpens(org.merrihurst.career.Career career) {
            int slot = career.week() == 0 ? 0 : career.week() == 12 ? 1 : -1;
            if (slot < 0) {
                return;
            }
            MarketBook book = MarketBook.open(career.market(), career.sport().squads(), career.week());
            int[] pool = pools.computeIfAbsent(career.season(), _ -> new int[3]);
            pool[slot] = atLeast(book, CountyPyramid.FOUR);
            if (slot == 0) {
                pool[2] = atLeast(book, CountyPyramid.TWO);
            }
            computerClubs.put(career.season(), (int) career.market().clubs().stream()
                    .filter(c -> !career.userClubs().contains(c.clubId())).count());
        }

        /**
         * @return the free agents at least as good as a typical player in the division
         */
        private static int atLeast(MarketBook book, Division division) {
            double typical = book.typicalAbility(division);
            return (int) book.freeAgents().stream().filter(p -> PlayerValuation.ability(p) >= typical).count();
        }

        void signed(org.merrihurst.career.Career before,
                    org.merrihurst.career.Career after) {
            Map<Integer, Contract> was = new HashMap<>();
            before.market().contracts().forEach(c -> was.put(c.playerId(), c));
            Set<Integer> known = new HashSet<>();
            before.market().players().forEach(p -> known.add(p.id()));
            int season = after.market().season();
            for (Contract contract : after.market().contracts()) {
                Contract old = was.get(contract.playerId());
                boolean free = old == null || old.expirySeason() < season && old.clubId() != contract.clubId();
                if (free && known.contains(contract.playerId()) && !after.userClubs().contains(contract.clubId())) {
                    signings.merge(after.season(), 1, Integer::sum);
                    if (before.season() != after.season()) {
                        // The turn of the year, whose pre-season business is done before the user sees the market
                        beforeLooking.merge(after.season(), 1, Integer::sum);
                    }
                    signingClubs.computeIfAbsent(after.season(), _ -> new HashSet<>()).add(contract.clubId());
                }
            }
        }

        EconomyReport.FreeAgency of(int season) {
            int[] pool = pools.getOrDefault(season, new int[3]);
            return new EconomyReport.FreeAgency(pool[0], pool[1], pool[2], signings.getOrDefault(season, 0),
                    beforeLooking.getOrDefault(season, 0),
                    signingClubs.getOrDefault(season, Set.of()).size(), computerClubs.getOrDefault(season, 0));
        }
    }

    /**
     * @return a club's mean takings in a season from some of the ledger's categories
     */
    private static double mean(List<Integer> members, Map<Integer, Map<LedgerLine, Long>> ledger,
                               LedgerCategory... categories) {
        return members.stream().mapToDouble(c -> {
            Map<LedgerLine, Long> lines = ledger.getOrDefault(c, Map.of());
            return java.util.Arrays.stream(categories).mapToLong(k -> lines.getOrDefault(k, 0L)).sum();
        }).average().orElse(0);
    }

    private static EconomyReport.Season season(Seen seen, int number, Ledgers ledgers,
                                               EconomyReport.FreeAgency freeAgency) {
        Map<Division, List<Integer>> clubs = new TreeMap<>();
        seen.divisions().forEach((club, division) ->
                clubs.computeIfAbsent(division, _ -> new ArrayList<>()).add(club));
        Map<Division, Double> income = new TreeMap<>();
        Map<Division, Double> wages = new TreeMap<>();
        Map<Division, Double> net = new TreeMap<>();
        Map<Division, EconomyReport.Spread> spread = new TreeMap<>();
        Map<Division, EconomyReport.Sources> sources = new TreeMap<>();
        Map<Integer, Map<LedgerLine, Long>> ledger = ledgers.bySeason.getOrDefault(seen.season(), Map.of());
        clubs.forEach((division, members) -> {
            if (!division.professional()) {
                return;
            }
            net.put(division, members.stream().mapToDouble(c -> ledger.getOrDefault(c, Map.of()).entrySet().stream()
                    .filter(e -> !EXCLUDED_FROM_NET.contains(e.getKey())).mapToLong(Map.Entry::getValue).sum())
                    .average().orElse(0));
            income.put(division, members.stream().mapToDouble(c -> ledger.getOrDefault(c, Map.of()).entrySet().stream()
                    .filter(e -> OPERATING_INCOME.contains(e.getKey())).mapToLong(Map.Entry::getValue).sum())
                    .average().orElse(0));
            wages.put(division, -members.stream().mapToDouble(c -> ledger.getOrDefault(c, Map.of())
                    .getOrDefault(LedgerCategory.WAGES, 0L)).average().orElse(0));
            spread.put(division, new EconomyReport.Spread(
                    EconomyReport.Spread.of(members.stream().map(c -> (double) ledger.getOrDefault(c, Map.of())
                            .entrySet().stream().filter(e -> OPERATING_INCOME.contains(e.getKey()))
                            .mapToLong(Map.Entry::getValue).sum()).toList()),
                    EconomyReport.Spread.of(members.stream().map(c -> (double) -ledger.getOrDefault(c, Map.of())
                            .getOrDefault(LedgerCategory.WAGES, 0L)).toList())));
            List<Double> liked = members.stream().map(c -> seen.popularity().getOrDefault(c, 50.0)).sorted().toList();
            int third = Math.max(1, liked.size() / 3);
            sources.put(division, new EconomyReport.Sources(
                    mean(members, ledger, LedgerCategory.GATE, LedgerCategory.MEMBERSHIP),
                    mean(members, ledger, LedgerCategory.CATERING, LedgerCategory.MERCHANDISE,
                            LedgerCategory.HOSPITALITY),
                    mean(members, ledger, LedgerCategory.SPONSORSHIP, LedgerCategory.SPONSOR_BONUS),
                    mean(members, ledger, LedgerCategory.CENTRAL, LedgerCategory.GROUNDS_GRANT),
                    liked.subList(0, third).stream().mapToDouble(Double::doubleValue).average().orElse(0),
                    liked.subList(liked.size() - third, liked.size()).stream().mapToDouble(Double::doubleValue)
                            .average().orElse(0)));
        });
        int fees = ledgers.feeCounts.getOrDefault(seen.season(), 0);
        Map<Division, EconomyReport.Holdings> holdings = new TreeMap<>();
        clubs.forEach((division, members) -> {
            if (!division.professional() || members.isEmpty()) {
                return;
            }
            List<Long> balances = members.stream().map(c -> seen.balances().getOrDefault(c, 0L)).sorted().toList();
            List<Long> kept = members.stream().map(c -> seen.balances().getOrDefault(c, 0L)
                    - dividendsSoFar(ledgers, c, seen.season())).sorted().toList();
            holdings.put(division, new EconomyReport.Holdings(balances.get(balances.size() / 2), balances.getLast(),
                    members.stream().mapToInt(c -> seen.capacities().getOrDefault(c, 0)).average().orElse(0),
                    members.stream().mapToInt(c -> seen.capacities().getOrDefault(c, 0)).max().orElse(0),
                    -mean(members, ledger, LedgerCategory.BUILDING),
                    -mean(members, ledger, LedgerCategory.COACHING, LedgerCategory.MEDICAL, LedgerCategory.YOUTH,
                            LedgerCategory.GROUND_STAFF, LedgerCategory.GROUNDSPERSON),
                    members.stream().mapToLong(c -> seen.bestPaid().getOrDefault(c, 0L)).average().orElse(0),
                    members.stream().mapToLong(c -> seen.bestPaid().getOrDefault(c, 0L)).max().orElse(0),
                    -mean(members, ledger, LedgerCategory.DIVIDEND), kept.get(kept.size() / 2)));
        });
        Map<Division, EconomyReport.Books> women = womensBooks(seen,
                ledgers.womenBySeason.getOrDefault(seen.season(), Map.of()));
        Map<Division, Integer> under = new TreeMap<>();
        ledgers.administrations.stream().filter(a -> a.endsWith("/" + seen.season()))
                .map(a -> seen.divisions().get(Integer.parseInt(a.substring(0, a.indexOf('/')))))
                .filter(java.util.Objects::nonNull).forEach(d -> under.merge(d, 1, Integer::sum));
        Set<Integer> promoted = new HashSet<>();
        Set<Integer> relegated = new HashSet<>();
        for (ClubMove move : seen.honour().moves()) {
            switch (move.reason()) {
                case PROMOTED -> promoted.add(move.clubId());
                case RELEGATED -> relegated.add(move.clubId());
                case REGION_TRANSFER -> {
                }
            }
        }
        return new EconomyReport.Season(number, seen.meanWage(),
                fees == 0 ? 0 : (double) ledgers.total(seen.season(), LedgerCategory.TRANSFER_FEE_IN) / fees, fees,
                seen.loans(), seen.headroom(), freeAgency, income,
                wages, net, seen.shares(), under, seen.divisions().size(), seen.honour().champions(), promoted, relegated, spread,
                sources, women, holdings);
    }

    /**
     * @return what a club has paid its owners in the career up to the end of a season, as a ledger's sum: negative
     */
    private static long dividendsSoFar(Ledgers ledgers, int club, int season) {
        long paid = 0;
        for (var entry : ledgers.bySeason.entrySet()) {
            if (entry.getKey() <= season) {
                paid += entry.getValue().getOrDefault(club, Map.of()).getOrDefault(LedgerCategory.DIVIDEND, 0L);
            }
        }
        // A women's side's share is posted to its own lines, but the club's balance holds it too
        for (var entry : ledgers.womenBySeason.entrySet()) {
            if (entry.getKey() <= season) {
                paid += entry.getValue().getOrDefault(club, Map.of()).getOrDefault(LedgerCategory.DIVIDEND, 0L);
            }
        }
        return paid;
    }

    /**
     * @return a women's side's mean books in a season, by its division, from the women's lines of its club's ledger
     */
    private static Map<Division, EconomyReport.Books> womensBooks(Seen seen,
                                                                   Map<Integer, Map<LedgerLine, Long>> ledger) {
        Map<Division, List<Integer>> clubs = new TreeMap<>();
        seen.women().forEach((side, division) -> {
            int club = ClubIds.clubOf(side);
            if (club < ClubIds.FIRST_AMATEUR) {
                clubs.computeIfAbsent(division, _ -> new ArrayList<>()).add(club);
            }
        });
        Map<Division, EconomyReport.Books> books = new TreeMap<>();
        clubs.forEach((division, members) -> {
            List<Double> income = members.stream().map(c -> (double) sum(ledger, c,
                    OPERATING_INCOME::contains)).toList();
            List<Double> wages = members.stream().map(c -> (double) -ledger.getOrDefault(c, Map.of())
                    .getOrDefault(LedgerCategory.WAGES, 0L)).toList();
            double net = members.stream().mapToDouble(c -> sum(ledger, c, k -> !EXCLUDED_FROM_NET.contains(k)))
                    .average().orElse(0);
            books.put(division, new EconomyReport.Books(average(income), average(wages), net,
                    new EconomyReport.Spread(EconomyReport.Spread.of(income), EconomyReport.Spread.of(wages))));
        });
        return books;
    }

    private static long sum(Map<Integer, Map<LedgerLine, Long>> ledger, int club,
                            java.util.function.Predicate<LedgerLine> counted) {
        return ledger.getOrDefault(club, Map.of()).entrySet().stream().filter(e -> counted.test(e.getKey()))
                .mapToLong(Map.Entry::getValue).sum();
    }

    private static double average(List<Double> values) {
        return values.stream().mapToDouble(Double::doubleValue).average().orElse(0);
    }
}
