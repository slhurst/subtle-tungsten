package org.merrihurst.subtletungsten.league.world;

import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.squad.YoungPlayerGenerator;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.Region;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.random.RandomGenerator;

/**
 * Makes a career's new players out of {@link PlayerGenerator}: its youth intakes, and the stopgaps a club signs when the
 * free agents are below it. A {@link YoungPlayerGenerator} has to know the career's names and next player id, so a
 * career asks for its own with {@link #forCareer}, and passes the same to {@link #stopgap}.
 */
@Component
public final class YoungPlayers {
    /** Where a club is and whether it's Welsh, which is what weights a youngster's name and nationality. */
    public record Origin(Region region, boolean welsh) {
        public Origin {
            Objects.requireNonNull(region, "region");
        }
    }

    /** A stopgap is someone who has knocked around the game: never a youngster, and not yet retiring. */
    private static final int STOPGAP_YOUNGEST = 26;
    private static final int STOPGAP_OLDEST = 32;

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
        return forCareer(origins, Category.MEN, taken, nextId);
    }

    /**
     * As {@link #forCareer(IntFunction, Set, IntSupplier)}, for the category's game.
     */
    public YoungPlayerGenerator forCareer(IntFunction<Origin> origins, Category category, Set<String> taken,
                                          IntSupplier nextId) {
        return (prospect, random) -> youngPlayer(origins.apply(prospect.clubId()), prospect, category, taken,
                nextId.getAsInt(), random);
    }

    /**
     * A player in their prime or past it, at the ability asked for and with no more to come, of the club's region.
     *
     * @param keeper whether they must be a wicketkeeper; if not, their role is drawn as a youngster's is
     * @param taken  the names of the career's players, which the new one is added to
     */
    public LeaguePlayer stopgap(Origin origin, boolean keeper, int ability, Set<String> taken, int id,
                                RandomGenerator random) {
        return stopgap(origin, Category.MEN, keeper, ability, taken, id, random);
    }

    /**
     * As {@link #stopgap(Origin, boolean, int, Set, int, RandomGenerator)}, for the category's game.
     */
    public LeaguePlayer stopgap(Origin origin, Category category, boolean keeper, int ability, Set<String> taken,
                                int id, RandomGenerator random) {
        PlayerRole role = keeper ? PlayerRole.WICKETKEEPER : PlayerGenerator.randomRole(random);
        int age = Draws.between(STOPGAP_YOUNGEST, STOPGAP_OLDEST, random);
        LeaguePlayer made = players.generate(id, new PlayerBrief(role, Nationality.home(origin.welsh()),
                origin.region(), age, PlayerGenerator.strengthFor(ability, age)), category, taken, random);
        return new LeaguePlayer(made.id(), made.athlete(), made.age(), made.nationality(), made.overseas(),
                PlayerGenerator.ability(Cricketer.player(made)), category);
    }

    private LeaguePlayer youngPlayer(Origin origin, YoungPlayerGenerator.Prospect prospect, Category category,
                                     Set<String> taken, int id, RandomGenerator random) {
        PlayerRole role = PlayerGenerator.randomRole(random);
        Nationality nationality = Nationality.home(origin.welsh());
        int strength = PlayerGenerator.strengthFor(prospect.ability(), prospect.age());
        LeaguePlayer made = players.generate(id, new PlayerBrief(role, nationality, origin.region(), prospect.age(),
                strength), category, taken, random);
        int ability = PlayerGenerator.ability(Cricketer.player(made));
        return new LeaguePlayer(made.id(), made.athlete(), made.age(), made.nationality(), made.overseas(),
                Math.max(ability, prospect.potential()), category);
    }
}
