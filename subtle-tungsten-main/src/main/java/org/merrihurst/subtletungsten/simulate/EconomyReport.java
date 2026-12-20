package org.merrihurst.subtletungsten.simulate;

import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.Division;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;

/**
 * What many seasons of computer-managed careers say about the League's money, movement and points, set against the
 * targets in {@code docs/league.md}, so that tuning can be measured rather than guessed. Playing the seasons is
 * {@link EconomyRunner}'s job; this only reads what it saw.
 *
 * @param careers each career's seasons, in order
 */
public record EconomyReport(List<Career> careers) {

    /**
     * How far apart the first and last thirds of the seasons' mean wage, or fee, may be and still count as level.
     */
    static final double INFLATION_TOLERANCE = 0.25;
    /**
     * The first seasons, which are left out of the inflation checks because a career opens with clubs short of cash and a
     * market that hasn't settled, so fees start low and rise to their level.
     */
    static final int BURN_IN = 6;
    /**
     * The clubs of the four divisions, which are the ones with full-time players.
     */
    static final int PROFESSIONAL_CLUBS = 4 * 12;
    static final double MIN_MONEY_GAP = 5;
    static final double MAX_MONEY_GAP = 60;
    /**
     * The most administrations, as a share of the club-seasons played.
     */
    static final double MAX_ADMINISTRATION_RATE = 0.01;
    static final int MIN_BOUNCERS = 8;
    /**
     * Paid transfers in a season, and loans at its end, as a share of the professional clubs.
     */
    static final double MIN_TRANSFERS_PER_CLUB = 0.25;
    static final double MIN_LOANS_PER_CLUB = 0.1;
    static final double MIN_HEADROOM = 0.6;
    /**
     * The fewest free agents as good as a typical Division Three player that a window should open with, on average, so
     * that the user has someone to look at before the computer clubs have had their pick.
     */
    static final double MIN_FREE_AGENTS = 30;
    static final double MAX_TOP_TITLE_SHARE = 0.4;
    static final double FOUR_DAY_LOW = 0.50;
    static final double FOUR_DAY_HIGH = 0.60;
    static final double SHORT_FORMAT_LEAST = 0.15;

    public EconomyReport {
        careers = List.copyOf(careers);
    }

    /**
     * How much of the variation in a division's final points each format explains.
     */
    public record Shares(double fourDay, double oneDay, double t20) {
    }

    /**
     * One club's points from each format in a season.
     */
    public record FormatPoints(double fourDay, double oneDay, double t20) {
        double total() {
            return fourDay + oneDay + t20;
        }
    }

    /**
     * One season of one career.
     *
     * @param meanWage          the mean annual wage of a professional contract
     * @param meanFee           the mean transfer fee, or 0 if no club sold anyone
     * @param transfers         transfers for a fee, in the season
     * @param loans             players out on loan at the season's end
     * @param headroom          the share of professional clubs paying wages within their board's budget, which is
     *                          what lets them sign, borrow and bid
     * @param freeAgency        what the free-agent market held and who signed from it
     * @param income            a club's mean operating income, by division
     * @param wages             a club's mean wage bill, by division
     * @param net               a club's mean income less everything it spent, by division
     * @param shares            the points balance, averaged over the divisions
     * @param administrations   clubs that went under, by division
     * @param clubSeasons       the clubs that played
     * @param champions         each division's champion
     * @param promoted          the clubs that went up
     * @param relegated         the clubs that went down
     * @param spread            how far apart a division's richest and poorest clubs were, by division
     * @param sources           where a division's money came from, by division
     * @param women             a women's side's books, by its division, counted apart from its club's men's
     * @param holdings          what a division's clubs had banked and built at the season's end, by division
     */
    public record Season(int number, double meanWage, double meanFee, int transfers, int loans, double headroom,
                         FreeAgency freeAgency, Map<Division, Double> income,
                         Map<Division, Double> wages, Map<Division, Double> net, Shares shares,
                         Map<Division, Integer> administrations, int clubSeasons,
                         Map<Division, Integer> champions, Set<Integer> promoted, Set<Integer> relegated,
                         Map<Division, Spread> spread, Map<Division, Sources> sources, Map<Division, Books> women,
                         Map<Division, Holdings> holdings) {
        public Season {
            holdings = Map.copyOf(holdings);
            women = Map.copyOf(women);
            spread = Map.copyOf(spread);
            sources = Map.copyOf(sources);
            income = Map.copyOf(income);
            wages = Map.copyOf(wages);
            net = Map.copyOf(net);
            administrations = Map.copyOf(administrations);
            champions = Map.copyOf(champions);
            promoted = Set.copyOf(promoted);
            relegated = Set.copyOf(relegated);
        }
    }

