package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.records.Achievements;
import org.merrihurst.subtletungsten.league.board.Board;
import org.merrihurst.subtletungsten.league.board.ClubOutlook;
import org.merrihurst.subtletungsten.league.board.JobMarket;
import org.merrihurst.subtletungsten.league.board.JobUpdate;
import org.merrihurst.subtletungsten.league.board.SeasonOutcome;
import org.merrihurst.subtletungsten.league.board.SeasonTargets;
import org.merrihurst.subtletungsten.league.competition.ClubMove;
import org.merrihurst.subtletungsten.league.competition.GroundGrading;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.PromotionRelegation;
import org.merrihurst.subtletungsten.league.competition.Rivalries;
import org.merrihurst.subtletungsten.league.competition.SeasonMovement;
import org.merrihurst.subtletungsten.league.competition.SeasonScheduler;
import org.merrihurst.subtletungsten.league.competition.Standing;
import org.merrihurst.subtletungsten.league.finance.Cash;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.ComputerClubPolicy;
import org.merrihurst.subtletungsten.league.finance.Concessions;
import org.merrihurst.subtletungsten.league.finance.FinanceDecision;
import org.merrihurst.subtletungsten.league.finance.FinanceEngine;
import org.merrihurst.subtletungsten.league.finance.HomeTakings;
import org.merrihurst.subtletungsten.league.finance.Ledger;
import org.merrihurst.subtletungsten.league.finance.Popularity;
import org.merrihurst.subtletungsten.league.finance.PrizeMoney;
import org.merrihurst.subtletungsten.league.finance.Settlement;
import org.merrihurst.subtletungsten.league.finance.SponsorOffer;
import org.merrihurst.subtletungsten.league.finance.SponsorSeasonEnd;
import org.merrihurst.subtletungsten.league.finance.SponsorSlot;
import org.merrihurst.subtletungsten.league.finance.Sponsorship;
import org.merrihurst.subtletungsten.league.finance.SponsorshipMarket;
import org.merrihurst.subtletungsten.league.coaches.Coaching;
import org.merrihurst.subtletungsten.league.finance.StaffBudget;
import org.merrihurst.subtletungsten.league.finance.Stadium;
import org.merrihurst.subtletungsten.league.finance.TicketPrices;
import org.merrihurst.subtletungsten.league.finance.TierEconomics;
import org.merrihurst.subtletungsten.league.finance.WeekAccounts;
import org.merrihurst.subtletungsten.league.market.Bid;
import org.merrihurst.subtletungsten.league.market.ComputerMarket;
import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.merrihurst.subtletungsten.league.market.MarketRound;
import org.merrihurst.subtletungsten.league.market.MarketState;
import org.merrihurst.subtletungsten.league.market.PlayerValuation;
import org.merrihurst.subtletungsten.league.market.SeasonEnd;
import org.merrihurst.subtletungsten.league.market.Stopgaps;
import org.merrihurst.subtletungsten.league.squad.Ageing;
import org.merrihurst.subtletungsten.league.squad.Development;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.league.squad.YouthIntake;
import org.merrihurst.subtletungsten.league.world.YoungPlayers;
import org.merrihurst.subtletungsten.league.squad.YoungPlayerGenerator;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeSet;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * The turn of the year. {@link #roll} ends a season: the last of the money, promotion and relegation, the boards'
 * verdicts, the winter's development and retirements, contracts running out and the youth intake. {@link #begin} starts
 * one, and is what a new career starts with too: the fixture list, the boards' targets, sponsors and the pre-season
 * transfer window.
 */
final class Rollover {

    /**
     * How many rounds of business the pre-season window has, before the season starts.
     */
    static final int PRE_SEASON_ROUNDS = 3;
    /** The most works a club starts on its ground in a pre-season, which only one with money to spare reaches. */
    static final int MOST_WORKS_STARTED = 4;

    /**
     * The weeks of the money year after the season, which {@link #offSeasonMoney} also counts.
     */
    static final int WINTER_WEEKS = Ledger.WEEKS - Weekly.SEASON_WEEKS;

    /**
     * The fall in a veteran's ability over one winter that the user is told of.
     */
    private static final int NOTICEABLE_DECLINE = 3;

    /** The week after the season's last, whose generators the winter's business draws from. */
    private static final int WINTER_WEEK = Weekly.SEASON_WEEKS + 1;

    /** How strong a rivalry has to become, or fall below, for the user to be told of it. */
    static final int NOTEWORTHY_RIVALRY = 3;

    private final ClubRepository repository;
    private final YoungPlayers players;
    private final Weekly weekly;
    private final Matchmaking.ClubChoicesFor choices;
    private final SeasonScheduler scheduler = new SeasonScheduler();
    private final PromotionRelegation promotion = new PromotionRelegation(GroundGrading.STANDARD);

    Rollover(ClubRepository repository, YoungPlayers players, Weekly weekly, Matchmaking.ClubChoicesFor choices) {
        this.repository = repository;
        this.players = players;
        this.weekly = weekly;
        this.choices = choices;
    }

    record Rolled(Career career, List<Decision> arrivals) {
    }

    // The end of a season

    /**
     * Ends the season of a career whose last week has been played, and starts the next.
     */
    Rolled roll(Career ended) {
        // The women's players are coached by the sides they ended the season with, judged against the divisions they
        // played in, before their season ends
        Map<Integer, Coaching> womensCoaching = CoachingStaff.coaching(ended, ended.women().divisions());
        Career start = WomensSeason.end(ended, repository);
        List<SeasonOutcome> womensOutcomes = womensOutcomes(ended, start);
        int season = start.season();
        List<NewsItem> news = new ArrayList<>();
        List<Decision> arrivals = new ArrayList<>();
        // Judged on the season as it was played, with those who played it at the ages they were
        List<SeasonReview.DivisionAwards> awards = SeasonAwards.of(ended);
        Clubs before = new Clubs(repository, start);

        Map<Division, LeagueTable> tables = Tables.all(start);
        Map<Integer, Club> pyramid = repository.clubs().stream()
                .collect(Collectors.toMap(Club::id, c -> c));
        Map<Integer, Ground> grounds = new HashMap<>();
        start.competition().divisions().keySet().forEach(id -> grounds.put(id, before.ground(id)));
        SeasonMovement movement = promotion.settle(tables, pyramid, grounds, repository.northing());
        Map<Integer, Division> divisions = new HashMap<>();
        movement.divisions().forEach((division, members) -> members.forEach(id -> divisions.put(id, division)));
        Set<Integer> promoted = moved(movement, ClubMove.Reason.PROMOTED);
        Set<Integer> relegated = moved(movement, ClubMove.Reason.RELEGATED);
        CupState cup = start.competition().cup();

        // The season's prize money is banked before the winter's bills, which a club may need it to pay. The sponsors'
        // deals only change afterwards, as they pay through the winter as they stood.
        Career career = dividends(offSeasonMoney(seasonMoney(start, before, tables, divisions, promoted, cup.winner(),
                news), news));
        Clubs clubs = new Clubs(repository, career);
        // Players are coached by the clubs they ended the season with, judged against the divisions they played in
        Map<Integer, Coaching> coaching = CoachingStaff.coaching(start);
        career = seasonDeals(career, tables, divisions, cup.winner());
        career = changeDivisions(career, clubs, movement, divisions, news);
        Map<Division, Integer> champions = new EnumMap<>(Division.class);
        tables.forEach((division, table) -> champions.put(division, table.clubIds().getFirst()));
        career = honoured(career, champions.values(), cup.winner());
        champions.forEach((division, club) -> news.add(new NewsItem(season, 24, clubs.club(club).name()
                + " are champions of " + division.inSentence())));
        if (cup.winner() != 0) {
            news.add(new NewsItem(season, 24, clubs.club(cup.winner()).name() + " won the Challenge Cup"));
        }
        refusals(movement, clubs, season, career.userClub(), news);

        List<SeasonOutcome> outcomes = new ArrayList<>();
        for (LeagueTable table : tables.values()) {
            for (Standing standing : table.standings()) {
                int club = standing.clubId();
                outcomes.add(new SeasonOutcome(club, standing.position(), table.standings().size(),
                        standing.position() == 1, promoted.contains(club), relegated.contains(club),
                        club == cup.winner(), cup.reached().getOrDefault(club, 0),
                        SeasonAwards.won(awards, club)));
            }
        }
        womensOutcomes.forEach(o -> outcomes.add(o.withAwards(SeasonAwards.won(awards, o.clubId()))));
        outcomes.sort(java.util.Comparator.comparingInt(SeasonOutcome::clubId));
        // Every side's, men's and women's, as the job market has both
        Map<Integer, Division> sides = new HashMap<>(divisions);
        sides.putAll(start.women().divisions());
        JobUpdate update = JobMarket.endSeason(career.management(), outcomes, sides,
                Streams.of(career.seed(), Purpose.BOARD, season, 25));
        career = career.withManagement(update.state());
        WeeklyBoards.jobNews(career, clubs, update.events(), 24, news, arrivals);
        // The user's season is judged in the division they played it in, which for a women's side has changed already
        career = career.withManagement(CareerCv.afterSeason(start.withWomen(ended.women()), career.management(),
                outcomes));
        news.addAll(Records.achievementNews(Achievements.fromSeasons(start.management().seasons()),
                Achievements.fromSeasons(career.management().seasons()), season, Weekly.SEASON_WEEKS));

        SeasonReview review = SeasonReview.of(start, tables)
                .withDivisionAwards(SeasonAwards.of(awards, Category.MEN));
        // From here on the clubs are in the divisions they'll play in next season
        career = career.withCompetition(career.competition().withDivisions(divisions));
        career = winterBuilding(career);
        Developed developed = develop(career, clubs, coaching);
        Honour honour = new Honour(season, champions, cup.winner(), movement.moves(),
                review.withRetirements(SeasonReview.retirements(start, developed.retired())));
        career = developed.career();
        career = Groundspeople.winter(career, news);
        career = CoachingStaff.winter(career, news);
        career = Academies.winter(career, divisions, repository, players);
        // Before the contracts, whose wages the season's awards raise
        career = SeasonAwards.honour(career, awards);
        if (career.userClub().isPresent()) {
            news.addAll(SeasonAwards.news(awards, career.userClub().getAsInt(), season));
        }
        career = contracts(career, news);
        career = Academies.leave(career, news);
        career = WomensWinter.winter(career, womensCoaching, repository, players, news);
        // Added after the rest of the winter's, as the latest news is what's read first
        news.addAll(developed.news());

        List<Fixture> fourDay = career.competition().fixtures().stream()
                .filter(f -> !f.isCup() && f.format() == CompetitionFormat.FOUR_DAY).toList();
        List<SeasonDeduction> carried = career.competition().deductions().stream()
                .filter(d -> d.season() > season).toList();
        List<Honour> honours = new ArrayList<>(career.competition().honours());
        honours.add(honour);
        Rivalries rivalries = start.competition().rivalries().afterSeason(repository.rivalries(), tables.values(),
                start.competition().fixtures(), start.competition().results(), divisions);
        rivalryNews(start, career, rivalries, news);
        Competition competition = new Competition(divisions, List.of(), List.of(), carried, CupState.start(),
                fourDay, career.competition().nextFixtureId(), honours, rivalries);
        career = career.withCompetition(competition).withOwn(List.of()).at(season + 1, 0);
        career = freshConditions(career);
        career = career.withNews(news);
        Rolled begun = begin(Records.remembering(start, career));
        arrivals.add(new Decision.NewSeason(season + 1));
        return new Rolled(begun.career(), arrivals);
    }

    /**
     * @param ended the career as the women's season ended
     * @param start the career once it has been settled, with its honours
     * @return how each women's side's season went, for its board
     */
    private static List<SeasonOutcome> womensOutcomes(Career ended, Career start) {
        List<Honour> honours = start.women().competition().honours();
        if (ended.women().divisions().isEmpty() || honours.isEmpty()) {
            return List.of();
        }
        List<ClubMove> moves = honours.getLast().moves();
        CupState cup = ended.women().competition().cup();
        List<SeasonOutcome> outcomes = new ArrayList<>();
        for (LeagueTable table : Tables.all(WomensSeason.view(ended), Category.WOMEN).values()) {
            for (Standing standing : table.standings()) {
                int side = standing.clubId();
                outcomes.add(new SeasonOutcome(side, standing.position(), table.standings().size(),
                        standing.position() == 1,
                        moves.stream().anyMatch(m -> m.clubId() == side && m.reason() == ClubMove.Reason.PROMOTED),
                        moves.stream().anyMatch(m -> m.clubId() == side && m.reason() == ClubMove.Reason.RELEGATED),
                        side == cup.winner(), cup.reached().getOrDefault(side, 0)));
            }
        }
        return outcomes;
    }

    /**
     * Tells the user of a rival their club has made over the season, or one that has faded. Only a rivalry crossing
     * {@value #NOTEWORTHY_RIVALRY} is news, as smaller ones come and go with a single cup tie.
     */
    private void rivalryNews(Career start, Career career, Rivalries after, List<NewsItem> news) {
        OptionalInt user = career.userClub();
        if (user.isEmpty()) {
            return;
        }
        int mine = user.getAsInt();
        Rivalries before = start.competition().rivalries();
        for (Club club : repository.clubs()) {
            int was = before.strength(mine, club.id(), repository.rivalries());
            int now = after.strength(mine, club.id(), repository.rivalries());
            if (was < NOTEWORTHY_RIVALRY && now >= NOTEWORTHY_RIVALRY) {
                news.add(new NewsItem(start.season(), 24, "A rivalry is growing between "
                        + repository.club(mine).name() + " and " + club.name()));
            } else if (was >= NOTEWORTHY_RIVALRY && now < NOTEWORTHY_RIVALRY) {
                news.add(new NewsItem(start.season(), 24, "The rivalry between " + repository.club(mine).name()
                        + " and " + club.name() + " is fading"));
            }
        }
    }

    private static Set<Integer> moved(SeasonMovement movement, ClubMove.Reason reason) {
        return movement.moves().stream().filter(m -> m.reason() == reason).map(ClubMove::clubId)
                .collect(Collectors.toSet());
    }

    /**
     * Only the user's own club's refusal is news: a dozen clubs a year stay down for their grounds, and the rest would
     * crowd the page.
     */
    private static void refusals(SeasonMovement movement, Clubs clubs, int season, OptionalInt user,
                                 List<NewsItem> news) {
        for (int club : movement.refusedGrading()) {
            if (user.isEmpty() || user.getAsInt() != club) {
                continue;
            }
            news.add(new NewsItem(season, 24, clubs.club(club).name()
                    + " stay down: their ground isn't up to the division above"));
        }
    }

    /**
     * The rest of the money year, from the end of the season: wages and the like still go out, and the weeks' income is
     * the club's central money and its sponsors', so a club's cash goes on moving through the winter.
     */
    private Career offSeasonMoney(Career start, List<NewsItem> news) {
        Career career = start;
        Clubs clubs = new Clubs(repository, career);
        Map<Integer, List<Contract>> contracts = career.market().contracts().stream()
                .collect(Collectors.groupingBy(Contract::clubId));
        Map<Integer, ClubFinances> finances = new HashMap<>(career.money().finances());
        Administrations administrations = new Administrations(career);
        List<FinanceDecision.ForcedSale> sales = new ArrayList<>();
        // The women's sides' wages and central money go on through the winter too, and a town club is settled by its
        // side's division, as it is in the season
        Map<Integer, Integer> towns = WomensMoney.townSides(career);
        List<Integer> settled = new ArrayList<>(career.competition().divisions().keySet());
        settled.addAll(towns.keySet());
        Map<Integer, Map<Integer, List<Cash>>> womensWeeks = new HashMap<>();
        for (int week = Weekly.SEASON_WEEKS + 1; week <= Weekly.SEASON_WEEKS + WINTER_WEEKS; week++) {
            womensWeeks.put(week, WomensMoney.week(career, week));
        }
        for (int clubId : settled.stream().sorted().toList()) {
            Integer town = towns.get(clubId);
            if (!finances.containsKey(clubId)) {
                continue;
            }
            for (int week = Weekly.SEASON_WEEKS + 1; week <= Weekly.SEASON_WEEKS + WINTER_WEEKS; week++) {
                WeekAccounts accounts = WeekAccounts.of(career.season(), week, town == null
                                ? career.competition().divisions().get(clubId) : career.women().divisions().get(town),
                                clubs.ground(clubId))
                        .withContracts(contracts.getOrDefault(clubId, List.of()))
                        .withStaff(town == null ? career.money().staff().get(clubId) : WeeklyMoney.NO_STAFF)
                        .withGroundsperson(career.groundstaff().annualWage(clubId))
                        .withSponsorships(career.money().sponsorships().getOrDefault(clubId, List.of()))
                        .withOther(womensWeeks.get(week).getOrDefault(clubId, List.of()));
                Settlement settlement = FinanceEngine.settle(finances.get(clubId), accounts);
                finances.put(clubId, settlement.finances());
                for (FinanceDecision decision : settlement.decisions()) {
                    switch (decision) {
                        // A town club's players are the women's market's, which isn't made to sell
                        case FinanceDecision.ForcedSale _ when town != null -> {
                        }
                        case FinanceDecision.PointsDeduction d -> {
                            String who = administrations.deduct(d, town);
                            news.add(new NewsItem(career.season(), 24, clubs.club(clubId).name()
                                    + " have gone into administration over the winter"
                                    + InsolvencyNews.reason(settlement.finances().administration())
                                    + " and" + who + " start next season on minus " + d.points()));
                        }
                        case FinanceDecision.ForcedSale d -> sales.add(d);
                        case FinanceDecision.EmbargoLifted _, FinanceDecision.TransferEmbargo _ -> {
                        }
                    }
                }
            }
        }
        career = administrations.applied(career.withMoney(career.money().withFinances(finances)));
        for (FinanceDecision.ForcedSale sale : sales) {
            career = weekly.forcedSale(career, sale.clubId(), sale.playerIds().size(), news);
        }
        return career;
    }

    /**
     * The owners of the computer's professional clubs take a dividend from the year's spare cash, once its last week's
     * money is in. The user's club keeps its money, as what it does with it is the user's to decide. An amateur club
     * pays none, as its players' wages are too small a reserve to judge by.
     */
    static Career dividends(Career career) {
        Set<Integer> userClubs = CoachingStaff.businesses(career);
        Map<Integer, Long> wageBills = Stream.concat(career.market().contracts().stream(),
                        career.women().market().contracts().stream())
                .collect(Collectors.groupingBy(c -> ClubIds.clubOf(c.clubId()),
                        Collectors.summingLong(Contract::annualWage)));
        Money money = career.money();
        for (var entry : career.competition().divisions().entrySet().stream()
                .sorted(Map.Entry.comparingByKey()).toList()) {
            int club = entry.getKey();
            ClubFinances finances = money.finances().get(club);
            if (userClubs.contains(club) || !entry.getValue().professional() || finances == null) {
                continue;
            }
            Optional<Cash> dividend = ComputerClubPolicy.dividend(finances, wageBills.getOrDefault(club, 0L));
            if (dividend.isPresent()) {
                money = Treasury.post(money, club, career.season(), Ledger.WEEKS, List.of(dividend.get()));
            }
        }
        return career.withMoney(money);
    }

    /**
     * Prize money for where each club finished and for going up, and sponsors' bonuses.
     *
     * @param next the division each club plays in next season
     */
    private Career seasonMoney(Career career, Clubs clubs, Map<Division, LeagueTable> tables,
                               Map<Integer, Division> next, Set<Integer> promoted, int cupWinner,
                               List<NewsItem> news) {
        int season = career.season();
        Money money = career.money();
        for (LeagueTable table : tables.values()) {
            for (Standing standing : table.standings()) {
                int club = standing.clubId();
                List<Cash> prizes = PrizeMoney.season(table.division(), standing.position(),
                        table.standings().size(), promoted.contains(club));
                money = Treasury.post(money, club, season, Weekly.SEASON_WEEKS, prizes);
                long won = prizes.stream().mapToLong(Cash::amount).sum();
                if (won > 0 && career.userBusiness().equals(OptionalInt.of(club))) {
                    news.add(new NewsItem(season, Weekly.SEASON_WEEKS, clubs.club(club).name() + " receive "
                            + PrizeMoney.pounds(won) + " in League prize money"));
                }
                boolean trophy = standing.position() == 1 || club == cupWinner;
                SponsorSeasonEnd end = SponsorshipMarket.seasonEnd(money.sponsorships().getOrDefault(club, List.of()),
                        season, table.division(), next.get(club), trophy);
                money = Treasury.post(money, club, season, Weekly.SEASON_WEEKS, end.bonuses());
            }
        }
        return career.withMoney(money);
    }

    /**
     * Sponsors cut their deals with a club below the division they signed it in or walk away, and deals that have run
     * out end.
     */
    private Career seasonDeals(Career career, Map<Division, LeagueTable> tables, Map<Integer, Division> next,
                               int cupWinner) {
        Money money = career.money();
        Map<Integer, List<Sponsorship>> sponsorships = new HashMap<>(money.sponsorships());
        for (LeagueTable table : tables.values()) {
            for (Standing standing : table.standings()) {
                int club = standing.clubId();
                boolean trophy = standing.position() == 1 || club == cupWinner;
                sponsorships.put(club, SponsorshipMarket.seasonEnd(sponsorships.getOrDefault(club, List.of()),
                        career.season(), table.division(), next.get(club), trophy).deals());
            }
        }
        return career.withMoney(money.withSponsorships(sponsorships));
    }

    /**
     * Lifts the following of each division's champions and the cup's winner, beyond what their results did.
     *
     * @param cupWinner the cup's winner, or 0 if it has none
     */
    static Career honoured(Career career, Collection<Integer> champions, int cupWinner) {
        Map<Integer, Popularity> popularity = new HashMap<>(career.money().popularity());
        Set<Integer> winners = new TreeSet<>(champions);
        if (cupWinner != 0) {
            winners.add(cupWinner);
        }
        winners.forEach(club -> popularity.put(club,
                popularity.getOrDefault(club, Popularity.ORDINARY).honoured()));
        return career.withMoney(career.money().withPopularity(popularity));
    }

    /**
     * Applies promotion and relegation to everything that follows a club's division: its following, its staff and its
     * parachute.
     */
    private Career changeDivisions(Career career, Clubs clubs, SeasonMovement movement,
                                   Map<Integer, Division> divisions, List<NewsItem> news) {
        int season = career.season();
        Money money = career.money();
        Map<Integer, Popularity> popularity = new HashMap<>(money.popularity());
        Map<Integer, StaffBudget> staff = new HashMap<>(money.staff());
        Map<Integer, ClubFinances> finances = new HashMap<>(money.finances());
        for (ClubMove move : movement.moves()) {
            int club = move.clubId();
            Popularity liked = popularity.getOrDefault(club, Popularity.ORDINARY);
            switch (move.reason()) {
                case PROMOTED -> popularity.put(club, liked.promoted());
                case RELEGATED -> {
                    popularity.put(club, liked.relegated());
                    if (move.from() == Division.ONE) {
                        finances.put(club, FinanceEngine.relegatedFromTop(finances.get(club), season));
                    }
                }
                case REGION_TRANSFER -> {
                }
            }
            StaffBudget spending = staff.get(club);
            staff.put(club, spending == null ? StaffBudget.standard(move.to()) : spending.movedTo(move.from(), move.to()));
            if (move.reason() != ClubMove.Reason.REGION_TRANSFER) {
                news.add(new NewsItem(season, 24, clubs.club(club).name()
                        + (move.reason() == ClubMove.Reason.PROMOTED ? " are promoted to " : " are relegated to ")
                        + move.to().label()));
            }
        }
        // The computer keeps the standard, raised by what it has to spare, so a club the user has left goes back to it
        Set<Integer> userClubs = CoachingStaff.businesses(career);
        Map<Integer, Long> wageBills = career.market().contracts().stream()
                .collect(Collectors.groupingBy(Contract::clubId, Collectors.summingLong(Contract::annualWage)));
        for (var entry : divisions.entrySet()) {
            int club = entry.getKey();
            if (!userClubs.contains(club) && staff.containsKey(club)) {
                ClubFinances held = finances.get(club);
                staff.put(club, held == null ? StaffBudget.standard(entry.getValue())
                        : ComputerClubPolicy.staff(entry.getValue(), held, wageBills.getOrDefault(club, 0L)));
            }
        }
        return career.withMoney(money.withPopularity(popularity).withStaff(staff).withFinances(finances));
    }

    /**
     * The builders work through the winter's weeks, after the season's last week and before the next season's first,
     * though nobody plays. It comes after the clubs have moved, because ground grading judges a ground as it was when
     * the season ended.
     */
    private static Career winterBuilding(Career career) {
        Map<Integer, Stadium> stadiums = new HashMap<>();
        career.money().stadiums().forEach((club, stadium) -> stadiums.put(club, stadium.weeksPass(WINTER_WEEKS)));
        return career.withMoney(career.money().withStadiums(stadiums));
    }

    /**
     * @param retired those who gave the game up over the winter, as they were when they did
     * @param news    what the user is told of their own players
     */
    private record Developed(Career career, List<LeaguePlayer> retired, List<NewsItem> news) {
    }

    /**
     * The winter: players a year older and moved towards their potential or away from it, and some retire or, long
     * without a club, drift out of the game.
     */
    private Developed develop(Career career, Clubs clubs, Map<Integer, Coaching> coaching) {
        List<NewsItem> news = new ArrayList<>();
        RandomGenerator random = Streams.of(career.seed(), Purpose.DEVELOPMENT, career.season(), 0);
        Map<Integer, Contract> contracts = career.market().contracts().stream()
                .collect(Collectors.toMap(Contract::playerId, c -> c));
        List<LeaguePlayer> kept = new ArrayList<>();
        List<LeaguePlayer> gone = new ArrayList<>();
        Set<Integer> retired = new HashSet<>();
        List<String> faded = new ArrayList<>();
        OptionalInt user = career.userClub();
        // The women's are counted in their own winter
        Set<Integer> women = career.women().players().map(LeaguePlayer::id).collect(Collectors.toSet());
        Map<Integer, Integer> unsigned = new HashMap<>();
        career.squads().unsigned().forEach((id, seasons) -> {
            if (women.contains(id)) {
                unsigned.put(id, seasons);
            }
        });
        for (LeaguePlayer player : career.market().players().stream()
                .sorted(java.util.Comparator.comparingInt(LeaguePlayer::id)).toList()) {
            Contract contract = contracts.get(player.id());
            PlayerCondition condition = career.squads().conditions().get(player.id());
            int appearances = condition == null ? 0 : condition.appearances();
            int facilities = contract == null ? 1 : clubs.ground(contract.clubId()).pavilion();
            boolean fullTime = contract != null && contract.fullTime();
            boolean yours = contract != null && user.isPresent() && contract.clubId() == user.getAsInt();
            Coaching coached = contract == null ? Coaching.STANDARD
                    : coaching.getOrDefault(contract.clubId(), Coaching.STANDARD);
            LeaguePlayer older = Development.winter(player, appearances, facilities, fullTime, coached, random);
            // Contracts haven't run out yet, so this is whether they had a club when the season ended
            int seasonsUnsigned = contract != null ? 0
                    : career.squads().unsigned().getOrDefault(player.id(), 0) + 1;
            if (Development.retires(older, seasonsUnsigned, random)) {
                retired.add(player.id());
                gone.add(older);
                if (yours) {
                    news.add(new NewsItem(career.season(), 24, older.player().name() + " has retired, aged "
                            + older.age()));
                }
            } else {
                kept.add(older);
                if (seasonsUnsigned > 0) {
                    unsigned.put(player.id(), seasonsUnsigned);
                }
                int was = PlayerValuation.ability(player.player());
                int is = PlayerValuation.ability(older.player());
                if (yours && older.age() > Ageing.of(older.player()).peak() && was - is >= NOTICEABLE_DECLINE) {
                    faded.add(older.player().name() + " (" + older.age() + ", ability " + was + " to " + is + ")");
                }
            }
        }
        // One item, so that an old squad doesn't push the rest of the winter's news off the page
        if (!faded.isEmpty()) {
            news.add(new NewsItem(career.season(), 24, "Age caught up with some of your players over the winter: "
                    + String.join(", ", faded)));
        }
        MarketState market = career.market();
        MarketState moved = new MarketState(market.season(), kept, market.clubs(),
                market.contracts().stream().filter(c -> !retired.contains(c.playerId())).toList(),
                market.loans().stream().filter(l -> !retired.contains(l.playerId())).toList());
        Map<Integer, PlayerCondition> conditions = new HashMap<>(career.squads().conditions());
        retired.forEach(conditions::remove);
        Career wintered = career.withMarket(moved)
                .withSquads(career.squads().withConditions(conditions).withUnsigned(unsigned));
        return new Developed(wintered, gone, news);
    }

    /**
     * Contracts that run out, and the renewals and free signings of the clubs that must have a roster.
     */
    private Career contracts(Career career, List<NewsItem> news) {
        // The user renews their own players, who go if they haven't
        Newcomers newcomers = new Newcomers(career, repository, players);
        SeasonEnd end = ComputerMarket.endSeason(Treasury.sync(career), career.userClubs(),
                newcomers.stopgaps(WINTER_WEEK, 0), career.difficulty());
        for (int club : end.shortClubs()) {
            news.add(new NewsItem(career.season(), 24, repository.club(club).name()
                    + " can't find enough players to field a side"));
        }
        Career signed = career.withMarket(end.state())
                .withSquads(career.squads().withAcademy(newcomers.academy()));
        news.addAll(Transfers.news(signed, end.deals(), 24));
        return signed.withMoney(Treasury.postDeals(career.money(), end.deals(), career.season(), 24));
    }

    /**
     * @return the id for the next man the career makes: one above the highest a man has. Women's ids, from
     * {@link Women#FIRST_PLAYER_ID}, are left out, as their records are kept with the men's, so that a man's id is what
     * it would have been without them
     */
    static int nextPlayerId(Career career) {
        return everyId(career).filter(id -> id < Women.FIRST_PLAYER_ID).max().orElse(0) + 1;
    }

    /**
     * @return the id for the next woman the career makes: one above the highest anyone has, and never below
     * {@link Women#FIRST_PLAYER_ID}
     */
    static int nextWomanId(Career career) {
        return Math.max(everyId(career).max().orElse(0) + 1, Women.FIRST_PLAYER_ID);
    }

    /**
     * @return the id of every player the career knows of, past ones with a record included
     */
    private static IntStream everyId(Career career) {
        IntStream players = Stream.of(career.market().players().stream(),
                        career.world().amateurRosters().stream().flatMap(r -> r.players().stream()),
                        career.squads().academy().players(), career.women().players())
                .flatMap(s -> s).mapToInt(LeaguePlayer::id);
        return IntStream.concat(players, career.squads().records().keySet().stream().mapToInt(Integer::intValue));
    }

    /**
     * Everyone starts the season fit, with a little form, and nothing carried over from last season.
     */
    private Career freshConditions(Career career) {
        RandomGenerator random = Streams.of(career.seed(), Purpose.FORM, career.season(), 0);
        Map<Integer, PlayerCondition> conditions = new HashMap<>();
        Set<Integer> ids = new java.util.TreeSet<>();
        career.market().players().forEach(p -> ids.add(p.id()));
        career.world().amateurRosters().forEach(r -> r.players().forEach(p -> ids.add(p.id())));
        for (int id : ids) {
            conditions.put(id, PlayerCondition.atStartOfSeason(random));
        }
        return career.withSquads(career.squads().withConditions(conditions)
                .withDressingRoom(career.squads().dressingRoom().afterWinter()));
    }

    // The start of a season

    /**
     * Starts the season the career is in the off-season of: makes the fixture list, sets the boards' targets, takes
     * the clubs' memberships, sponsors and building decisions, and runs the pre-season transfer window.
     */
    Rolled begin(Career start) {
        int season = start.season();
        Career career = start;
        List<NewsItem> news = new ArrayList<>();
        Competition competition = career.competition();
        List<Fixture> fixtures = scheduler.schedule(season, competition.members(),
                new Clubs(repository, career).rivalries(),
                competition.lastFourDay(), competition.nextFixtureId(),
                Streams.of(career.seed(), Purpose.SCHEDULE, season, 0));
        career = career.withCompetition(competition.withFixtures(fixtures)
                .withNextFixtureId(competition.nextFixtureId() + fixtures.size()));
        career = WomensSeason.begin(career, repository);
        // Sponsors come first so the boards' idea of what a club takes in counts them
        career = sponsors(career);
        career = targets(career);
        career = shopWindow(career);
        career = buildings(career);
        career = preSeason(career, news);
        career = WomensWinter.preSeason(career, repository, players);
        career = career.withNews(List.of(new NewsItem(season, 0, "The " + season + " season is about to start")))
                .withNews(news);
        return new Rolled(career, List.of());
    }

    /**
     * The boards' targets, from where each club's wage bill ranks, and the market's wage budgets they set. This runs
     * after the sponsors are signed, because their fees are part of what a club expects to take in.
     */
    private Career targets(Career career) {
        Clubs clubs = new Clubs(repository, career);
        MarketBook book = MarketBook.open(Treasury.sync(career), 0);
        List<ClubOutlook> outlooks = new ArrayList<>();
        Map<Integer, Map<CompetitionFormat, Integer>> days = homeDays(career);
        for (var entry : career.competition().divisions().entrySet()) {
            int clubId = entry.getKey();
            Division division = entry.getValue();
            TierEconomics tier = TierEconomics.of(division);
            long sponsors = career.money().sponsorships().getOrDefault(clubId, List.of()).stream()
                    .filter(s -> s.activeIn(career.season())).mapToLong(Sponsorship::annualFee).sum();
            // The crowds the club's following should bring, rather than a share of its seats, so that the wages a
            // board allows follow its club's popularity and not only the size of its ground
            Concessions spend = Concessions.of(division,
                    career.money().popularity().getOrDefault(clubId, Popularity.ORDINARY),
                    career.money().sponsorships().getOrDefault(clubId, List.of()), career.season());
            long gates = HomeTakings.expected(clubs.support(clubId), career.money().ticketPrices(clubId, division),
                    clubs.capacity(clubId), spend, days.getOrDefault(clubId, Map.of()));
            long members = FinanceEngine.memberships(clubs.support(clubId)).amount();
            outlooks.add(new ClubOutlook(clubId, division, book.wageBill(clubId),
                    tier.centralMoney() + sponsors + gates + members, career.money().finances().get(ClubIds.clubOf(clubId)).balance()));
        }
        outlooks.sort(java.util.Comparator.comparingInt(ClubOutlook::clubId));
        List<SeasonTargets> targets = new ArrayList<>(Board.setTargets(outlooks));
        targets.addAll(womensTargets(career, repository));
        return career.withManagement(JobMarket.withTargets(career.management(), targets));
    }

    /**
     * The women's sides' boards' targets, ranked among the women's sides alone so that the men's are as they were. A
     * board reckons on its division's central money and the gates its side's following should bring; the club's
     * sponsors and members are counted once, with its men's side.
     */
    static List<SeasonTargets> womensTargets(Career career, ClubRepository repository) {
        if (career.women().divisions().isEmpty()) {
            return List.of();
        }
        Career view = WomensSeason.view(career);
        Clubs clubs = new Clubs(repository, view);
        Map<Integer, Map<CompetitionFormat, Integer>> days = homeDays(view);
        MarketBook book = MarketBook.open(view.market(), 0);
        Map<Division, Long> commercial = WomensMoney.commercial(career);
        List<ClubOutlook> outlooks = new ArrayList<>();
        career.women().divisions().forEach((side, division) -> {
            int club = ClubIds.clubOf(side);
            ClubFinances finances = career.money().finances().get(club);
            Concessions spend = Concessions.of(division,
                    career.money().popularity().getOrDefault(club, Popularity.ORDINARY),
                    career.money().sponsorships().getOrDefault(club, List.of()), career.season());
            long gates = HomeTakings.expected(clubs.support(side), view.money().ticketPrices(side, division),
                    clubs.capacity(side), spend, days.getOrDefault(side, usualHomeDays(view, division)));
            outlooks.add(new ClubOutlook(side, division, book.wageBill(side), TierEconomics.of(division).centralMoney()
                    + commercial.getOrDefault(division.standing(), 0L) + gates,
                    finances == null ? 0 : finances.balance()));
        });
        outlooks.sort(java.util.Comparator.comparingInt(ClubOutlook::clubId));
        return Board.setTargets(outlooks);
    }

    /**
     * @return the days of league cricket a side of the division has at home in a season, before its fixtures are made:
     * half its matches against the rest, once in each format
     */
    private static Map<CompetitionFormat, Integer> usualHomeDays(Career career, Division division) {
        long sides = career.competition().divisions().values().stream().filter(d -> d == division).count();
        int home = (int) ((sides - 1) / 2);
        Map<CompetitionFormat, Integer> days = new EnumMap<>(CompetitionFormat.class);
        for (CompetitionFormat format : CompetitionFormat.values()) {
            days.put(format, format == CompetitionFormat.FOUR_DAY ? 4 * home : home);
        }
        return days;
    }

    /**
     * @return the days of league cricket each club has at home this season, by format, counting four for a four-day
     * match
     */
    private static Map<Integer, Map<CompetitionFormat, Integer>> homeDays(Career career) {
        Map<Integer, Map<CompetitionFormat, Integer>> days = new HashMap<>();
        for (Fixture fixture : career.competition().fixtures()) {
            if (fixture.season() != career.season() || fixture.isCup() || fixture.neutralVenue()) {
                continue;
            }
            days.computeIfAbsent(fixture.homeClubId(), _ -> new EnumMap<>(CompetitionFormat.class))
                    .merge(fixture.format(), fixture.format() == CompetitionFormat.FOUR_DAY ? 4 : 1, Integer::sum);
        }
        return days;
    }

    /**
     * Ticket prices for the season, and members' money, which comes in before it starts.
     */
    private Career shopWindow(Career career) {
        Clubs clubs = new Clubs(repository, career);
        Map<Integer, TicketPrices> prices = new HashMap<>(career.money().ticketPrices());
        Money money = career.money();
        for (int clubId : career.competition().divisions().keySet().stream().sorted().toList()) {
            prices.put(clubId, choices.of(clubId).ticketPrices(career, clubId));
            money = Treasury.post(money, clubId, career.season(), 0,
                    List.of(FinanceEngine.memberships(clubs.support(clubId))));
        }
        return career.withMoney(money.withTicketPrices(prices));
    }

    /**
     * Fills each club's vacant sponsorship slots from the offers that come in.
     */
    private Career sponsors(Career career) {
        int season = career.season();
        RandomGenerator random = Streams.of(career.seed(), Purpose.SPONSORS, season, 0);
        Map<Integer, List<Sponsorship>> all = new HashMap<>(career.money().sponsorships());
        Set<String> taken = new HashSet<>();
        all.values().forEach(deals -> deals.forEach(d -> taken.add(d.sponsor())));
        Clubs clubs = new Clubs(repository, career);
        for (int clubId : career.competition().divisions().keySet().stream().sorted().toList()) {
            List<Sponsorship> deals = new ArrayList<>(all.getOrDefault(clubId, List.of()));
            Division division = career.competition().divisions().get(clubId);
            Popularity popularity = career.money().popularity().getOrDefault(clubId, Popularity.ORDINARY);
            for (SponsorSlot slot : SponsorshipMarket.vacant(clubs.ground(clubId), deals, season)) {
                List<SponsorOffer> offers = SponsorshipMarket.offers(slot, division, popularity, 0, taken, random);
                choices.of(clubId).sponsor(career, clubId, slot, offers).ifPresent(offer -> {
                    deals.add(Sponsorship.of(offer, season, division));
                    taken.add(offer.sponsor());
                });
            }
            all.put(clubId, deals);
        }
        return career.withMoney(career.money().withSponsorships(all));
    }

    /**
     * Starts the building each club decides on, if any, paying for it from cash or a bank loan. A club with money to
     * spare may start more than one work, each paid in cash.
     */
    private Career buildings(Career career) {
        Career current = career;
        for (int clubId : career.competition().divisions().keySet().stream().sorted().toList()) {
            for (int started = 0; started < MOST_WORKS_STARTED; started++) {
                var plan = choices.of(clubId).building(current, clubId);
                if (plan.isEmpty()) {
                    break;
                }
                Money money = current.money();
                var built = ComputerClubPolicy.build(plan.get(), money.stadiums().get(clubId),
                        money.finances().get(clubId), current.competition().divisions().get(clubId), current.season(),
                        current.week());
                Map<Integer, Stadium> stadiums = new HashMap<>(money.stadiums());
                stadiums.put(clubId, built.stadium());
                Map<Integer, ClubFinances> finances = new HashMap<>(money.finances());
                finances.put(clubId, built.finances());
                current = current.withMoney(money.withStadiums(stadiums).withFinances(finances));
            }
        }
        return current;
    }

    /**
     * The pre-season transfer window: a few rounds of the computer clubs' business, then signing for any club short of a
     * side.
     */
    private Career preSeason(Career career, List<NewsItem> news) {
        Career current = career;
        List<Bid> approaches = new ArrayList<>();
        for (int round = 0; round < PRE_SEASON_ROUNDS; round++) {
            MarketState state = Treasury.sync(current);
            Newcomers newcomers = new Newcomers(current, repository, players);
            MarketRound traded = ComputerMarket.trade(state, 0, current.userClubs(),
                    Streams.of(current.seed(), Purpose.MARKET, current.season(), 0, round),
                    newcomers.stopgaps(0, round), current.difficulty());
            Career moved = current.withMarket(traded.state())
                    .withSquads(current.squads().withAcademy(newcomers.academy()));
            news.addAll(Transfers.news(moved, traded.deals(), 0));
            approaches.addAll(traded.approaches());
            current = moved.withMoney(Treasury.postDeals(current.money(), traded.deals(), current.season(), 0));
        }
        MarketBook book = MarketBook.open(Treasury.sync(current), 0);
        Newcomers newcomers = new Newcomers(current, repository, players);
        Stopgaps stopgaps = newcomers.stopgaps(0, PRE_SEASON_ROUNDS);
        for (var club : book.clubs()) {
            ComputerMarket.fillRoster(book, club.clubId(), stopgaps);
        }
        Career filled = current.withMarket(book.state())
                .withSquads(current.squads().withAcademy(newcomers.academy()));
        // Those signed to keep the user's squad able to play would otherwise appear unannounced
        news.addAll(Transfers.news(filled, book.deals(), 0));
        news.addAll(Transfers.approachNews(filled, Desk.best(approaches), 0));
        return filled.withMoney(Treasury.postDeals(current.money(), book.deals(),
                current.season(), 0)).withSquads(filled.squads().withDesk(
                        filled.squads().desk().withApproaches(Desk.best(approaches))));
    }
}
