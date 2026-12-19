package org.merrihurst.subtletungsten.league.career;

import com.google.common.base.Preconditions;
import org.merrihurst.subtletungsten.engine.Groundkeeping;
import org.merrihurst.subtletungsten.league.board.JobMarket;
import org.merrihurst.subtletungsten.league.board.JobUpdate;
import org.merrihurst.subtletungsten.league.board.ManagementState;
import org.merrihurst.subtletungsten.league.commerce.UserFinance;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.league.cricket.CricketLineUp;
import org.merrihurst.subtletungsten.league.cricket.FixtureSetup;
import org.merrihurst.subtletungsten.league.cricket.FixtureSide;
import org.merrihurst.subtletungsten.league.cricket.FixtureSimulator;
import org.merrihurst.subtletungsten.league.event.EventPlayer;
import org.merrihurst.subtletungsten.league.event.PlayedFixture;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.Popularity;
import org.merrihurst.subtletungsten.league.finance.Stadium;
import org.merrihurst.subtletungsten.league.finance.StaffBudget;
import org.merrihurst.subtletungsten.league.market.ComputerMarket;
import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.merrihurst.subtletungsten.league.market.MarketState;
import org.merrihurst.subtletungsten.league.sport.Sport;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.league.squad.PlayerModel;
import org.merrihurst.subtletungsten.league.squad.SeasonDays;
import org.merrihurst.subtletungsten.league.versus.Sides;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.league.world.ClubRoster;
import org.merrihurst.subtletungsten.league.world.GeneratedWorld;
import org.merrihurst.subtletungsten.league.world.WorldGenerator;
import org.merrihurst.subtletungsten.league.world.YoungPlayers;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchFitness;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Reserves;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.OptionalInt;
import java.util.function.BooleanSupplier;
import java.util.function.LongFunction;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Founds careers and moves them on. It holds no career: every call is given one and returns the next, so it can't be
 * in the middle of anything, and never needs a lock.
 */
@Component
public final class CareerEngine {

    /**
     * The most weeks one call plays before it stops to say so, which is more than a season, so only a career with
     * nothing to ask of the user ever reaches it.
     */
    static final int MOST_TICKS = 30;

    /**
     * The week the user is told that contracts are about to run out, with two weeks left to renew them.
     */
    static final int RENEWALS_FROM = 22;

    private final ClubRepository repository;
    private final YoungPlayers players;
    private final Sport sport;
    private final PlayerModel model;
    private final WorldGenerator worlds;
    // The user's own fixtures are cricket matches played in the app, which the simulator sums up and forecasts, while
    // every other fixture is the event player's, so that a test can stand in a quicker sport for those alone.
    private final FixtureSimulator simulator;
    private final EventPlayer events;
    private final Beginnings beginnings;
    private final ComputerChoices computer;
    private final UserClubChoices user;
    private final MoneyObserver observer;

    @Autowired
    public CareerEngine(ClubRepository repository, YoungPlayers players, Sport sport, WorldGenerator worlds,
                        FixtureSimulator simulator, EventPlayer events, Beginnings beginnings, ComputerChoices computer,
                        UserClubChoices user) {
        this(repository, players, sport, worlds, simulator, events, beginnings, computer, user, MoneyObserver.NONE);
    }

    private CareerEngine(ClubRepository repository, YoungPlayers players, Sport sport, WorldGenerator worlds,
                         FixtureSimulator simulator, EventPlayer events, Beginnings beginnings, ComputerChoices computer,
                         UserClubChoices user, MoneyObserver observer) {
        this.repository = repository;
        this.players = players;
        this.sport = sport;
        this.model = sport.players();
        this.worlds = worlds;
        this.simulator = simulator;
        this.events = events;
        this.beginnings = beginnings;
        this.computer = computer;
        this.user = user;
        this.observer = observer;
    }

    /**
     * @return an engine over the same things that tells the observer each week's money before the ledgers are trimmed,
     * which is how the economy report sees what clubs earn and spend
     */
    public CareerEngine observing(MoneyObserver watcher) {
        return new CareerEngine(repository, players, sport, worlds, simulator, events, beginnings, computer, user,
                watcher);
    }