    /**
     * How far apart a division's clubs were in a season: the mean of its top third over the mean of its bottom third.
     *
     * @param income operating income
     * @param wages  the wage bill
     */
    public record Spread(double income, double wages) {
        /**
         * @return the top third's mean over the bottom third's, or 0 when there are too few to tell
         */
        public static double of(List<Double> values) {
            List<Double> sorted = values.stream().sorted().toList();
            int third = sorted.size() / 3;
            if (third == 0) {
                return 0;
            }
            double bottom = sorted.subList(0, third).stream().mapToDouble(Double::doubleValue).average().orElse(0);
            double top = sorted.subList(sorted.size() - third, sorted.size()).stream()
                    .mapToDouble(Double::doubleValue).average().orElse(0);
            return bottom <= 0 ? 0 : top / bottom;
        }
    }

    /**
     * A division's sides' mean books in a season, from their own lines of their clubs' ledgers.
     *
     * @param income operating income
     * @param wages  the wage bill
     * @param net    income less everything spent, which for a side that shares its club's ground and staff is only
     *               what it spends itself
     */
    public record Books(double income, double wages, double net, Spread spread) {
    }

    /**
     * What a division's clubs had once a season's money year was over, after the winter, and what they spent in it on
     * their grounds and staff.
     *
     * @param medianBalance the middle club's bank balance
     * @param topBalance    the richest club's
     * @param meanCapacity  a club's mean ground capacity
     * @param topCapacity   the biggest ground's
     * @param building      a club's mean spending on building in the season
     * @param staff         a club's mean spending on coaching, medical, youth and ground staff and its groundsperson
     * @param bestPaid      a club's mean highest wage, at the season's end
     * @param topWage       the division's highest wage
     * @param dividends     a club's mean dividend to its owners in the season
     * @param keptBalance   the middle club's balance with every dividend it has paid in the career added back, which is
     *                      about what a club that did its business as the computer does would hold if its owners took
     *                      nothing, as the user's don't. It's the most such a club could hold, since a bigger balance
     *                      raises its board's budget and with it what the club spends on wages
     */
    public record Holdings(double medianBalance, double topBalance, double meanCapacity, double topCapacity,
                           double building, double staff, double bestPaid, double topWage, double dividends,
                           double keptBalance) {
    }

    /**
     * The user's club in a season. The runner makes no choices for it, so it does no business in the market, builds
     * nothing, keeps its staff at what they were and pays its owners nothing: the books of a user who leaves the money
     * alone.
     *
     * @param balance    after the winter
     * @param income     operating income
     * @param wages      the wage bill paid in the season
     * @param net        income less everything spent, as {@link Season#net} counts it
     * @param wageBudget the board's budget at the season's end
     * @param wageBill   the wages of its contracts at the season's end
     * @param players    the players under contract to it then
     */
    public record UserClub(Division division, long balance, double income, double wages, double net, long wageBudget,
                           long wageBill, int players) {
    }

    /**
     * Where a division's clubs' money came from in a season, a club's mean of each, and how popular its clubs were.
     *
     * @param gates          league gates and memberships
     * @param concessions    food and drink, programmes and the shop, and hospitality
     * @param sponsors       sponsors' fees and bonuses
     * @param central        central money and the grounds grant
     * @param leastPopular   the mean popularity of the bottom third
     * @param mostPopular    the mean popularity of the top third
     */
    public record Sources(double gates, double concessions, double sponsors, double central, double leastPopular,
                          double mostPopular) {
    }

    /**
     * The free-agent market in a season.
     *
     * @param preSeason      free agents as good as a typical Division Three player when the user's pre-season window
     *                       opened
     * @param midSeason      the same when the mid-season window opened
     * @param divisionTwo    free agents as good as a typical Division One player when the pre-season window opened
     * @param signings       free agents the computer clubs signed, emergencies included
     * @param beforeLooking  those of them signed at the turn of the year, before the user's pre-season window opened
     * @param signingClubs   how many computer clubs signed one
     * @param computerClubs  how many clubs the computer ran
     */
    public record FreeAgency(int preSeason, int midSeason, int divisionTwo, int signings, int beforeLooking,
                             int signingClubs, int computerClubs) {
    }

