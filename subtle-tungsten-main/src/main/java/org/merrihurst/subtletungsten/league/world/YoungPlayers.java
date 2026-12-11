package org.merrihurst.subtletungsten.league.world;

import org.merrihurst.subtletungsten.league.squad.YoungPlayerGenerator;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.Region;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.random.RandomGenerator;

/**
 * Makes a career's youth-intake players out of {@link PlayerGenerator}. A {@link YoungPlayerGenerator} has to know
 * the career's names and next player id, so a career asks for its own with {@link #forCareer}.
 */
@Component
public final class YoungPlayers {
    /** Where a club is and whether it's Welsh, which is what weights a youngster's name and nationality. */
    public record Origin(Region region, boolean welsh) {
        public Origin {
            Objects.requireNonNull(region, "region");
        }
    }

    private final PlayerGenerator players;

    public YoungPlayers(PlayerGenerator players) {
        this.players = players;
    }

    /**
     * @param origins where each club in the career is, by id
     * @param taken   the names of the career's players, which each youngster is added to
     * @param nextId  gives the id for each new player
     */
    public YoungPlayerGenerator forCareer(IntFunction<Origin> origins, Set<String> taken, IntSupplier nextId) {
        return (prospect, random) -> youngPlayer(origins.apply(prospect.clubId()), prospect, taken,
                nextId.getAsInt(), random);
    }

    private LeaguePlayer youngPlayer(Origin origin, YoungPlayerGenerator.Prospect prospect, Set<String> taken,
                                     int id, RandomGenerator random) {
        int draw = random.nextInt(20);
        PlayerRole role = draw < 7 ? PlayerRole.BATTER
                : draw < 9 ? PlayerRole.WICKETKEEPER
                : draw < 12 ? PlayerRole.ALL_ROUNDER
                : draw < 17 ? PlayerRole.PACE_BOWLER
                : PlayerRole.SPINNER;
        Nationality nationality = origin.welsh() ? Nationality.WELSH : Nationality.ENGLISH;
        // The generator takes off two points for each year short of a prime age, so put them back
        int strength = prospect.ability() + 2 * Math.max(0, 25 - prospect.age());
        LeaguePlayer made = players.generate(id, new PlayerBrief(role, nationality, origin.region(), prospect.age(),
                strength), taken, random);
        int ability = PlayerGenerator.ability(made.player());
        return new LeaguePlayer(made.id(), made.player(), made.age(), made.nationality(), made.overseas(),
                Math.max(ability, prospect.potential()));
    }
}
