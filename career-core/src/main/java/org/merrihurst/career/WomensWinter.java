package org.merrihurst.career;

import org.merrihurst.career.coaches.Coaching;
import org.merrihurst.career.market.ComputerMarket;
import org.merrihurst.career.market.MarketBook;
import org.merrihurst.career.market.MarketRound;
import org.merrihurst.career.market.MarketState;
import org.merrihurst.career.market.SeasonEnd;
import org.merrihurst.career.market.Stopgaps;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.Contract;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.squad.PlayerCondition;
import org.merrihurst.career.squad.PlayerModel;
import org.merrihurst.career.world.ClubDirectory;
import org.merrihurst.career.world.YoungPlayers;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

/**
 * The women's game between seasons and its market through them ({@code docs/womens-cricket.md}): the women age and
 * develop, some retire, contracts run out and are renewed, academies take in and let go, and the computer's sides do
 * their business in the windows, as the men's do in {@link Rollover} and {@link WeeklyMarket}.
 * <p>
 * Each looks at the women's game through {@link WomensSeason#view}, so the market's rules work on it as they are, and
 * takes back the women's market, the academies and the fees, which are posted to the sides' clubs' books. It draws only
 * from {@link Purpose#WOMEN}'s generators, after the men's business, so the men's winter is what it would have been
 * without it.
 */
final class WomensWinter {

    /**
     * The women's generators' second argument after the season, for what each is drawn for; those below are
     * {@link WomensSeason}'s and {@link WomensSides}'.
     */
    static final int DEVELOPMENT = 5;
    static final int YOUTH = 6;
    static final int MARKET = 7;
    static final int STOPGAPS = 8;

    /** How many times a week the women's sides may do business, which {@link #round} needs to tell them apart. */
    private static final int MOST_ROUNDS = 10;

    /** The week after the season's last, whose generators the winter's business draws from, as the men's do. */
    private static final int WINTER_WEEK = Weekly.SEASON_WEEKS + 1;

    private WomensWinter() {
    }

    /**
     * @return what tells apart the generators of a piece of business within a season: its week and its round
     */
    static int round(int week, int round) {
        if (round < 0 || round >= MOST_ROUNDS) {
            throw new IllegalArgumentException("Round " + round + " would be another week's");
        }
        return week * MOST_ROUNDS + round;
    }

    /**
     * The winter, once the women's sides are in next season's divisions: development and retirements, the academies,
     * then contracts that run out, the renewals and free signings of the sides that must have a roster, and the
     * academies' leavers.
     *
     * @param coaching what each women's side's coaches did for it over the season, by side id
     * @param news     what the user is told of their own players
     */
    static Career winter(Career career, Map<Integer, Coaching> coaching, ClubDirectory repository,
                         YoungPlayers players, PlayerModel model, List<NewsItem> news) {
        if (career.women().divisions().isEmpty()) {
            return career;
        }
        Career developed = develop(career, coaching, repository, model, news);
        Career grown = Academies.womensWinter(developed, repository, players, model);
        return contracts(grown, repository, players, news);
    }

    /**
     * Every woman in the pyramid's market a year older, moved towards her potential or away from it by her season and
     * her club's coaching and facilities, and some retire or, long without a side, drift out of the game. The sides
     * outside the pyramid stand still, as the men's amateurs do.
     */
    static Career develop(Career career, Map<Integer, Coaching> coaching, ClubDirectory repository,
                          PlayerModel model, List<NewsItem> news) {
        Clubs clubs = new Clubs(repository, WomensSeason.view(career));
        RandomGenerator random = Streams.of(career.seed(), Purpose.WOMEN, career.season(), DEVELOPMENT);
        MarketState market = career.women().market();
        Map<Integer, Contract> contracts = market.contracts().stream()
                .collect(Collectors.toMap(Contract::playerId, c -> c));
        // The user's sides, which hold side ids when the user manages a women's side
        Set<Integer> userSides = career.userClubs();
        // The men's winter has counted the men's and kept the women's, so only the women's are changed here
        Map<Integer, Integer> unsigned = new HashMap<>(career.squads().unsigned());
        List<LeaguePlayer> kept = new ArrayList<>();
        Set<Integer> retired = new HashSet<>();
        PlayingTimeNews playingTime = new PlayingTimeNews();
        for (LeaguePlayer player : market.players().stream().sorted(Comparator.comparingInt(LeaguePlayer::id))
                .toList()) {
            Contract contract = contracts.get(player.id());
            PlayerCondition condition = career.squads().conditions().get(player.id());
            int appearances = condition == null ? 0 : condition.appearances();
            int captained = condition == null ? 0 : condition.captained();
            int facilities = contract == null ? 1 : clubs.ground(contract.clubId()).facilities();
            boolean fullTime = contract != null && contract.fullTime();
            Coaching coached = contract == null ? Coaching.STANDARD
                    : coaching.getOrDefault(contract.clubId(), Coaching.STANDARD);
            PlayerModel.Season season = new PlayerModel.Season(appearances, captained, facilities, fullTime, coached);
            LeaguePlayer older = model.winter(player, season, random);
            boolean yours = contract != null && userSides.contains(contract.clubId());
            int seasonsUnsigned = contract != null ? 0 : unsigned.getOrDefault(player.id(), 0) + 1;
            unsigned.remove(player.id());
            if (model.retires(older, seasonsUnsigned, random)) {
                retired.add(player.id());
                if (yours) {
                    news.add(new NewsItem(career.season(), Weekly.SEASON_WEEKS, older.name()
                            + " has retired, aged " + older.age()));
                }
            } else {
                kept.add(older);
                if (seasonsUnsigned > 0) {
                    unsigned.put(player.id(), seasonsUnsigned);
                }
                if (yours) {
                    playingTime.note(model, player, older, season);
                }
            }
        }
        news.addAll(playingTime.items(career.season(), Weekly.SEASON_WEEKS));
        MarketState moved = new MarketState(market.season(), kept, List.of(),
                market.contracts().stream().filter(c -> !retired.contains(c.playerId())).toList(),
                market.loans().stream().filter(l -> !retired.contains(l.playerId())).toList());
        Map<Integer, PlayerCondition> conditions = new HashMap<>(career.squads().conditions());
        retired.forEach(conditions::remove);
        return career.withWomen(career.women().withMarket(moved))
                .withSquads(career.squads().withConditions(conditions).withUnsigned(unsigned));
    }