    /**
     * The user makes their side's choices and, if it's a club's women's side, the club's business too, while the
     * computer picks the club's men's side.
     */
    private Matchmaking.ClubChoicesFor choicesFor(Career career) {
        OptionalInt side = career.userClub();
        OptionalInt business = career.userBusiness();
        ClubChoices businessOnly = new BusinessChoices(user, computer);
        return id -> side.isPresent() && side.getAsInt() == id ? user
                : business.isPresent() && business.getAsInt() == id ? businessOnly : computer;
    }

    // Founding

    /**
     * Starts a career in its off-season, with the season's fixtures made and the pre-season window done.
     *
     * @param club the club the user takes over, or empty for an unknown manager given a National League club
     */
    public Career found(String userName, OptionalInt club, long seed) {
        List<Club> pyramid = repository.clubs();
        Beginning beginning = beginnings.begin(pyramid, seed);
        int season = beginning.firstSeason();
        GeneratedWorld generated = worlds.generate(pyramid, beginning.divisions(), season,
                Streams.of(seed, Purpose.WORLD, season, 0));
        List<ClubRoster> professional = generated.rosters().stream().filter(r -> r.clubId() < ClubIds.FIRST_AMATEUR)
                .toList();
        List<ClubRoster> amateur = generated.rosters().stream().filter(r -> r.clubId() >= ClubIds.FIRST_AMATEUR)
                .toList();
        List<LeaguePlayer> everyone = Stream.concat(
                professional.stream().flatMap(r -> r.players().stream()), generated.freeAgents().stream()).toList();
        List<Contract> contracts = professional.stream().flatMap(r -> r.contracts().stream()).toList();

        Map<Integer, ClubFinances> finances = new HashMap<>();
        Map<Integer, Stadium> stadiums = new HashMap<>();
        Map<Integer, StaffBudget> staff = new HashMap<>();
        Map<Integer, Popularity> popularity = new HashMap<>();
        for (Club c : pyramid) {
            long wages = contracts.stream().filter(k -> k.clubId() == c.id()).mapToLong(Contract::annualWage).sum();
            finances.put(c.id(), ClubFinances.opening(c.id(),
                    beginning.openingBalances().getOrDefault(c.id(), wages / 4)));
            stadiums.put(c.id(), Stadium.of(beginning.grounds().getOrDefault(c.id(), repository.ground(c.id()))));
            staff.put(c.id(), StaffBudget.standard(beginning.divisions().get(c.id())));
            popularity.put(c.id(), beginning.popularity().getOrDefault(c.id(), Popularity.ORDINARY));
        }
        Money money = new Money(finances, Map.of(), stadiums, popularity, Map.of(), staff, Map.of());

        RandomGenerator form = Streams.of(seed, Purpose.FORM, season, 0);
        Map<Integer, PlayerCondition> conditions = new HashMap<>();
        java.util.stream.Stream.concat(everyone.stream(), amateur.stream().flatMap(r -> r.players().stream()))
                .sorted(Comparator.comparingInt(LeaguePlayer::id))
                .forEach(p -> conditions.put(p.id(), sport.conditioning().atStartOfSeason(form)));

        RandomGenerator board = Streams.of(seed, Purpose.BOARD, season, 0);
        // A women's side the user starts at is put among the clubs, and the rest are given managers once they exist
        Map<Integer, Division> start = new HashMap<>(beginning.divisions());
        if (club.isPresent() && ClubIds.categoryOf(club.getAsInt()) == Category.WOMEN) {
            Division side = beginnings.women(seed, season).startingDivisions().get(club.getAsInt());
            if (side == null) {
                throw new IllegalArgumentException("No side " + club.getAsInt());
            }
            start.put(club.getAsInt(), side);
        }
        ManagementState management = club.isPresent()
                ? JobMarket.startAt(season, userName, club.getAsInt(), start, board)
                : JobMarket.startUnknown(season, userName, beginning.divisions(), board);

        Career career = new Career(seed, season, 0, userName,
                new World(generated.amateurClubs(), generated.amateurGrounds(), amateur, beginning.history()),
                new MarketState(season, everyone, List.of(), contracts, List.of()),
                new Squads(conditions, Map.of(), Desk.EMPTY),
                new Competition(beginning.divisions(), List.of(), List.of(), List.of(), CupState.start(), List.of(), 1,
                        beginning.honours()),
                // Nulls for what a new career starts without, which Career fills in, and its id and staff come later
                money, management, List.of(), List.of(), null, List.of(), null, null, null, null, sport);
        career = Groundspeople.found(career);
        career = CoachingStaff.found(career);
        career = Academies.found(career, repository, players, model);
        career = WomensMoney.opened(WomensSides.managed(WomensSides.amateurs(WomensSides.found(career, repository,
                worlds, beginnings), worlds)));
        career = career.withMarket(Treasury.sync(career));
        career = withStarsFollowing(career);
        Rollover rollover = new Rollover(repository, players, model,
                new Weekly(repository, players, events, simulator, choicesFor(career), observer), choicesFor(career));
        Career begun = UserFinance.withOffers(rollover.begin(career).career());
        return begun.withNews(List.of(new NewsItem(season, 0, "You are the new manager of "
                + new Clubs(repository, begun).club(begun.userClub().orElseThrow()).name())));
    }

