package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.board.Appointment;
import org.merrihurst.subtletungsten.league.board.ManagementState;
import org.merrihurst.subtletungsten.league.coaches.Coaches;
import org.merrihurst.subtletungsten.league.groundspeople.Groundstaff;
import org.merrihurst.subtletungsten.league.market.MarketState;
import org.merrihurst.subtletungsten.league.records.Feat;
import org.merrihurst.subtletungsten.league.records.Matchups;
import org.merrihurst.subtletungsten.league.records.RecordBook;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.Difficulty;

import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;

/**
 * A career at one moment, immutable like everything in it. Each slice belongs to a subsystem: the market's state,
 * the board's, the competition's and so on, so a change to how one of them works changes its slice and not this.
 * <p>
 * Time is the season (the year it starts) and the week to be played next: week 0 is the off-season, before the first
 * of the season's {@value org.merrihurst.subtletungsten.league.competition.SeasonCalendar#WEEKS} weeks.
 *
 * @param seed   every generator of the career comes from it (see {@link Streams})
 * @param market the players, their contracts and loans, and the clubs' cash and wage budgets as the market last saw them
 * @param own    the user's decisions about their fixtures this week
 * @param news   the latest first
 * @param id      tells this career from any other of the same seed that the client has had, so that what's made for
 *                one (its matches) isn't mistaken for another's; {@code null} for one from before it had one
 * @param decided this week's fixtures that were played ahead of the week while the user's waited, with their figures,
 *                which the week takes as they are. Their results are in the competition's already. A career saved
 *                before they were kept reads as none
 * @param groundstaff the head groundspeople, employed and free. A career saved before there were any reads as none
 *                    until {@link Groundspeople#found} gives it its own
 * @param coaches     the coaches, employed and free. A career saved before there were any reads as none until
 *                    {@link CoachingStaff#found} gives it its own
 * @param women       the women's sides, their pyramid and their players. A career saved before there were any reads
 *                    as none until {@link WomensSides#found} gives it its own
 * @param recordBook  the best that has been done in the career's cricket. A career saved before there was one has it
 *                    started from the players' figures when it's read
 * @param matchups    who has got whom out in the matches of the user's side. A career saved before they were kept
 *                    reads as none
 * @param difficulty    how hard the computer is to beat. A career saved before there was a choice reads as
 *                    normal, which is how it played
 * @param feats       the achievements of a match the user has earned; those of a season are found from their CV. A
 *                    career saved before there were any reads as none
 */