    /**
     * @param user the user's club in each season, in order, or none where it wasn't seen
     */
    public record Career(long seed, List<Season> seasons, List<UserClub> user) {
        public Career {
            seasons = List.copyOf(seasons);
            user = List.copyOf(user);
        }

        public Career(long seed, List<Season> seasons) {
            this(seed, seasons, List.of());
        }
    }

    /**
     * One line of the report.
     *
     * @param figure what was measured, in words
     */
    public record Check(String name, String figure, String target, boolean passed) {
    }

    /**
     * How much of the variation in points each format explains, as the share of the covariance of its points with the
     * total over the total's variance, so the three add up to one. A division where nobody differs explains nothing.
     */
    public static Shares sharesOf(Collection<FormatPoints> clubs) {
        int n = clubs.size();
        if (n < 2) {
            return new Shares(0, 0, 0);
        }
        double meanTotal = clubs.stream().mapToDouble(FormatPoints::total).average().orElse(0);
        double variance = clubs.stream().mapToDouble(c -> square(c.total() - meanTotal)).sum();
        if (variance == 0) {
            return new Shares(0, 0, 0);
        }
        return new Shares(covariance(clubs, FormatPoints::fourDay, meanTotal) / variance,
                covariance(clubs, FormatPoints::oneDay, meanTotal) / variance,
                covariance(clubs, FormatPoints::t20, meanTotal) / variance);
    }

    private static double covariance(Collection<FormatPoints> clubs,
                                     java.util.function.ToDoubleFunction<FormatPoints> format, double meanTotal) {
        double mean = clubs.stream().mapToDouble(format).average().orElse(0);
        return clubs.stream().mapToDouble(c -> (format.applyAsDouble(c) - mean) * (c.total() - meanTotal)).sum();
    }

    private static double square(double x) {
        return x * x;
    }

    /**
     * @return the mean of each division's shares, so that a small division counts as much as a big one
     */
    public static Shares average(Collection<Shares> shares) {
        return new Shares(shares.stream().mapToDouble(Shares::fourDay).average().orElse(0),
                shares.stream().mapToDouble(Shares::oneDay).average().orElse(0),
                shares.stream().mapToDouble(Shares::t20).average().orElse(0));
    }

    // Figures

    private List<Season> everySeason() {
        return careers.stream().flatMap(c -> c.seasons().stream()).toList();
    }

    private int seasonsPlayed() {
        return careers.stream().mapToInt(c -> c.seasons().size()).max().orElse(0);
    }

    /**
     * @return the mean, across careers, of a figure in the seasons in a range of the career's years
     */
    private OptionalDouble meanOver(java.util.function.ToDoubleFunction<Season> figure, int from, int to) {
        return careers.stream().flatMap(c -> c.seasons().stream().skip(from).limit(Math.max(0, to - from)))
                .filter(s -> figure.applyAsDouble(s) > 0).mapToDouble(figure).average();
    }

    /**
     * @return the last third's mean over the first third's, or empty if either is missing
     */
    private OptionalDouble growth(java.util.function.ToDoubleFunction<Season> figure) {
        int years = seasonsPlayed();
        int third = (years - BURN_IN) / 3;
        if (third <= 0) {
            return OptionalDouble.empty();
        }
        OptionalDouble first = meanOver(figure, BURN_IN, BURN_IN + third);
        OptionalDouble last = meanOver(figure, years - third, years);
        return first.isPresent() && last.isPresent() ? OptionalDouble.of(last.getAsDouble() / first.getAsDouble())
                : OptionalDouble.empty();
    }

    /**
     * @return a division's mean of a figure over every season it was played
     */
    private double divisionMean(java.util.function.Function<Season, Map<Division, Double>> figure, Division division) {
        return everySeason().stream().map(figure).map(m -> m.get(division)).filter(java.util.Objects::nonNull)
                .mapToDouble(Double::doubleValue).average().orElse(0);
    }

    /**
     * @return a division's mean spread of a figure over the seasons it was measured in
     */
    double spread(java.util.function.ToDoubleFunction<Spread> figure, Division division) {
        return everySeason().stream().map(s -> s.spread().get(division)).filter(java.util.Objects::nonNull)
                .mapToDouble(figure).filter(x -> x > 0).average().orElse(0);
    }