    /**
     * The pre-history's following comes from results and cup runs alone, since it has no players, while an established
     * club's is lifted too by its stars and the ups and downs of a season, and that is the level crowds are anchored on
     * ({@link Popularity#TYPICAL}). So each club is given what its own generated stars add, and the settling, or a
     * career's first season would take less at the gate, and its boards budget for less, than the seasons after it.
     */
    static Career withStarsFollowing(Career career) {
        // The off-season's book, which is the one founding hands to the pre-season window
        MarketBook book = MarketBook.open(career.market(), 0);
        Map<Integer, Popularity> popularity = new HashMap<>(career.money().popularity());
        for (var club : book.clubs()) {
            int stars = WeeklyBoards.stars(book, club.clubId(), club.division());
            popularity.computeIfPresent(club.clubId(), (_, liked) -> liked.established(stars));
        }
        return career.withMoney(career.money().withPopularity(popularity));
    }

    // Continue

    /**
     * Moves the world on until the next thing the user must decide, or has arrived at.
     *
     * @param matches finds a match the user is playing by its id
     */
    public Advance advance(Career start, LongFunction<Optional<Match>> matches) {
        return advance(start, matches, MOST_TICKS);
    }

    /**
     * Like {@link #advance(Career, LongFunction)}, but stops after at most so many weeks, which lets the economy report
     * look at a career between them.
     */
    public Advance advance(Career start, LongFunction<Optional<Match>> matches, int mostTicks) {
        Career career = start;
        List<Advance.Result> played = new ArrayList<>();
        for (int tick = 0; tick < mostTicks; tick++) {
            Blocked blocked = blocked(career, matches);
            career = blocked.career();
            if (blocked.decision() != null) {
                return new Advance(career, blocked.decision(), played);
            }
            // Read after blocked, which has taken in the result of a match of the user's that's over
            boolean ownWeek = !own(career).isEmpty();
            int week = career.week();
            int season = career.season();
            Ticked ticked = tick(career, ownWeek);
            career = ticked.career();
            played.addAll(ticked.played());
            if (!ticked.arrivals().isEmpty()) {
                return new Advance(career, first(ticked.arrivals()), played);
            }
            // The hub shows the user's results between one match and the next, rather than Continue passing them by
            if (ownWeek) {
                return new Advance(career, new Decision.OwnWeekPlayed(season, week), played);
            }
        }
        return new Advance(career, new Decision.Paused(career.season(), career.week()), played);
    }

