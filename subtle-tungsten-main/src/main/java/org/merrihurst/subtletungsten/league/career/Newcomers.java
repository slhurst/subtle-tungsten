package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.finance.Popularity;
import org.merrihurst.subtletungsten.league.market.PlayerValuation;
import org.merrihurst.subtletungsten.league.market.Stopgaps;
import org.merrihurst.subtletungsten.league.squad.Academy;
import org.merrihurst.subtletungsten.league.squad.YoungPlayerGenerator;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.league.world.YoungPlayers;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.Comparator;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * Players new to a career, made as it needs them: a youth intake's, and the stopgaps a club signs when the free agents
 * are below it. A club making up its numbers takes from its academy first, so the stopgaps promote from a copy of the
 * academies that the caller puts back in the career afterwards ({@link #academy()}). Every new player takes the next
 * id and a name nobody in the career has, so both are worked out from the career the first time one is made, and only
 * then, since most weeks nobody is. An instance is for one piece of business on one thread, as it counts the ids it
 * has given out.
 */
final class Newcomers {
    /**
     * How many points of ability a stopgap gains or loses for each point of popularity above or below the ordinary: the
     * best-supported clubs can get players five points better than the least.
     */
    static final double POPULARITY_PULL = 0.1;

    /** The luck of who is free, as a standard deviation in points of ability. */
    static final double SPREAD = 2;

    /** The most able first, and of those the oldest, as the nearest to ready. */
    private static final Comparator<LeaguePlayer> BEST = Comparator
            .<LeaguePlayer>comparingInt(p -> PlayerValuation.ability(p.player()))
            .thenComparingInt(LeaguePlayer::age).thenComparingInt(p -> -p.id());

    private final Career career;
    private final ClubRepository repository;
    private final YoungPlayers players;
    private Academy academy;
    private Set<String> names;
    private int nextId;

    Newcomers(Career career, ClubRepository repository, YoungPlayers players) {
        this.career = career;
        this.repository = repository;
        this.players = players;
        this.academy = career.squads().academy();
    }

    /**
     * @return the maker of a youth intake's players
     */
    YoungPlayerGenerator youth() {
        return players.forCareer(this::origin, taken(), () -> nextId++);
    }

    /**
     * @param round tells apart the times in a week that clubs make up their numbers
     * @return stopgaps as good as a club's division and following can attract, drawn from a generator of the week's
     */
    Stopgaps stopgaps(int week, int round) {
        RandomGenerator random = Streams.of(career.seed(), Purpose.STOPGAPS, career.season(), week, round);
        return new Stopgaps() {
            @Override
            public Optional<LeaguePlayer> find(int clubId, boolean keeper, double floor) {
                Set<String> taken = taken();
                int ability = ability(floor, career.money().popularity().getOrDefault(clubId, Popularity.ORDINARY),
                        random);
                return Optional.of(players.stopgap(origin(clubId), keeper, ability, taken, nextId++, random));
            }

            @Override
            public Optional<LeaguePlayer> academy(int clubId, boolean keeper) {
                Optional<LeaguePlayer> best = academy.of(clubId).stream()
                        .filter(p -> !keeper || p.player().wicketkeeper())
                        .max(BEST);
                best.ifPresent(p -> academy = academy.promoted(p.id(), clubId));
                return best;
            }
        };
    }

    /**
     * @return the academies, less those the stopgaps have promoted
     */
    Academy academy() {
        return academy;
    }

    /**
     * @param floor the ability below which the club won't sign a free agent, which follows its division
     * @return the ability of the stopgap a club gets: its floor, moved by how popular it is, and a little luck
     */
    static int ability(double floor, Popularity popularity, RandomGenerator random) {
        double mean = floor + (popularity.score() - Popularity.ORDINARY.score()) * POPULARITY_PULL;
        return (int) Math.clamp(Math.round(mean + random.nextGaussian() * SPREAD), 1, 99);
    }

    private YoungPlayers.Origin origin(int clubId) {
        Club club = clubId >= ClubIds.FIRST_AMATEUR ? career.world().amateur(clubId).orElseThrow()
                : repository.club(clubId);
        return new YoungPlayers.Origin(club.region(), ClubIds.isWelsh(clubId));
    }

    private Set<String> taken() {
        if (names == null) {
            names = new HashSet<>();
            career.market().players().forEach(p -> names.add(p.player().name()));
            career.world().amateurRosters().forEach(r -> r.players().forEach(p -> names.add(p.player().name())));
            career.squads().academy().players().forEach(p -> names.add(p.player().name()));
            career.women().players().forEach(p -> names.add(p.player().name()));
            nextId = Rollover.nextPlayerId(career);
        }
        return names;
    }
}
