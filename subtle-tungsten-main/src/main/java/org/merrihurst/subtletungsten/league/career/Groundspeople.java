package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.finance.Cash;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.Stadium;
import org.merrihurst.subtletungsten.league.groundspeople.GroundspersonMarket;
import org.merrihurst.subtletungsten.league.groundspeople.Groundstaff;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Groundsperson;
import org.merrihurst.subtletungsten.model.league.GroundspersonContract;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * The career's head groundspeople: given out when it's founded, hired by the user, and moved on each winter. The rules
 * are {@link GroundspersonMarket}'s; this posts what they cost and tells the user what concerns them.
 */
public final class Groundspeople {

    /**
     * The week of the founding draw. The winter's is the season's last week, so the two never share a generator.
     */
    private static final int FOUNDING_WEEK = 0;
    private static final int WINTER_WEEK = 24;

    private Groundspeople() {
    }

    /**
     * Gives every club in the League a head groundsperson and fills the pool, if the career has none yet, as a new one
     * hasn't and one saved before there were groundspeople hasn't.
     */
    public static Career found(Career career) {
        if (!career.groundstaff().people().isEmpty()) {
            return career;
        }
        RandomGenerator random = Streams.of(career.seed(), Purpose.GROUNDSPEOPLE, career.season(), FOUNDING_WEEK);
        return career.withGroundstaff(GroundspersonMarket.found(career.competition().divisions(), leanings(career),
                career.season(), taken(career), random));
    }

    /**
     * The winter: groundspeople age, some retire and newcomers arrive, contracts that end are renewed, and every club
     * left without one fills the vacancy at once. Its divisions must be next season's already.
     */
    static Career winter(Career career, List<NewsItem> news) {
        int season = career.season();
        Map<Integer, Division> divisions = career.competition().divisions();
        RandomGenerator random = Streams.of(career.seed(), Purpose.GROUNDSPEOPLE, season, WINTER_WEEK);
        Set<String> taken = taken(career);
        GroundspersonMarket.Winter winter = GroundspersonMarket.winter(career.groundstaff(), divisions, season, taken,
                random);
        GroundspersonMarket.Filled filled = GroundspersonMarket.fill(winter.staff(), divisions, leanings(career),
                balances(career), season + 1, taken, random);
        OptionalInt user = career.userClub();
        if (user.isPresent()) {
            int club = user.getAsInt();
            winter.retired().forEach((person, from) -> {
                if (from == club) {
                    news.add(new NewsItem(season, WINTER_WEEK, person.name()
                            + " has retired as your head groundsperson"));
                }
            });
            winter.renewed().stream().filter(c -> c.clubId() == club).forEach(c -> news.add(new NewsItem(season,
                    WINTER_WEEK, name(filled.staff(), c) + " has signed a new contract as head groundsperson, at "
                    + Transfers.pounds(c.annualWage()) + " a year until " + c.expirySeason())));
            filled.hires().stream().filter(c -> c.clubId() == club).forEach(c -> news.add(new NewsItem(season,
                    WINTER_WEEK, name(filled.staff(), c) + " has been taken on as head groundsperson, at "
                    + Transfers.pounds(c.annualWage()) + " a year. You can hire someone else from the stadium page")));
        }
        return career.withGroundstaff(filled.staff());
    }

    /**
     * Hires a free groundsperson for the user's club, which lets go the one it has and pays their severance.
     *
     * @param seasons how many seasons the contract covers, this one included
     * @throws IllegalArgumentException if the club is in administration or can't pay the severance, or the
     *                                  groundsperson won't come
     */
    public static Career hire(Career career, int clubId, int groundspersonId, long wage, int seasons) {
        ClubFinances finances = career.money().finances().get(clubId);
        if (finances.embargoed()) {
            throw new IllegalArgumentException("A club in administration can't take on staff");
        }
        Groundstaff staff = career.groundstaff();
        GroundspersonContract current = staff.contract(clubId).orElse(null);
        long severance = severance(career, clubId);
        if (severance > Math.max(0, finances.balance())) {
            throw new IllegalArgumentException("The club can't afford " + name(staff, current) + "'s severance of "
                    + Transfers.pounds(severance));
        }
        Groundstaff hired = GroundspersonMarket.hire(staff, clubId, groundspersonId, wage, seasons,
                career.competition().divisions().get(clubId), career.season());
        Groundsperson person = hired.person(groundspersonId).orElseThrow();
        Money money = Treasury.post(career.money(), clubId, career.season(), career.week(),
                List.of(new Cash(LedgerCategory.SEVERANCE, severance, "Severance for " + name(staff, current))));
        String news = String.format(Locale.UK, "%s is your new head groundsperson, at %s a year until %d",
                person.name(), Transfers.pounds(wage), career.season() + seasons - 1)
                + (current == null ? "" : ". " + name(staff, current) + " has left"
                + (severance > 0 ? " with " + Transfers.pounds(severance) + " in severance" : ""));
        return career.withGroundstaff(hired).withMoney(money)
                .withNews(List.of(new NewsItem(career.season(), career.week(), news)));
    }

    /**
     * @return what the club would pay its groundsperson to let them go this week, or nothing if it has none
     */
    public static long severance(Career career, int clubId) {
        return career.groundstaff().contract(clubId)
                .map(c -> GroundspersonMarket.severance(c, career.season(), career.week())).orElse(0L);
    }

    private static String name(Groundstaff staff, GroundspersonContract contract) {
        return contract == null ? "" : staff.person(contract.groundspersonId()).map(Groundsperson::name).orElse("");
    }

    /**
     * @return the type of pitch each club's ground leans to, which is the one it wants its groundsperson to know best
     */
    private static Map<Integer, PitchType> leanings(Career career) {
        Map<Integer, PitchType> leanings = new HashMap<>();
        for (int club : career.competition().divisions().keySet()) {
            Stadium stadium = career.money().stadiums().get(club);
            if (stadium != null) {
                leanings.put(club, stadium.ground().pitchLeaning());
            }
        }
        return leanings;
    }

    private static Map<Integer, Long> balances(Career career) {
        Map<Integer, Long> balances = new HashMap<>();
        career.money().finances().forEach((club, finances) -> balances.put(club, finances.balance()));
        return balances;
    }

    /**
     * @return every name in use, the players' among them, so that a groundsperson is never mistaken for one
     */
    private static Set<String> taken(Career career) {
        Set<String> taken = new HashSet<>();
        career.market().players().stream().map(LeaguePlayer::player).forEach(p -> taken.add(p.name()));
        career.groundstaff().people().forEach(p -> taken.add(p.name()));
        return taken;
    }
}