    /**
     * Contracts that run out, and the renewals and free signings of the sides that must have a roster, then the
     * academies' leavers, promoted or let go.
     */
    private static Career contracts(Career career, ClubDirectory repository, YoungPlayers players,
                                    List<NewsItem> news) {
        Newcomers newcomers = Newcomers.women(career, repository, players);
        SeasonEnd end = ComputerMarket.endSeason(WomensSeason.view(career).market(), career.sport().squads(),
                career.userClubs(), newcomers.stopgaps(WINTER_WEEK, 0), career.difficulty());
        Career signed = career.withWomen(career.women().withMarket(kept(end.state())))
                .withSquads(career.squads().withAcademy(newcomers.academy()))
                .withMoney(Treasury.postDeals(career.money(), end.deals(), career.season(), Weekly.SEASON_WEEKS));
        Career left = Academies.leave(WomensSeason.view(signed), Category.WOMEN, news);
        return signed.withWomen(signed.women().withMarket(kept(left.market()))).withSquads(left.squads());
    }

    /**
     * The pre-season window, after the men's: a few rounds of the computer sides' business, then signing for any side
     * short of one.
     */
    static Career preSeason(Career career, ClubDirectory repository, YoungPlayers players) {
        if (career.women().divisions().isEmpty()) {
            return career;
        }
        Career current = career;
        for (int round = 0; round < Rollover.PRE_SEASON_ROUNDS; round++) {
            current = trade(current, 0, round, repository, players);
        }
        return fill(current, 0, Rollover.PRE_SEASON_ROUNDS, repository, players);
    }

    /**
     * A week's business before the women's play, as the men's is ({@link WeeklyMarket#business}): the mid-season
     * window's rounds, and signing for any side that can't field one.
     */
    static Career business(Career career, int week, ClubDirectory repository, YoungPlayers players) {
        if (career.women().divisions().isEmpty()) {
            return career;
        }
        Career traded = week == 12 || week == 13 ? trade(career, week, 0, repository, players) : career;
        return fill(traded, week, 1, repository, players);
    }

    private static Career trade(Career career, int week, int round, ClubDirectory repository,
                                YoungPlayers players) {
        Newcomers newcomers = Newcomers.women(career, repository, players);
        MarketRound traded = ComputerMarket.trade(WomensSeason.view(career).market(), career.sport().squads(), week,
                career.userClubs(),
                Streams.of(career.seed(), Purpose.WOMEN, career.season(), MARKET, round(week, round)),
                newcomers.stopgaps(week, round), career.difficulty());
        return career.withWomen(career.women().withMarket(kept(traded.state())))
                .withSquads(career.squads().withAcademy(newcomers.academy()))
                .withMoney(Treasury.postDeals(career.money(), traded.deals(), career.season(), week));
    }

    private static Career fill(Career career, int week, int round, ClubDirectory repository,
                               YoungPlayers players) {
        Newcomers newcomers = Newcomers.women(career, repository, players);
        MarketBook book = MarketBook.open(WomensSeason.view(career).market(), career.sport().squads(), week);
        Stopgaps stopgaps = newcomers.stopgaps(week, round);
        for (var side : book.clubs()) {
            ComputerMarket.fillRoster(book, side.clubId(), stopgaps);
        }
        return career.withWomen(career.women().withMarket(kept(book.state())))
                .withSquads(career.squads().withAcademy(newcomers.academy()))
                .withMoney(Treasury.postDeals(career.money(), book.deals(), career.season(), week));
    }

    /**
     * @return the market as the career keeps it, without the view's sides, which {@link WomensSeason#view} makes
     * afresh from their clubs each time
     */
    static MarketState kept(MarketState market) {
        return new MarketState(market.season(), market.players(), List.of(), market.contracts(), market.loans());
    }
}