    /**
     * The market's notices come after the job and the season, and among them the one-off ones first: the window's last
     * week and the contracts running out are each told only in the week they happen, whereas a bid is told again each
     * week it stands, and the hub lists every bid beside whichever notice stopped Continue.
     *
     * @return the arrival that matters most: losing the job, then an offer of another, a new season, the window
     *         closing, contracts expiring, a bid, then the rest
     */
    static Decision first(List<Decision> arrivals) {
        return arrivals.stream().min(Comparator.comparingInt(CareerEngine::rank)).orElseThrow();
    }

    private static int rank(Decision decision) {
        return switch (decision) {
            case Decision.Sacked _ -> 0;
            case Decision.JobOffered _ -> 1;
            case Decision.NewSeason _ -> 2;
            case Decision.WindowClosing _ -> 3;
            case Decision.ContractsExpiring _ -> 4;
            case Decision.BidReceived _ -> 5;
            default -> 6;
        };
    }

    /**
     * The League makes a club that has just come up give enough of its players full-time contracts, which the user would
     * otherwise have done themselves in the pre-season window.
     */
    private Career professionalised(Career career) {
        OptionalInt club = career.userClub();
        // A women's side's contracts aren't the League's business until the women's money is
        if (club.isEmpty() || career.userCategory() != Category.MEN) {
            return career;
        }
        MarketBook book = MarketBook.open(Treasury.sync(career), 0);
        ComputerMarket.professionalise(book, club.getAsInt());
        if (book.deals().isEmpty()) {
            return career;
        }
        return career.withMarket(book.state()).withNews(List.of(new NewsItem(career.season(), 0,
                "The League's rules obliged you to put " + book.deals().size()
                        + " players on full-time contracts")));
    }

    private record Ticked(Career career, List<Advance.Result> played, List<Decision> arrivals) {
    }

    /**
     * One week, with the user's own money business around it: offers they left alone lapse before it, and what it
     * brought in or finished is told after.
     *
     * @param holdSeasonEnd whether a last week leaves the season to end at the next tick, so that the hub can show how
     *                      the user's last matches went before Continue goes on to the season's review
     */
    private Ticked tick(Career start, boolean holdSeasonEnd) {
        Career career = UserFinance.lapse(start);
        Ticked ticked = week(career, holdSeasonEnd);
        UserFinance.Result finance = UserFinance.afterTick(career, ticked.career());
        List<Decision> arrivals = new ArrayList<>(ticked.arrivals());
        arrivals.addAll(finance.arrivals());
        return new Ticked(finance.career(), ticked.played(), arrivals);
    }

    private Ticked week(Career career, boolean holdSeasonEnd) {
        Matchmaking.ClubChoicesFor choices = choicesFor(career);
        Weekly weekly = new Weekly(repository, players, events, simulator, choices, observer);
        if (career.week() == 0) {
            return new Ticked(weekly.drawCup(professionalised(career).at(career.season(), 1)), List.of(), List.of());
        }
        if (seasonPlayed(career)) {
            // The last week was played at the tick before, which held the season's end for the hub
            Rollover.Rolled rolled = roll(career, weekly, choices);
            return new Ticked(rolled.career(), List.of(), rolled.arrivals());
        }
        Weekly.Played week = weekly.play(career);
        List<Decision> arrivals = new ArrayList<>(week.arrivals());
        Career next = week.career();
        if (seasonPlayed(next) && !holdSeasonEnd) {
            Rollover.Rolled rolled = roll(next, weekly, choices);
            arrivals.addAll(rolled.arrivals());
            next = rolled.career();
        } else if (!seasonPlayed(next)) {
            next = weekly.drawCup(next);
            if (next.week() == 13) {
                arrivals.add(new Decision.WindowClosing(13));
            }
            if (next.week() == RENEWALS_FROM) {
                int expiring = UserMarket.expiring(WomensSeason.forUser(next));
                if (expiring > 0) {
                    arrivals.add(new Decision.ContractsExpiring(expiring));
                }
            }
        }
        return new Ticked(next, week.played().stream()
                .map(r -> new Advance.Result(career.season(), career.week(), r)).toList(), arrivals);
    }

