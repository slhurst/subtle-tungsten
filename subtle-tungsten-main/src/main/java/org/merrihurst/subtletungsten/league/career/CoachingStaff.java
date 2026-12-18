package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.coaches.CoachMarket;
import org.merrihurst.subtletungsten.league.coaches.Coaches;
import org.merrihurst.subtletungsten.league.coaches.Coaching;
import org.merrihurst.subtletungsten.league.finance.Cash;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.StaffBudget;
import org.merrihurst.subtletungsten.league.groundspeople.Groundstaff;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.league.Coach;
import org.merrihurst.subtletungsten.model.league.CoachContract;
import org.merrihurst.subtletungsten.model.league.CoachRole;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * The career's coaches: given out when it's founded, hired by the user, and moved on each winter. The rules are
 * {@link CoachMarket}'s; this posts what they cost, keeps each club's coaching line equal to its coaches' wages, and
 * tells the user what concerns them.
 */
public final class CoachingStaff {

    /**
     * The week of the founding draw. The winter's is the season's last week, so the two never share a generator.
     */
    private static final int FOUNDING_WEEK = 0;
    private static final int WINTER_WEEK = Weekly.SEASON_WEEKS;

    private CoachingStaff() {
    }

    /**
     * Gives every club in the League its coaches and fills the pool, if the career has none yet, as a new one hasn't
     * and one saved before there were coaches hasn't.
     */
    public static Career found(Career career) {
        if (!career.coaches().people().isEmpty()) {
            return career;
        }
        RandomGenerator random = Streams.of(career.seed(), Purpose.COACHES, career.season(), FOUNDING_WEEK);
        return paid(career.withCoaches(CoachMarket.found(career.competition().divisions(), career.season(),
                taken(career), random)));
    }

    /**
     * The winter: coaches age, some retire and newcomers arrive, contracts that end are renewed or, at the computer's
     * clubs, let go if the coach has strayed from the usual skill, and every vacancy is filled at once. Its divisions
     * must be next season's already, and its staff budgets moved to them.
     */
    static Career winter(Career career, List<NewsItem> news) {
        int season = career.season();
        Map<Integer, Division> divisions = career.competition().divisions();
        RandomGenerator random = Streams.of(career.seed(), Purpose.COACHES, season, WINTER_WEEK);
        Set<String> taken = taken(career);
        CoachMarket.Winter winter = CoachMarket.winter(career.coaches(), divisions, businesses(career), season, taken,
                random);
        CoachMarket.Filled filled = CoachMarket.fill(winter.coaches(), divisions, season + 1, taken, random);
        OptionalInt user = career.userBusiness();
        if (user.isPresent()) {
            int club = user.getAsInt();
            winter.retired().stream().filter(r -> r.clubId().equals(OptionalInt.of(club))).forEach(r ->
                    news.add(new NewsItem(season, WINTER_WEEK, r.coach().name() + " has retired as your "
                            + r.coach().role().label().toLowerCase(Locale.UK))));
            winter.renewed().stream().filter(c -> c.clubId() == club).forEach(c -> news.add(new NewsItem(season,
                    WINTER_WEEK, describe(filled.coaches(), c) + " has signed a new contract, at "
                    + Transfers.pounds(c.annualWage()) + " a year until " + c.expirySeason())));
            filled.hires().stream().filter(c -> c.clubId() == club).forEach(c -> news.add(new NewsItem(season,
                    WINTER_WEEK, describe(filled.coaches(), c) + " has been taken on, at "
                    + Transfers.pounds(c.annualWage()) + " a year. You can hire someone else from the staff page")));
        }
        return paid(career.withCoaches(filled.coaches()));
    }

    /**
     * Hires a free coach for the user's club, which lets go the one it has in that role and pays their severance.
     *
     * @param seasons how many seasons the contract covers, this one included
     * @throws IllegalArgumentException if the club is in administration or can't pay the severance, or the coach
     *                                  won't come
     */
    public static Career hire(Career career, int clubId, int coachId, long wage, int seasons) {
        ClubFinances finances = career.money().finances().get(ClubIds.clubOf(clubId));
        if (finances.embargoed()) {
            throw new IllegalArgumentException("A club in administration can't take on staff");
        }
        Coaches coaches = career.coaches();
        Coach coach = coaches.person(coachId).orElseThrow(() -> new IllegalArgumentException("There's no such coach"));
        CoachContract current = coaches.contract(clubId, coach.role()).orElse(null);
        long severance = current == null ? 0 : CoachMarket.severance(current, career.season(), career.week());
        if (severance > Math.max(0, finances.balance())) {
            throw new IllegalArgumentException("The club can't afford " + name(coaches, current) + "'s severance of "
                    + Transfers.pounds(severance));
        }
        Coaches hired = CoachMarket.hire(coaches, clubId, coachId, wage, seasons,
                career.competition().divisions().get(clubId), career.season());
        Money money = Treasury.post(career.money(), clubId, career.season(), career.week(),
                List.of(new Cash(LedgerCategory.SEVERANCE, severance, "Severance for " + name(coaches, current))));
        String news = String.format(Locale.UK, "%s is your new %s, at %s a year until %d", coach.name(),
                coach.role().label().toLowerCase(Locale.UK), Transfers.pounds(wage), career.season() + seasons - 1)
                + (current == null ? "" : ". " + name(coaches, current) + " has left"
                + (severance > 0 ? " with " + Transfers.pounds(severance) + " in severance" : ""));
        return paid(career.withCoaches(hired).withMoney(money))
                .withNews(List.of(new NewsItem(career.season(), career.week(), news)));
    }

