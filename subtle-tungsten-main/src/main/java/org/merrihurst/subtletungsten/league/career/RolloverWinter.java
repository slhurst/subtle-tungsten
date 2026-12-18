package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.coaches.Coaching;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.finance.Stadium;
import org.merrihurst.subtletungsten.league.market.ComputerMarket;
import org.merrihurst.subtletungsten.league.market.MarketState;
import org.merrihurst.subtletungsten.league.market.PlayerValuation;
import org.merrihurst.subtletungsten.league.market.SeasonEnd;
import org.merrihurst.subtletungsten.league.squad.Ageing;
import org.merrihurst.subtletungsten.league.squad.Development;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.league.world.YoungPlayers;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeSet;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

/**
 * The winter between two seasons: the builders' weeks, the players' development and retirements, contracts running out,
 * and the conditions everyone starts the next season with. The winter's other business belongs to the classes of those
 * who do it, and {@link Rollover} calls on them in turn.
 */
final class RolloverWinter {

    /**
     * The fall in a veteran's ability over one winter that the user is told of.
     */
    private static final int NOTICEABLE_DECLINE = 3;

    /** The week after the season's last, whose generators the winter's business draws from. */
    private static final int WINTER_WEEK = Weekly.SEASON_WEEKS + 1;

    private final ClubRepository repository;
    private final YoungPlayers players;

    RolloverWinter(ClubRepository repository, YoungPlayers players) {
        this.repository = repository;
        this.players = players;
    }

    /**
     * The builders work through the winter's weeks, after the season's last week and before the next season's first,
     * though nobody plays. It comes after the clubs have moved, because ground grading judges a ground as it was when
     * the season ended.
     */
    static Career building(Career career) {
        Map<Integer, Stadium> stadiums = new HashMap<>();
        career.money().stadiums().forEach((club, stadium) -> stadiums.put(club,
                stadium.weeksPass(Rollover.WINTER_WEEKS)));
        return career.withMoney(career.money().withStadiums(stadiums));
    }

    /**
     * @param retired those who gave the game up over the winter, as they were when they did
     * @param news    what the user is told of their own players
     */
    record Developed(Career career, List<LeaguePlayer> retired, List<NewsItem> news) {
    }

    /**
     * The winter: players a year older and moved towards their potential or away from it, and some retire or, long
     * without a club, drift out of the game.
     */
    static Developed develop(Career career, Clubs clubs, Map<Integer, Coaching> coaching) {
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
            int captained = condition == null ? 0 : condition.captained();
            int facilities = contract == null ? 1 : clubs.ground(contract.clubId()).pavilion();
            boolean fullTime = contract != null && contract.fullTime();
            boolean yours = contract != null && user.isPresent() && contract.clubId() == user.getAsInt();
            Coaching coached = contract == null ? Coaching.STANDARD
                    : coaching.getOrDefault(contract.clubId(), Coaching.STANDARD);
            LeaguePlayer older = Development.winter(player, appearances, captained, facilities, fullTime, coached,
                    random);
            // Contracts haven't run out yet, so this is whether they had a club when the season ended
            int seasonsUnsigned = contract != null ? 0
                    : career.squads().unsigned().getOrDefault(player.id(), 0) + 1;
            if (Development.retires(older, seasonsUnsigned, random)) {
                retired.add(player.id());
                gone.add(older);
                if (yours) {
                    news.add(new NewsItem(career.season(), 24, older.name() + " has retired, aged "
                            + older.age()));
                }
            } else {
                kept.add(older);
                if (seasonsUnsigned > 0) {
                    unsigned.put(player.id(), seasonsUnsigned);
                }
                int was = PlayerValuation.ability(Cricketer.player(player));
                int is = PlayerValuation.ability(Cricketer.player(older));
                if (yours && older.age() > Ageing.of(Cricketer.player(older)).peak() && was - is >= NOTICEABLE_DECLINE) {
                    faded.add(older.name() + " (" + older.age() + ", ability " + was + " to " + is + ")");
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
    Career contracts(Career career, List<NewsItem> news) {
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
     * Everyone starts the season fit, with a little form, and nothing carried over from last season.
     */
    static Career freshConditions(Career career) {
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
}