    private static double mean(List<Sources> sources, java.util.function.ToDoubleFunction<Sources> figure) {
        return sources.stream().mapToDouble(figure).average().orElse(0);
    }

    public double moneyGap() {
        double bottom = divisionMean(Season::income, CountyPyramid.FOUR);
        return bottom == 0 ? 0 : divisionMean(Season::income, CountyPyramid.ONE) / bottom;
    }

    public Shares shares() {
        return average(everySeason().stream().map(Season::shares).toList());
    }

    public double administrationRate() {
        int clubSeasons = everySeason().stream().mapToInt(Season::clubSeasons).sum();
        return clubSeasons == 0 ? 0
                : everySeason().stream().flatMap(x -> x.administrations().values().stream()).mapToInt(Integer::intValue).sum()
                        / (double) clubSeasons;
    }

    /**
     * @return the clubs that were both promoted and relegated in a career, over all careers
     */
    public int bouncers() {
        int count = 0;
        for (Career career : careers) {
            Set<Integer> up = new HashSet<>();
            Set<Integer> down = new HashSet<>();
            career.seasons().forEach(s -> {
                up.addAll(s.promoted());
                down.addAll(s.relegated());
            });
            up.retainAll(down);
            count += up.size();
        }
        return count;
    }

    /**
     * @return the largest share of a career's top-division titles won by one club, averaged over careers
     */
    public double topTitleShare() {
        return careers.stream().mapToDouble(c -> {
            Map<Integer, Long> titles = c.seasons().stream().map(s -> s.champions().get(CountyPyramid.ONE))
                    .filter(java.util.Objects::nonNull)
                    .collect(Collectors.groupingBy(id -> id, Collectors.counting()));
            long all = titles.values().stream().mapToLong(Long::longValue).sum();
            return all == 0 ? 0 : titles.values().stream().mapToLong(Long::longValue).max().orElse(0) / (double) all;
        }).average().orElse(0);
    }

    /**
     * @return the checks, in the order the doc lists them
     */
    public List<Check> checks() {
        List<Check> checks = new ArrayList<>();
        inflation(checks, "Wages", Season::meanWage);
        inflation(checks, "Transfer fees", Season::meanFee);
        double gap = moneyGap();
        String top = CountyPyramid.ONE.inSentence();
        checks.add(new Check("Money gap", String.format(Locale.ROOT, "%s earns %.1f times %s",
                Character.toUpperCase(top.charAt(0)) + top.substring(1), gap, CountyPyramid.FOUR.shortLabel()),
                MIN_MONEY_GAP + " to " + MAX_MONEY_GAP + " times", gap >= MIN_MONEY_GAP && gap <= MAX_MONEY_GAP));
        double rate = administrationRate();
        checks.add(new Check("Administrations", String.format(Locale.ROOT, "%.2f%% of club-seasons", rate * 100),
                "at most " + MAX_ADMINISTRATION_RATE * 100 + "%", rate <= MAX_ADMINISTRATION_RATE));
        int bouncers = bouncers();
        checks.add(new Check("Movement", bouncers + " clubs went up and down", "at least " + MIN_BOUNCERS,
                bouncers >= MIN_BOUNCERS));
        double share = topTitleShare();
        checks.add(new Check("Titles", String.format(Locale.ROOT,
                "the most successful club won %.0f%% of %s's", share * 100, CountyPyramid.ONE.inSentence()),
                "at most " + (int) (MAX_TOP_TITLE_SHARE * 100) + "%", share <= MAX_TOP_TITLE_SHARE));
        market(checks);
        Shares shares = shares();
        checks.add(new Check("Four-day points", percent(shares.fourDay()),
                (int) (FOUR_DAY_LOW * 100) + " to " + (int) (FOUR_DAY_HIGH * 100) + "%",
                shares.fourDay() >= FOUR_DAY_LOW && shares.fourDay() <= FOUR_DAY_HIGH));
        checks.add(new Check("50-over points", percent(shares.oneDay()),
                "at least " + (int) (SHORT_FORMAT_LEAST * 100) + "%", shares.oneDay() >= SHORT_FORMAT_LEAST));
        checks.add(new Check("T20 points", percent(shares.t20()),
                "at least " + (int) (SHORT_FORMAT_LEAST * 100) + "%", shares.t20() >= SHORT_FORMAT_LEAST));
        return checks;
    }