    private Rollover.Rolled roll(Career career, Weekly weekly, Matchmaking.ClubChoicesFor choices) {
        Rollover.Rolled rolled = new Rollover(repository, players, model, weekly, choices)
                .roll(career);
        // A career saved before there were women's sides gets them as its next season begins
        Career next = WomensSeason.begin(WomensSides.managed(WomensSides.amateurs(
                WomensSides.found(rolled.career(), repository, worlds, beginnings), worlds)), repository);
        return new Rollover.Rolled(next, rolled.arrivals());
    }

    /**
     * @return whether the career has played its season's last week, and waits for the season to end
     */
    public static boolean seasonPlayed(Career career) {
        return career.week() > SeasonCalendar.WEEKS;
    }

    // The user's own fixtures

    /**
     * @return what's holding Continue up, if anything, without changing the career
     */
    public Optional<Decision> pending(Career career, LongFunction<Optional<Match>> matches) {
        return Optional.ofNullable(blocked(career, matches).decision());
    }

    private record Blocked(Career career, Decision decision) {
    }

    /**
     * Sends any cup tie the user played and rain washed out to its reserve day, as a simulated one would go.
     *
     * @return the career with each such fixture waiting to be played again
     */
    public Career withReserveDays(Career career, LongFunction<Optional<Match>> matches) {
        if (career.userClub().isEmpty() || career.week() < 1) {
            return career;
        }
        Career updated = career;
        for (Fixture fixture : own(career)) {
            Optional<OwnFixture> own = updated.own().stream()
                    .filter(o -> o.fixtureId() == fixture.id() && fixture.isCup() && !o.isSimulated()
                            && o.result() == null && o.washedOutDays() == null)
                    .findFirst();
            Optional<Match> match = own.flatMap(o -> matches.apply(o.matchId()))
                    .filter(m -> m.isComplete() && m.result().noResult());
            if (match.isPresent()) {
                PlayedFixture first = simulator.playedOf(setup(updated, fixture, own.get()), match.get());
                OwnFixture waiting = own.get().washedOut(first.result().daysPlayed(), first.injured());
                updated = updated.withOwn(updated.own().stream()
                        .map(o -> o.fixtureId() == fixture.id() ? waiting : o)
                        .toList());
            }
        }
        return updated;
    }

    /**
     * @return whether the user is yet to finish playing a fixture on its reserve day
     */
    public boolean isReserveDay(Career career, long fixtureId) {
        return career.own().stream().anyMatch(o -> o.fixtureId() == fixtureId && o.washedOutDays() != null);
    }

    /**
     * Whether the user's own fixtures this week hold things up, taking in the result of one whose match is over.
     */
    private Blocked blocked(Career start, LongFunction<Optional<Match>> matches) {
        Career career = withReserveDays(start, matches);
        OptionalInt club = career.userClub();
        if (club.isEmpty() || career.week() < 1) {
            return new Blocked(career, null);
        }
        for (Fixture fixture : own(career)) {
            Optional<OwnFixture> chosen = career.own().stream().filter(o -> o.fixtureId() == fixture.id()).findFirst();
            if (chosen.isEmpty()) {
                return new Blocked(career, new Decision.OwnFixture(fixture));
            }
            OwnFixture own = chosen.get();
            if (own.isSimulated() || own.result() != null) {
                continue;
            }
            if (own.awaitsReserveDay()) {
                return new Blocked(career, new Decision.OwnFixture(fixture));
            }
            Optional<Match> match = matches.apply(own.matchId());
            if (match.isEmpty() || !match.get().isComplete()) {
                return new Blocked(career, new Decision.AwaitingMatch(fixture, own.matchId()));
            }
            PlayedFixture played = own.washedOutDays() == null
                    ? simulator.playedOf(setup(career, fixture, own), match.get())
                    : simulator.playedOnReserveDay(setup(career, fixture, own), match.get(), own.washedOutDays(),
                            own.injured());
            career = career.withOwn(career.own().stream()
                    .map(o -> o.fixtureId() == fixture.id() ? o.withResult(played.result(), played.injured()) : o)
                    .toList());
        }
        return new Blocked(career, null);
    }

