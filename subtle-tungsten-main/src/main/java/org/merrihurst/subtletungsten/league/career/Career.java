package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.board.Appointment;
import org.merrihurst.subtletungsten.league.board.ManagementState;
import org.merrihurst.subtletungsten.league.coaches.Coaches;
import org.merrihurst.subtletungsten.league.extension.Extension;
import org.merrihurst.subtletungsten.league.extension.Extensions;
import org.merrihurst.subtletungsten.league.market.MarketState;
import org.merrihurst.subtletungsten.league.sport.Sport;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.Difficulty;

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
 * @param coaches     the coaches, employed and free. A career saved before there were any reads as none until
 *                    {@link CoachingStaff#found} gives it its own
 * @param women       the women's sides, their pyramid and their players. A career saved before there were any reads
 *                    as none until {@link WomensSides#found} gives it its own
 * @param difficulty    how hard the computer is to beat. A career saved before there was a choice reads as
 *                    normal, which is how it played
 * @param extensions  the state of the features only its sport has, such as cricket's groundspeople and record book
 * @param sport       the sport the career plays, which isn't saved (see {@link #sport})
 */
public record Career(long seed, int season, int week, String userName, World world, MarketState market,
                     Squads squads, Competition competition, Money money, ManagementState management,
                     List<NewsItem> news, List<OwnFixture> own, UUID id, List<DecidedFixture> decided,
                     Coaches coaches, Women women, Difficulty difficulty, Extensions extensions,
                     Sport sport) {

    /**
     * How many items of news a career keeps.
     */
    public static final int NEWS_KEPT = 40;

    public Career {
        news = List.copyOf(news);
        own = List.copyOf(own);
        decided = decided == null ? List.of() : List.copyOf(decided);
        coaches = coaches == null ? Coaches.NONE : coaches;
        women = women == null ? Women.NONE : women;
        difficulty = difficulty == null ? Difficulty.NORMAL : difficulty;
        extensions = extensions == null ? Extensions.NONE : extensions;
    }

    /**
     * @return the sport the career plays, which isn't saved: a career read from a save is given it back
     * ({@link #withSport}) before anything asks
     */
    @Override
    public Sport sport() {
        if (sport == null) {
            throw new IllegalStateException("Career " + id + " hasn't been given its sport");
        }
        return sport;
    }

    /**
     * @return the career playing the sport, as one read from a save is given the sport the app plays
     */
    public Career withSport(Sport newSport) {
        return new Career(seed, season, week, userName, world, market, squads, competition, money, management, news,
                own, id, decided, coaches, women, difficulty, extensions, newSport);
    }

    public Career withId(UUID newId) {
        return new Career(seed, season, week, userName, world, market, squads, competition, money, management, news,
                own, newId, decided, coaches, women, difficulty, extensions, sport);
    }

    public Career withDifficulty(Difficulty newDifficulty) {
        return new Career(seed, season, week, userName, world, market, squads, competition, money, management,
                news, own, id, decided, coaches, women, newDifficulty, extensions, sport);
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
                news, own, id, decided, coaches, women, difficulty, extensions, sport);
    }

    public Career withMarket(MarketState newMarket) {
        return new Career(seed, season, week, userName, world, newMarket, squads, competition, money, management,
                news, own, id, decided, coaches, women, difficulty, extensions, sport);
    }

    public Career withSquads(Squads newSquads) {
        return new Career(seed, season, week, userName, world, market, newSquads, competition, money, management,
                news, own, id, decided, coaches, women, difficulty, extensions, sport);
    }

    public Career withCompetition(Competition newCompetition) {
        return new Career(seed, season, week, userName, world, market, squads, newCompetition, money, management,
                news, own, id, decided, coaches, women, difficulty, extensions, sport);
    }

    public Career withMoney(Money newMoney) {
        return new Career(seed, season, week, userName, world, market, squads, competition, newMoney, management,
                news, own, id, decided, coaches, women, difficulty, extensions, sport);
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
                news, own, id, decided, coaches, women, difficulty, extensions, sport);
    }

    public Career withOwn(List<OwnFixture> newOwn) {
        return new Career(seed, season, week, userName, world, market, squads, competition, money, management,
                news, newOwn, id, decided, coaches, women, difficulty, extensions, sport);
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
                news, own, id, newDecided, coaches, women, difficulty, extensions, sport);
    }

    /**
     * @return the state of one of the features only the career's sport has
     */
    public <S> S extension(Extension<S> extension) {
        return extensions.get(extension);
    }

    public <S> Career withExtension(Extension<S> extension, S state) {
        return new Career(seed, season, week, userName, world, market, squads, competition, money, management,
                news, own, id, decided, coaches, women, difficulty,
                extensions.with(extension, state), sport);
    }

    public Career withWorld(World newWorld) {
        return new Career(seed, season, week, userName, newWorld, market, squads, competition, money, management, news,
                own, id, decided, coaches, women, difficulty, extensions, sport);
    }

    public Career withWomen(Women newWomen) {
        return new Career(seed, season, week, userName, world, market, squads, competition, money, management, news,
                own, id, decided, coaches, newWomen, difficulty, extensions, sport);
    }

    public Career withCoaches(Coaches newCoaches) {
        return new Career(seed, season, week, userName, world, market, squads, competition, money, management,
                news, own, id, decided, newCoaches, women, difficulty, extensions, sport);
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
                all.stream().limit(NEWS_KEPT).toList(), own, id, decided, coaches, women,
                difficulty, extensions, sport);
    }
}
