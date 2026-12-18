package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.finance.StaffBudget;
import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.merrihurst.subtletungsten.league.market.MarketState;
import org.merrihurst.subtletungsten.league.market.PlayerValuation;
import org.merrihurst.subtletungsten.league.squad.Academy;
import org.merrihurst.subtletungsten.league.squad.PlayerModel;
import org.merrihurst.subtletungsten.league.squad.YoungPlayerGenerator;
import org.merrihurst.subtletungsten.league.squad.YouthIntake;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.league.world.YoungPlayers;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * The clubs' academies through the winter: the youngsters grow, a new intake comes in, and those too old for the
 * academy leave it, promoted or let go. Between winters a club short of players makes up its numbers from its academy
 * ({@link Newcomers}), and the user promotes their own when they choose.
 */
final class Academies {

    /** The most able first, then the oldest, then by id, so that the order never depends on how they were stored. */
    private static final Comparator<LeaguePlayer> BEST_FIRST = Comparator
            .<LeaguePlayer>comparingInt(p -> PlayerValuation.ability(p)).reversed()
            .thenComparing(Comparator.comparingInt(LeaguePlayer::age).reversed())
            .thenComparingInt(LeaguePlayer::id);

    private Academies() {
    }

    /**
     * Gives every club without an academy one, as if it had been running for years. A new career's clubs get theirs
     * when it's founded, and those of a career saved before there were academies in its next winter.
     */
    static Career found(Career career, ClubRepository repository, YoungPlayers players, PlayerModel model) {
        return grow(career, career.competition().divisions(), repository, players, model, Category.MEN, false);
    }

    /**
     * The winter's part before contracts run out: each academy's youngsters a year older and grown as its spending on
     * them allows, and its intake.
     *
     * @param divisions where each club will play next season
     */
    static Career winter(Career career, Map<Integer, Division> divisions, ClubRepository repository,
                         YoungPlayers players, PlayerModel model) {
        return grow(career, divisions, repository, players, model, Category.MEN, true);
    }

    /**
     * As {@link #winter}, for the women's sides of the clubs that have academies for their men, which share the
     * club's youth spending and draw from {@link Purpose#WOMEN}'s generators. A women's academy is kept with the men's,
     * by the side's id, and is founded in the side's first winter.
     *
     * @param career the whole career, whose women's divisions are next season's already
     */
    static Career womensWinter(Career career, ClubRepository repository, YoungPlayers players, PlayerModel model) {
        Map<Integer, Division> sides = new HashMap<>();
        career.women().divisions().forEach((side, division) -> {
            if (career.money().staff().containsKey(ClubIds.clubOf(side))) {
                sides.put(side, division);
            }
        });
        return grow(career, sides, repository, players, model, Category.WOMEN, true);
    }

    private static Career grow(Career career, Map<Integer, Division> divisions, ClubRepository repository,
                               YoungPlayers players, PlayerModel model, Category category, boolean winter) {
        Clubs clubs = new Clubs(repository, career);
        boolean men = category == Category.MEN;
        YoungPlayerGenerator generator = (men ? new Newcomers(career, repository, players)
                : Newcomers.women(career, repository, players)).youth();
        RandomGenerator intakes = men ? Streams.of(career.seed(), Purpose.YOUTH, career.season(), 0)
                : Streams.of(career.seed(), Purpose.WOMEN, career.season(), WomensWinter.YOUTH, 0);
        RandomGenerator growth = men ? Streams.of(career.seed(), Purpose.YOUTH, career.season(), 1)
                : Streams.of(career.seed(), Purpose.WOMEN, career.season(), WomensWinter.YOUTH, 1);
        Academy academy = career.squads().academy();
        if (winter) {
            // Those who have retired or drifted out of the game since are forgotten, of either game
            Set<Integer> inGame = new HashSet<>();
            career.market().players().forEach(p -> inGame.add(p.id()));
            career.women().market().players().forEach(p -> inGame.add(p.id()));
            academy = academy.keepingGraduates(inGame::contains);
        }
        for (int clubId : divisions.keySet().stream().sorted().toList()) {
            // A women's side's is its club's
            StaffBudget budget = career.money().staff().get(ClubIds.clubOf(clubId));
            int people = clubs.support(clubId).people();
            if (!academy.founded(clubId)) {
                academy = academy.with(clubId, YouthIntake.founding(clubId, budget.youth(), people, generator,
                        intakes));
                continue;
            }
            if (!winter) {
                continue;
            }
            Division division = divisions.get(clubId);
            int cricket = Academy.cricket(backing(budget, StaffBudget.standard(division)), model.fullSeason());
            int facilities = clubs.ground(clubId).pavilion();
            List<LeaguePlayer> grown = new ArrayList<>();
            for (LeaguePlayer player : academy.of(clubId)) {
                grown.add(model.winter(player, PlayerModel.Season.of(cricket, facilities, division.professional()), growth));
            }
            int staying = (int) grown.stream().filter(p -> !Academy.leaving(p)).count();
            grown.addAll(YouthIntake.intake(clubId, budget.youth(), people, staying, generator, intakes));
            academy = academy.with(clubId, grown);
        }
        return career.withSquads(career.squads().withAcademy(academy));
    }