    /**
     * @return whether the user has a fixture of their own still to be played this week, and the others' haven't been
     * decided ahead of it
     */
    public boolean wantsDecidingAhead(Career career) {
        return career.week() >= 1 && career.decided().isEmpty() && own(career).stream()
                .anyMatch(f -> career.own().stream()
                        .noneMatch(o -> o.fixtureId() == f.id() && (o.isSimulated() || o.result() != null)));
    }

    /**
     * Plays as much of the week as doesn't wait on the user's fixtures, so that the other clubs' results are in the
     * tables and on the fixtures page while the user plays theirs, rather than only once the week is over. It's the
     * slow part of a week and changes nothing, so it can be done outside the career's lock, with {@link #withDecided}
     * to take in what it comes to.
     *
     * @param cancelled whether to give up, which leaves nothing decided
     * @return the fixtures decided, or none if cancelled
     */
    public List<DecidedFixture> decideAhead(Career career, BooleanSupplier cancelled) {
        Set<Long> waiting = own(career).stream().map(Fixture::id).collect(Collectors.toSet());
        return new Weekly(repository, players, events, simulator, choicesFor(career), observer)
                .decideAhead(career, waiting, cancelled);
    }

    /**
     * Takes in what {@link #decideAhead} came to, unless the career has since moved on. The week takes the fixtures as
     * they are, so they're what it would have played anyway, unless the user has done business with one of those clubs:
     * the fixtures have been played by then, as one of the user's own would have been, and stand.
     *
     * @param current  the career as it is now
     * @param snapshot the career the fixtures were decided from
     * @return the current career with the results, or itself if they're for another week, club or career, or it has
     * results already
     */
    public Career withDecided(Career current, Career snapshot, List<DecidedFixture> decided) {
        boolean same = Objects.equals(current.id(), snapshot.id()) && current.season() == snapshot.season()
                && current.week() == snapshot.week() && current.userClub().equals(snapshot.userClub());
        if (!same || !current.decided().isEmpty() || decided.isEmpty()) {
            return current;
        }
        // The women's results belong to the women's competition, whose tables are made from its own results
        List<FixtureResult> results = new ArrayList<>(current.competition().results());
        Women women = current.women();
        List<FixtureResult> womens = new ArrayList<>(women.competition().results());
        decided.forEach(d -> (WomensSeason.isWomens(d.result().fixtureId()) ? womens : results)
                .add(d.result().slim()));
        return current.withCompetition(current.competition().withResults(results))
                .withWomen(new Women(women.competition().withResults(womens), women.market(), women.outside()))
                .withDecided(decided);
    }

    /**
     * @return the fixtures this week involving the user's club, in the order they're played
     */
    List<Fixture> own(Career career) {
        OptionalInt club = career.userClub();
        if (club.isEmpty()) {
            return List.of();
        }
        return WomensSeason.forUser(career).competition().fixtures().stream()
                .filter(f -> f.week() == career.week() && f.involves(club.getAsInt()))
                .sorted(Comparator.comparingInt(SeasonDays::start).thenComparingLong(Fixture::id)).toList();
    }

    /**
     * Has the user's fixture simulated like any other, for the week to play.
     */
    public Career simulateOwn(Career career, long fixtureId) {
        requireOwn(career, fixtureId);
        List<OwnFixture> own = new ArrayList<>(career.own().stream().filter(o -> o.fixtureId() != fixtureId).toList());
        own.add(OwnFixture.simulated(fixtureId));
        return career.withOwn(own);
    }

    /**
     * The sides picked for the user's fixture, and what a match needs to be made of them.
     *
     * @param playerTeam the user's club's team, in the form it takes into the match
     * @param opposition the other's
     * @param weather    the fixture's weather, which its simulation would draw
     * @param surface    the pitch the ground prepares for it
     * @param coin       which way the coin lands, if the user tosses it
     * @param fitness    the players' carried tiredness and chances of injury, as a simulation would have them
     * @param ground     where it's played
     * @param reserves   who each side can bring on for a concussed batter
     */
    public record OwnMatch(Fixture fixture, Team playerTeam, Team opposition, MatchType type, MatchWeather weather,
                           PitchSurface surface, Toss.Coin coin, OwnFixture link, MatchFitness fitness,
                           MatchGround ground, Reserves reserves) {
    }