    private void market(List<Check> checks) {
        List<Season> seasons = everySeason();
        double clubs = seasons.stream().mapToDouble(s -> s.income().isEmpty() ? 0 : PROFESSIONAL_CLUBS).sum();
        double transfers = clubs == 0 ? 0 : seasons.stream().mapToInt(Season::transfers).sum() / clubs;
        double loans = clubs == 0 ? 0 : seasons.stream().mapToInt(Season::loans).sum() / clubs;
        double headroom = seasons.stream().mapToDouble(Season::headroom).average().orElse(0);
        checks.add(new Check("Transfers", String.format(Locale.ROOT, "%.2f paid transfers a club a season", transfers),
                "at least " + MIN_TRANSFERS_PER_CLUB, transfers >= MIN_TRANSFERS_PER_CLUB));
        checks.add(new Check("Loans", String.format(Locale.ROOT, "%.2f players on loan a club", loans),
                "at least " + MIN_LOANS_PER_CLUB, loans >= MIN_LOANS_PER_CLUB));
        checks.add(new Check("Wage headroom", percent(headroom) + " of clubs within their wage budget",
                "at least " + (int) (MIN_HEADROOM * 100) + "%", headroom >= MIN_HEADROOM));
        double windowPool = (seasons.stream().mapToInt(s -> s.freeAgency().preSeason()).average().orElse(0)
                + seasons.stream().mapToInt(s -> s.freeAgency().midSeason()).average().orElse(0)) / 2;
        checks.add(new Check("Free agents", String.format(Locale.ROOT,
                "%.0f as good as a typical Division Three player when a window opens", windowPool),
                "at least " + (int) MIN_FREE_AGENTS, windowPool >= MIN_FREE_AGENTS));
    }

    private void inflation(List<Check> checks, String name, java.util.function.ToDoubleFunction<Season> figure) {
        OptionalDouble growth = growth(figure);
        String target = "last third within " + (int) (INFLATION_TOLERANCE * 100) + "% of the first";
        if (growth.isEmpty()) {
            checks.add(new Check(name, "too few seasons to tell", target, false));
            return;
        }
        double g = growth.getAsDouble();
        checks.add(new Check(name, String.format(Locale.ROOT, "last third is %+.0f%% on the first", (g - 1) * 100),
                target, Math.abs(g - 1) <= INFLATION_TOLERANCE));
    }

    private static String percent(double share) {
        return String.format(Locale.ROOT, "%.1f%%", share * 100);
    }

    /**
     * @return a women's division's mean of a figure of its sides' books, over the seasons it was played
     */
    double women(ToDoubleFunction<Books> figure, Division division) {
        // A figure of nothing is a season the side's money wasn't seen in, as with the men's spreads
        return everySeason().stream().map(s -> s.women().get(division)).filter(Objects::nonNull)
                .mapToDouble(figure).filter(x -> x != 0).average().orElse(0);
    }

    /**
     * @return a division's mean of a figure of its clubs' holdings, over the seasons in a range of the careers' years
     */
    double holding(ToDoubleFunction<Holdings> figure, Division division, int from, int to) {
        return careers.stream().flatMap(c -> c.seasons().stream().skip(from).limit(Math.max(0, to - from)))
                .map(s -> s.holdings().get(division)).filter(Objects::nonNull).mapToDouble(figure)
                .average().orElse(0);
    }