    /**
     * @return what the club would pay its coach in the coach's role to let them go this week, or nothing if it has
     * none
     */
    public static long severance(Career career, int clubId, Coach coach) {
        return career.coaches().contract(clubId, coach.role())
                .map(c -> CoachMarket.severance(c, career.season(), career.week())).orElse(0L);
    }

    /**
     * @return the clubs whose staff the user hires: the club of the side they manage
     */
    static Set<Integer> businesses(Career career) {
        return career.userBusiness().isPresent() ? Set.of(career.userBusiness().getAsInt()) : Set.of();
    }

    /**
     * @return what each league club's coaches do for its players, judged against its division as it is now. A club
     * with no coaches isn't listed, and counts as {@link Coaching#STANDARD}
     */
    public static Map<Integer, Coaching> coaching(Career career) {
        return coaching(career, career.competition().divisions());
    }

    /**
     * As {@link #coaching(Career)}, for the given sides: a women's side is coached by its club's coaches, judged
     * against the women's division it plays in, and a side whose club has no coaches isn't in it.
     *
     * @param sides the division each side plays in, by club or side id
     */
    static Map<Integer, Coaching> coaching(Career career, Map<Integer, Division> sides) {
        Map<Integer, Coach> byId = new HashMap<>();
        career.coaches().people().forEach(c -> byId.put(c.id(), c));
        Map<Integer, Map<CoachRole, Integer>> skills = new HashMap<>();
        for (CoachContract contract : career.coaches().contracts()) {
            Coach coach = byId.get(contract.coachId());
            skills.computeIfAbsent(contract.clubId(), _ -> new EnumMap<>(CoachRole.class))
                    .put(coach.role(), coach.skill());
        }
        Map<Integer, Coaching> coaching = new HashMap<>();
        sides.forEach((side, division) -> {
            Map<CoachRole, Integer> bySkill = skills.get(ClubIds.clubOf(side));
            if (bySkill != null) {
                coaching.put(side, Coaching.of(bySkill, division));
            }
        });
        return coaching;
    }

    /**
     * Sets each club's coaching line to what it pays its coaches, so that the ledger and everything else that reads
     * the line sees what the coaches cost. A club with no coaches keeps the line it had.
     */
    static Career paid(Career career) {
        Map<Integer, StaffBudget> staff = new HashMap<>(career.money().staff());
        boolean changed = false;
        for (Map.Entry<Integer, StaffBudget> entry : career.money().staff().entrySet()) {
            int club = entry.getKey();
            StaffBudget budget = entry.getValue();
            if (career.coaches().employs(club) && budget.coaching() != career.coaches().annualWages(club)) {
                staff.put(club, budget.withCoaching(career.coaches().annualWages(club)));
                changed = true;
            }
        }
        return changed ? career.withMoney(career.money().withStaff(staff)) : career;
    }

    private static String describe(Coaches coaches, CoachContract contract) {
        return coaches.person(contract.coachId()).map(c -> c.name() + ", " + c.role().label().toLowerCase(Locale.UK)
                + ",").orElse("");
    }

    private static String name(Coaches coaches, CoachContract contract) {
        return contract == null ? "" : coaches.person(contract.coachId()).map(Coach::name).orElse("");
    }

    /**
     * @return every name in use, the players' and groundspeople's among them, so that a coach is never mistaken for
     * one
     */
    private static Set<String> taken(Career career) {
        Set<String> taken = new HashSet<>();
        career.market().players().stream().map(LeaguePlayer::player).forEach(p -> taken.add(p.name()));
        career.women().players().map(LeaguePlayer::player).forEach(p -> taken.add(p.name()));
        career.extension(Groundstaff.EXTENSION).people().forEach(p -> taken.add(p.name()));
        career.coaches().people().forEach(p -> taken.add(p.name()));
        return taken;
    }
}