    /**
     * The weather and pitch a fixture starts in.
     */
    public record Conditions(MatchType type, MatchWeather weather, PitchSurface surface) {
    }

    /**
     * @return the weather and pitch the fixture will start in, whether the user plays it or it's simulated: they come
     * from the fixture's seed alone, so they're known before the sides are picked and don't depend on who's picked
     */
    public Conditions conditionsOf(Career whole, Fixture fixture) {
        Career career = WomensSeason.forUser(whole);
        int seed = FixtureSimulator.seedFor(career.seed(), fixture.id());
        MatchType type = FixtureSetup.matchType(fixture.format());
        Clubs clubs = new Clubs(repository, career);
        Groundkeeping keeping = clubs.groundkeeping(fixture);
        MatchWeather weather = isReserveDay(career, fixture.id())
                ? simulator.reserveDayWeatherOf(type, keeping, seed) : simulator.weatherOf(type, keeping, seed);
        return new Conditions(type, weather,
                Pitches.of(career, clubs, fixture).surface(seed));
    }

    /**
     * Picks the sides for the user's fixture, so that it can be played as a {@link Match}. Nothing is changed until
     * {@link #linked} says what match was made.
     */
    public OwnMatch prepareOwn(Career whole, long fixtureId) {
        Fixture fixture = requireOwn(whole, fixtureId);
        Career career = WomensSeason.forUser(whole);
        int mine = career.userClub().orElseThrow();
        Clubs clubs = new Clubs(repository, career);
        MarketBook book = MarketBook.open(career.market(), career.week());
        Matchmaking matchmaking = new Matchmaking(career, clubs, book, choicesFor(career)::of);
        Matchmaking.Picked home = matchmaking.pick(Sides.home(fixture), Sides.away(fixture), fixture,
                career.squads().conditions());
        Matchmaking.Picked away = matchmaking.pick(Sides.away(fixture), Sides.home(fixture), fixture,
                career.squads().conditions());
        RandomGenerator form = Streams.of(career.seed(), Purpose.FORM, career.season(), career.week(),
                Math.toIntExact(fixture.id()));
        // The carried form is drawn home side first, as in Matchmaking, then the match's own, away side first, as in a
        // simulation: so the user plays the fixture a simulation would have
        Team homeTeam = CricketLineUp.team(home.selection(), home.roster(), clubs.club(Sides.home(fixture)).name(),
                Sides.home(fixture), form);
        Team awayTeam = CricketLineUp.team(away.selection(), away.roster(), clubs.club(Sides.away(fixture)).name(),
                Sides.away(fixture), form);
        int seed = FixtureSimulator.seedFor(career.seed(), fixture.id());
        List<Team> formed = FixtureSimulator.formed(homeTeam, awayTeam, seed);
        boolean userHome = Sides.home(fixture) == mine;
        MatchType type = FixtureSetup.matchType(fixture.format());
        OwnFixture link = new OwnFixture(fixtureId, 1, home.selection().xi(), home.selection().keeperId(),
                away.selection().xi(), away.selection().keeperId(), null);
        boolean reserveDay = isReserveDay(career, fixtureId);
        Conditions conditions = conditionsOf(whole, fixture);
        FixtureSetup setup = matchmaking.setup(fixture, home, away, career.squads().conditions());
        return new OwnMatch(fixture, formed.get(userHome ? 0 : 1), formed.get(userHome ? 1 : 0), type,
                conditions.weather(), conditions.surface(),
                reserveDay ? FixtureSimulator.reserveDayCoinOf(seed) : FixtureSimulator.coinOf(seed), link,
                FixtureSimulator.fitnessOf(setup), clubs.venue(fixture), FixtureSimulator.reservesOf(setup));
    }