    private void holdings(StringBuilder out) {
        if (everySeason().stream().allMatch(s -> s.holdings().isEmpty())) {
            return;
        }
        int years = seasonsPlayed();
        int half = years / 2;
        out.append("Per division, after the winter, the median and the richest club's balance, the mean and the biggest"
                + " ground, a club's mean spending a season on building and staff, and its mean dividend (the whole"
                + " career; then its last half's balances):\n");
        for (Division division : CountyPyramid.PYRAMID.of(Category.MEN)) {
            if (!division.professional() || holding(Holdings::meanCapacity, division, 0, years) == 0) {
                continue;
            }
            out.append(String.format(Locale.ROOT,
                    "  %-22s balance %,12.0f / %,12.0f  ground %,7.0f / %,7.0f  building %,10.0f  staff %,10.0f"
                            + "  dividend %,11.0f  (last half: balance %,12.0f / %,12.0f)%n",
                    division.label(), holding(Holdings::medianBalance, division, 0, years),
                    holding(Holdings::topBalance, division, 0, years),
                    holding(Holdings::meanCapacity, division, 0, years),
                    holding(Holdings::topCapacity, division, 0, years),
                    holding(Holdings::building, division, 0, years), holding(Holdings::staff, division, 0, years),
                    holding(Holdings::dividends, division, 0, years),
                    holding(Holdings::medianBalance, division, half, years),
                    holding(Holdings::topBalance, division, half, years)));
        }
        out.append("Per division, a club's best-paid player's wage and the division's highest, by third of the career:\n");
        int third = Math.max(1, years / 3);
        for (Division division : CountyPyramid.PYRAMID.of(Category.MEN)) {
            if (!division.professional() || holding(Holdings::meanCapacity, division, 0, years) == 0) {
                continue;
            }
            out.append(String.format(Locale.ROOT, "  %-22s", division.label()));
            for (int part = 0; part < 3; part++) {
                int from = part * third;
                int to = part == 2 ? years : from + third;
                out.append(String.format(Locale.ROOT, "  %,11.0f / %,11.0f", holding(Holdings::bestPaid, division, from, to),
                        holding(Holdings::topWage, division, from, to)));
            }
            out.append('\n');
        }
        out.append(String.format(Locale.ROOT, "%s balance after each winter, the median and the richest, and the"
                + " median with its dividends added back (£m):%n", CountyPyramid.ONE.label()));
        for (int season = 0; season < years; season++) {
            out.append(String.format(Locale.ROOT, "  %2d %6.1f / %6.1f  kept %6.1f%n", season + 1,
                    holding(Holdings::medianBalance, CountyPyramid.ONE, season, season + 1) / 1e6,
                    holding(Holdings::topBalance, CountyPyramid.ONE, season, season + 1) / 1e6,
                    holding(Holdings::keptBalance, CountyPyramid.ONE, season, season + 1) / 1e6));
        }
        out.append("Per division, the median club's balance with its dividends added back, by third of the career (£m):\n");
        for (Division division : CountyPyramid.PYRAMID.of(Category.MEN)) {
            if (!division.professional() || holding(Holdings::meanCapacity, division, 0, years) == 0) {
                continue;
            }
            out.append(String.format(Locale.ROOT, "  %-22s", division.label()));
            for (int part = 0; part < 3; part++) {
                int from = part * third;
                int to = part == 2 ? years : from + third;
                out.append(String.format(Locale.ROOT, "  %8.1f", holding(Holdings::keptBalance, division, from, to) / 1e6));
            }
            out.append('\n');
        }
    }

    private void user(StringBuilder out) {
        if (careers.stream().allMatch(c -> c.user().isEmpty())) {
            return;
        }
        out.append("The user's club, left alone (no business, building or dividends): each season's division, balance"
                + " after the winter, income / wages / net, and its wage bill against the board's budget (£k), and"
                + " its players:\n");
        for (Career career : careers) {
            out.append(String.format(Locale.ROOT, "  career %d%n", career.seed()));
            for (int i = 0; i < career.user().size(); i++) {
                UserClub club = career.user().get(i);
                out.append(String.format(Locale.ROOT,
                        "    %2d %-22s %,12d  %,11.0f / %,11.0f / %,11.0f  bill %,7d of %,7d  players %d%n", i + 1,
                        club.division().label(), club.balance(), club.income(), club.wages(), club.net(),
                        club.wageBill() / 1000, club.wageBudget() / 1000, club.players()));
            }
        }
    }

    private void women(StringBuilder out) {
        if (everySeason().stream().allMatch(s -> s.women().isEmpty())) {
            return;
        }
        out.append("Women's sides, counted apart from their clubs' men's: per division, a side's mean a season (income /"
                + " wage bill / net of its own costs), and its spreads:\n");
        for (Division division : CountyPyramid.PYRAMID.of(Category.WOMEN)) {
            double income = women(Books::income, division);
            if (income > 0) {
                out.append(String.format(Locale.ROOT, "  %-30s %,12.0f / %,12.0f / %,12.0f  spread %.2f / %.2f%n",
                        division.label(), income, women(Books::wages, division), women(Books::net, division),
                        women(b -> b.spread().income(), division), women(b -> b.spread().wages(), division)));
            }
        }
    }

    public boolean passed() {
        return checks().stream().allMatch(Check::passed);
    }