public record Career(long seed, int season, int week, String userName, World world, MarketState market,
                     Squads squads, Competition competition, Money money, ManagementState management,
                     List<NewsItem> news, List<OwnFixture> own, UUID id, List<DecidedFixture> decided,
                     Groundstaff groundstaff, Coaches coaches, Women women, RecordBook recordBook,
                     Matchups matchups, Difficulty difficulty, List<Feat> feats) {

    /**
     * How many items of news a career keeps.
     */
    public static final int NEWS_KEPT = 40;

    public Career {
        news = List.copyOf(news);
        own = List.copyOf(own);
        decided = decided == null ? List.of() : List.copyOf(decided);
        groundstaff = groundstaff == null ? Groundstaff.NONE : groundstaff;
        coaches = coaches == null ? Coaches.NONE : coaches;
        women = women == null ? Women.NONE : women;
        recordBook = recordBook == null ? RecordBook.EMPTY : recordBook;
        matchups = matchups == null ? Matchups.EMPTY : matchups;
        difficulty = difficulty == null ? Difficulty.NORMAL : difficulty;
        feats = feats == null ? List.of() : List.copyOf(feats);
    }

    /**
     * A career at normal difficulty, as every career was before there was a choice.
     */
    public Career(long seed, int season, int week, String userName, World world, MarketState market, Squads squads,
                  Competition competition, Money money, ManagementState management, List<NewsItem> news,
                  List<OwnFixture> own, UUID id, List<DecidedFixture> decided, Groundstaff groundstaff,
                  Coaches coaches, Women women, RecordBook recordBook, Matchups matchups) {
        this(seed, season, week, userName, world, market, squads, competition, money, management, news, own, id,
                decided, groundstaff, coaches, women, recordBook, matchups, Difficulty.NORMAL,
                List.of());
    }

    /**
     * A career in which no records have been set.
     */
    public Career(long seed, int season, int week, String userName, World world, MarketState market, Squads squads,
                  Competition competition, Money money, ManagementState management, List<NewsItem> news,
                  List<OwnFixture> own, UUID id, List<DecidedFixture> decided, Groundstaff groundstaff,
                  Coaches coaches, Women women) {
        this(seed, season, week, userName, world, market, squads, competition, money, management, news, own, id,
                decided, groundstaff, coaches, women, RecordBook.EMPTY, Matchups.EMPTY);
    }

    /**
     * A career without women's sides.
     */
    public Career(long seed, int season, int week, String userName, World world, MarketState market, Squads squads,
                  Competition competition, Money money, ManagementState management, List<NewsItem> news,
                  List<OwnFixture> own, UUID id, List<DecidedFixture> decided, Groundstaff groundstaff,
                  Coaches coaches) {
        this(seed, season, week, userName, world, market, squads, competition, money, management, news, own, id,
                decided, groundstaff, coaches, Women.NONE);
    }

    /**
     * A career without coaches.
     */
    public Career(long seed, int season, int week, String userName, World world, MarketState market, Squads squads,
                  Competition competition, Money money, ManagementState management, List<NewsItem> news,
                  List<OwnFixture> own, UUID id, List<DecidedFixture> decided, Groundstaff groundstaff) {
        this(seed, season, week, userName, world, market, squads, competition, money, management, news, own, id,
                decided, groundstaff, Coaches.NONE);
    }

    /**
     * A career without groundspeople.
     */
    public Career(long seed, int season, int week, String userName, World world, MarketState market, Squads squads,
                  Competition competition, Money money, ManagementState management, List<NewsItem> news,
                  List<OwnFixture> own, UUID id, List<DecidedFixture> decided) {
        this(seed, season, week, userName, world, market, squads, competition, money, management, news, own, id,
                decided, Groundstaff.NONE);
    }

    /**
     * A career with nothing played ahead of its week.
     */
    public Career(long seed, int season, int week, String userName, World world, MarketState market, Squads squads,
                  Competition competition, Money money, ManagementState management, List<NewsItem> news,
                  List<OwnFixture> own, UUID id) {
        this(seed, season, week, userName, world, market, squads, competition, money, management, news, own, id,
                List.of());
    }

    /**
     * A career without an {@link #id}.
     */
    public Career(long seed, int season, int week, String userName, World world, MarketState market, Squads squads,
                  Competition competition, Money money, ManagementState management, List<NewsItem> news,
                  List<OwnFixture> own) {
        this(seed, season, week, userName, world, market, squads, competition, money, management, news, own, null);
    }

    public Career withId(UUID newId) {
        return new Career(seed, season, week, userName, world, market, squads, competition, money, management, news,
                own, newId, decided, groundstaff, coaches, women, recordBook, matchups, difficulty, feats);
    }

    public Career withDifficulty(Difficulty newDifficulty) {
        return new Career(seed, season, week, userName, world, market, squads, competition, money, management,
                news, own, id, decided, groundstaff, coaches, women, recordBook, matchups, newDifficulty, feats);
    }

    /**
     * @return the side the user manages, or empty if they're out of work: a club's id for its men's side, or a women's
     * side's ({@code ClubIds.sideOf})
     */
    public OptionalInt userClub() {
        return management.userAppointment().map(Appointment::clubId).map(OptionalInt::of)
                .orElseGet(OptionalInt::empty);
    }

    /**
     * @return the club whose business the user runs (its tickets, sponsors, stadium, staff and money), which is the
     * club of the side they manage, whichever side it is
     */
    public OptionalInt userBusiness() {
        OptionalInt side = userClub();
        return side.isPresent() ? OptionalInt.of(ClubIds.clubOf(side.getAsInt())) : side;
    }

    /**
     * @return whose game the side the user manages plays, men's when they're out of work
     */
    public Category userCategory() {
        OptionalInt side = userClub();
        return side.isPresent() ? ClubIds.categoryOf(side.getAsInt()) : Category.MEN;
    }

    /**
     * @return the competition the side plays in: the women's for a women's side, and otherwise the men's
     */
    public Competition competitionFor(int side) {
        return ClubIds.categoryOf(side) == Category.WOMEN ? women.competition() : competition;
    }

    /**
     * @return the sides a person runs, which the computer's market leaves alone
     */
    public java.util.Set<Integer> userClubs() {
        return userClub().isPresent() ? java.util.Set.of(userClub().getAsInt()) : java.util.Set.of();
    }

    public Career at(int newSeason, int newWeek) {
        return new Career(seed, newSeason, newWeek, userName, world, market, squads, competition, money, management,
                news, own, id, decided, groundstaff, coaches, women, recordBook, matchups, difficulty, feats);
    }

    public Career withMarket(MarketState newMarket) {
        return new Career(seed, season, week, userName, world, newMarket, squads, competition, money, management,
                news, own, id, decided, groundstaff, coaches, women, recordBook, matchups, difficulty, feats);
    }

    public Career withSquads(Squads newSquads) {
        return new Career(seed, season, week, userName, world, market, newSquads, competition, money, management,
                news, own, id, decided, groundstaff, coaches, women, recordBook, matchups, difficulty, feats);
    }

    public Career withCompetition(Competition newCompetition) {
        return new Career(seed, season, week, userName, world, market, squads, newCompetition, money, management,
                news, own, id, decided, groundstaff, coaches, women, recordBook, matchups, difficulty, feats);
    }

    public Career withMoney(Money newMoney) {
        return new Career(seed, season, week, userName, world, market, squads, competition, newMoney, management,
                news, own, id, decided, groundstaff, coaches, women, recordBook, matchups, difficulty, feats);
    }

    /**
     * Changes who manages whom. The user's picks and the bids for their players belong to the club they were made at,
     * so they go if the user is now at another, or at none. Their saved searches go with them.
     */
    public Career withManagement(ManagementState newManagement) {
        Squads kept = squads;
        OptionalInt now = newManagement.userAppointment().map(Appointment::clubId).map(OptionalInt::of)
                .orElseGet(OptionalInt::empty);
        if (!now.equals(userClub())) {
            // Nor do the players of one club feel anything about the manager's choices at another
            kept = squads.withDesk(squads.desk().forNewClub())
                    .withDressingRoom(org.merrihurst.subtletungsten.league.squad.DressingRoom.EMPTY);
        }
        return new Career(seed, season, week, userName, world, market, kept, competition, money, newManagement,
                news, own, id, decided, groundstaff, coaches, women, recordBook, matchups, difficulty, feats);
    }

    public Career withOwn(List<OwnFixture> newOwn) {
        return new Career(seed, season, week, userName, world, market, squads, competition, money, management,
                news, newOwn, id, decided, groundstaff, coaches, women, recordBook, matchups, difficulty, feats);
    }

    /**
     * @return the career as it was before anything of its week was played ahead, with those results taken out of the
     * competition's too
     */
    public Career withoutDecided() {
        if (decided.isEmpty()) {
            return this;
        }
        java.util.Set<Long> ahead = decided.stream().map(d -> d.result().fixtureId())
                .collect(java.util.stream.Collectors.toSet());
        Competition womens = women.competition();
        return withCompetition(competition.withResults(competition.results().stream()
                .filter(r -> !ahead.contains(r.fixtureId())).toList()))
                .withWomen(new Women(womens.withResults(womens.results().stream()
                        .filter(r -> !ahead.contains(r.fixtureId())).toList()), women.market(), women.outside()))
                .withDecided(List.of());
    }

    public Career withDecided(List<DecidedFixture> newDecided) {
        return new Career(seed, season, week, userName, world, market, squads, competition, money, management,
                news, own, id, newDecided, groundstaff, coaches, women, recordBook, matchups, difficulty, feats);
    }

    public Career withGroundstaff(Groundstaff newGroundstaff) {
        return new Career(seed, season, week, userName, world, market, squads, competition, money, management,
                news, own, id, decided, newGroundstaff, coaches, women, recordBook, matchups, difficulty, feats);
    }

    public Career withWorld(World newWorld) {
        return new Career(seed, season, week, userName, newWorld, market, squads, competition, money, management, news,
                own, id, decided, groundstaff, coaches, women, recordBook, matchups, difficulty, feats);
    }

    public Career withRecordBook(RecordBook newRecordBook) {
        return new Career(seed, season, week, userName, world, market, squads, competition, money, management,
                news, own, id, decided, groundstaff, coaches, women, newRecordBook, matchups, difficulty, feats);
    }

    public Career withMatchups(Matchups newMatchups) {
        return new Career(seed, season, week, userName, world, market, squads, competition, money, management,
                news, own, id, decided, groundstaff, coaches, women, recordBook, newMatchups, difficulty, feats);
    }

    public Career withFeats(List<Feat> newFeats) {
        return new Career(seed, season, week, userName, world, market, squads, competition, money, management,
                news, own, id, decided, groundstaff, coaches, women, recordBook, matchups, difficulty, newFeats);
    }

    public Career withWomen(Women newWomen) {
        return new Career(seed, season, week, userName, world, market, squads, competition, money, management, news,
                own, id, decided, groundstaff, coaches, newWomen, recordBook, matchups, difficulty, feats);
    }

    public Career withCoaches(Coaches newCoaches) {
        return new Career(seed, season, week, userName, world, market, squads, competition, money, management,
                news, own, id, decided, groundstaff, newCoaches, women, recordBook, matchups, difficulty, feats);
    }

    /**
     * Adds news, which comes first, dropping the oldest once there's more than {@value #NEWS_KEPT}.
     */
    public Career withNews(List<NewsItem> added) {
        if (added.isEmpty()) {
            return this;
        }
        List<NewsItem> all = new java.util.ArrayList<>(added.reversed());
        all.addAll(news);
        return new Career(seed, season, week, userName, world, market, squads, competition, money, management,
                all.stream().limit(NEWS_KEPT).toList(), own, id, decided, groundstaff, coaches, women, recordBook,
                matchups, difficulty, feats);
    }
}