    /**
     * Records that the user is playing their fixture in a match.
     */
    public Career linked(Career career, OwnMatch prepared, long matchId) {
        OwnFixture link = prepared.link();
        List<OwnFixture> own = new ArrayList<>(career.own().stream()
                .filter(o -> o.fixtureId() != link.fixtureId()).toList());
        // What the washed-out attempt left is kept for the reserve day
        Optional<OwnFixture> before = career.own().stream()
                .filter(o -> o.fixtureId() == link.fixtureId() && o.washedOutDays() != null).findFirst();
        own.add(new OwnFixture(link.fixtureId(), matchId, link.homeXi(), link.homeKeeper(), link.awayXi(),
                link.awayKeeper(), null, before.map(OwnFixture::injured).orElse(Set.of()),
                before.map(OwnFixture::washedOutDays).orElse(null)));
        return career.withOwn(own);
    }

    private Fixture requireOwn(Career career, long fixtureId) {
        return own(career).stream().filter(f -> f.id() == fixtureId).findFirst().orElseThrow(
                () -> new IllegalArgumentException("Fixture " + fixtureId + " isn't one of your club's this week"));
    }

    /**
     * The setup of a fixture the user played, from the XIs picked when its match was made.
     */
    FixtureSetup setup(Career whole, Fixture fixture, OwnFixture own) {
        Career career = WomensSeason.forUser(whole);
        Clubs clubs = new Clubs(repository, career);
        Map<Integer, LeaguePlayer> everyone = new HashMap<>();
        career.market().players().forEach(p -> everyone.put(p.id(), p));
        career.world().amateurRosters().forEach(r -> r.players().forEach(p -> everyone.put(p.id(), p)));
        FixtureSide home = side(clubs, Sides.home(fixture), own.homeXi(), own.homeKeeper(), everyone);
        FixtureSide away = side(clubs, Sides.away(fixture), own.awayXi(), own.awayKeeper(), everyone);
        Pitches.Order pitch = Pitches.of(career, clubs, fixture);
        return pitch.onto(FixtureSetup.of(fixture, home, away, pitch.leaning(),
                FixtureSimulator.seedFor(career.seed(), fixture.id()))).withGround(clubs.venue(fixture));
    }

    private static FixtureSide side(Clubs clubs, int clubId, List<Integer> xi, int keeper,
                                    Map<Integer, LeaguePlayer> everyone) {
        List<LeaguePlayer> picked = xi.stream().map(everyone::get).toList();
        Preconditions.checkState(!picked.contains(null), "A player picked for club %s has gone", clubId);
        return new FixtureSide(clubId, clubs.club(clubId).name(), picked, keeper);
    }

    // The user's job

    public Career apply(Career career, int clubId) {
        Map<Integer, Division> sides = WomensSeason.everySide(career);
        if (!sides.containsKey(clubId)) {
            throw new IllegalArgumentException("No club " + clubId);
        }
        JobUpdate update = JobMarket.apply(career.management(), clubId, career.week(),
                sides, Streams.of(career.seed(), Purpose.BOARD, career.season(),
                        career.week(), 1));
        return jobs(career, update);
    }

    public Career accept(Career career, int clubId) {
        Competition competition = career.competitionFor(clubId);
        Set<Long> played = competition.results().stream().map(FixtureResult::fixtureId)
                .collect(Collectors.toSet());
        int leagueMatches = (int) competition.fixtures().stream()
                .filter(f -> !f.isCup() && f.involves(clubId) && played.contains(f.id())).count();
        return jobs(career, JobMarket.accept(career.management(), clubId, career.week(), leagueMatches));
    }

    public Career resign(Career career) {
        return jobs(career, JobMarket.resign(career.management(), career.week()));
    }

    private Career jobs(Career career, JobUpdate update) {
        List<NewsItem> news = new ArrayList<>();
        WeeklyBoards.jobNews(career, new Clubs(repository, career), update.events(), career.week(), news,
                new ArrayList<>());
        // What was played ahead waited on fixtures that may no longer be the user's, so it's taken back
        return career.withoutDecided().withManagement(update.state()).withNews(news).withOwn(List.of());
    }
}