    /**
     * @return the report as text: the checks, then the figures behind them
     */
    public String render() {
        StringBuilder out = new StringBuilder();
        out.append(String.format(Locale.ROOT, "Economy report: %d careers of up to %d seasons%n", careers.size(),
                seasonsPlayed()));
        for (Check check : checks()) {
            out.append(String.format(Locale.ROOT, "  %-4s %-16s %s (target: %s)%n", check.passed() ? "ok" : "FAIL",
                    check.name(), check.figure(), check.target()));
        }
        out.append("Per division, a club's mean a season (income / wage bill / net), and how many times the bottom"
                + " third's the top third's income and wages were:\n");
        for (Division division : CountyPyramid.PYRAMID.of(Category.MEN)) {
            double income = divisionMean(Season::income, division);
            if (income > 0) {
                out.append(String.format(Locale.ROOT,
                        "  %-22s %,12.0f / %,12.0f / %,12.0f  wages %.0f%% of income  administrations %d"
                                + "  spread %.2f / %.2f%n",
                        division.label(), income, divisionMean(Season::wages, division),
                        divisionMean(Season::net, division), 100 * divisionMean(Season::wages, division) / income,
                        everySeason().stream().mapToInt(x -> x.administrations().getOrDefault(division, 0)).sum(),
                        spread(Spread::income, division), spread(Spread::wages, division)));
            }
        }
        out.append("Per division, a club's mean a season from gates / concessions / sponsors / central money, and the"
                + " popularity of its bottom and top thirds:\n");
        for (Division division : CountyPyramid.PYRAMID.of(Category.MEN)) {
            List<Sources> sources = everySeason().stream().map(s -> s.sources().get(division))
                    .filter(java.util.Objects::nonNull).toList();
            if (!sources.isEmpty()) {
                out.append(String.format(Locale.ROOT,
                        "  %-22s %,12.0f / %,12.0f / %,12.0f / %,12.0f  popularity %.0f to %.0f%n", division.label(),
                        mean(sources, Sources::gates), mean(sources, Sources::concessions),
                        mean(sources, Sources::sponsors), mean(sources, Sources::central),
                        mean(sources, Sources::leastPopular), mean(sources, Sources::mostPopular)));
            }
        }
        holdings(out);
        user(out);
        women(out);
        List<Season> seasons = everySeason();
        out.append(String.format(Locale.ROOT, "Free agents as good as a typical Division Three player: %.0f at pre-season, %.0f at mid-season"
                        + " (%.0f as good as Division One's); "
                        + "computer clubs signed %.1f a season (%.1f before the user's pre-season look), %.0f%% of them "
                        + "signing at least one%n",
                seasons.stream().mapToInt(s -> s.freeAgency().preSeason()).average().orElse(0),
                seasons.stream().mapToInt(s -> s.freeAgency().midSeason()).average().orElse(0),
                seasons.stream().mapToInt(s -> s.freeAgency().divisionTwo()).average().orElse(0),
                seasons.stream().mapToInt(s -> s.freeAgency().signings()).average().orElse(0),
                seasons.stream().mapToInt(s -> s.freeAgency().beforeLooking()).average().orElse(0),
                100 * seasons.stream().filter(s -> s.freeAgency().computerClubs() > 0)
                        .mapToDouble(s -> s.freeAgency().signingClubs() / (double) s.freeAgency().computerClubs())
                        .average().orElse(0)));
        out.append("Mean wage, fee and Division Three standard free agents at pre-season by third of the career:\n");
        int years = seasonsPlayed();
        int third = Math.max(1, years / 3);
        for (int part = 0; part < 3; part++) {
            int from = part * third;
            int to = part == 2 ? years : from + third;
            out.append(String.format(Locale.ROOT, "  seasons %2d-%2d  wage %,10.0f  fee %,10.0f  free agents %4.0f%n",
                    from + 1, to, meanOver(Season::meanWage, from, to).orElse(0),
                    meanOver(Season::meanFee, from, to).orElse(0),
                    meanOver(s -> s.freeAgency().preSeason(), from, to).orElse(0)));
        }
        Map<Integer, Integer> titleCounts = new HashMap<>();
        everySeason().forEach(s -> {
            Integer champion = s.champions().get(CountyPyramid.ONE);
            if (champion != null) {
                titleCounts.merge(champion, 1, Integer::sum);
            }
        });
        out.append(String.format(Locale.ROOT, "%s titles: %d different winners in %d seasons%n", CountyPyramid.ONE.label(),
                titleCounts.size(), everySeason().size()));
        return out.toString();
    }
}