    /**
     * @return what a club spends on bringing its youngsters on against its division's standard, 1 for the standard: its
     * youth spending for the most part, and its coaching for the rest
     */
    static double backing(StaffBudget budget, StaffBudget standard) {
        return (2.0 * budget.youth() / standard.youth() + (double) budget.coaching() / standard.coaching()) / 3;
    }

    /**
     * The winter's part once contracts have run out and the market is in the new season: a computer club promotes a
     * youngster good enough for its side, or one leaving the academy who may grow into a player at its level, and
     * lets the rest of its leavers go. The user's leavers are let go, the user having had the season to promote them.
     * Those let go become free agents.
     */
    static Career leave(Career career, List<NewsItem> news) {
        return leave(career, Category.MEN, news);
    }

    /**
     * As {@link #leave(Career, List)}, for the academies of the category's sides only.
     *
     * @param career the career whose market is the category's: for women, the women's view of it
     */
    static Career leave(Career career, Category category, List<NewsItem> news) {
        MarketBook book = MarketBook.open(career.market(), 0);
        Academy academy = career.squads().academy();
        OptionalInt user = career.userClub();
        List<LeaguePlayer> released = new ArrayList<>();
        List<String> yoursReleased = new ArrayList<>();
        for (int clubId : academy.clubs().keySet().stream().filter(id -> ClubIds.categoryOf(id) == category)
                .sorted().toList()) {
            boolean computer = !career.userClubs().contains(clubId);
            double typical = book.typicalAbility(book.club(clubId).division());
            int regular = book.ownPlayers(clubId).stream().map(p -> PlayerValuation.ability(p))
                    .sorted(Comparator.reverseOrder()).skip(10).findFirst().orElse(0);
            List<LeaguePlayer> staying = new ArrayList<>();
            for (LeaguePlayer player : academy.of(clubId).stream().sorted(BEST_FIRST).toList()) {
                boolean leaving = Academy.leaving(player);
                boolean wanted = computer && (leaving && Academy.worthKeeping(player, typical)
                        || PlayerValuation.ability(player) > regular);
                if (wanted && book.hasRoom(clubId)) {
                    book.promote(player, clubId);
                    academy = academy.promoted(player.id(), clubId);
                } else if (leaving) {
                    released.add(player);
                    if (user.isPresent() && user.getAsInt() == clubId) {
                        yoursReleased.add(player.name());
                    }
                } else {
                    staying.add(player);
                }
            }
            academy = academy.with(clubId, staying);
        }
        if (!yoursReleased.isEmpty()) {
            news.add(new NewsItem(career.season(), 24, String.join(", ", yoursReleased)
                    + (yoursReleased.size() == 1 ? " has" : " have") + " left your academy without a contract"));
        }
        // Only computer clubs are promoted for here, and a promotion has no fee, so its deals are neither news nor money
        MarketState promoted = book.state();
        List<LeaguePlayer> everyone = new ArrayList<>(promoted.players());
        everyone.addAll(released);
        return career.withMarket(new MarketState(promoted.season(), everyone, promoted.clubs(), promoted.contracts(),
                promoted.loans())).withSquads(career.squads().withAcademy(academy));
    }
}
