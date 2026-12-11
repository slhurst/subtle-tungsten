package org.merrihurst.subtletungsten.league.career;

import org.jooq.CloseableDSLContext;
import org.jooq.impl.DSL;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.league.FixtureSimulator;
import org.merrihurst.subtletungsten.league.world.PlayerGenerator;
import org.merrihurst.subtletungsten.league.world.WorldGenerator;
import org.merrihurst.subtletungsten.repository.ClubRepository;

/**
 * An engine over the static data, for tests of careers.
 */
public final class Worlds {

    public static final ClubRepository CLUBS;
    public static final CareerEngine ENGINE;

    static {
        try (CloseableDSLContext create = DSL.using("jdbc:sqlite::resource:db/static-data.db?open_mode=1")) {
            CLUBS = new ClubRepository(create);
        }
        PlayerGenerator players = new PlayerGenerator();
        ComputerChoices computer = new ComputerChoices();
        ENGINE = new CareerEngine(CLUBS, new org.merrihurst.subtletungsten.league.world.YoungPlayers(players), new WorldGenerator(players), new FixtureSimulator(new RainForecast()),
                new PreHistoryBeginnings(new org.merrihurst.subtletungsten.league.history.PreHistory(players), CLUBS), computer, new UserClubChoices(computer));
    }

    /**
     * Kent's manager, founded once as it takes a second.
     */
    public static Career founded() {
        return Founded.CAREER;
    }

    private static final class Founded {
        static final Career CAREER = ENGINE.found("Sam", java.util.OptionalInt.of(18), 42);
    }

    private Worlds() {
    }
}
