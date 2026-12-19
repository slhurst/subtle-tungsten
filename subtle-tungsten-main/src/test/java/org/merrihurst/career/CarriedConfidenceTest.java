package org.merrihurst.career;

import org.merrihurst.career.choices.ComputerChoices;
import org.merrihurst.subtletungsten.league.cricket.CricketSport;
import org.merrihurst.subtletungsten.league.cricket.Matchmaking;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CricketLineUp;
import org.merrihurst.subtletungsten.league.cricket.FixtureSetup;
import org.merrihurst.career.market.MarketBook;
import org.merrihurst.career.squad.PlayerCondition;
import org.merrihurst.subtletungsten.league.cricket.SeasonDays;
import org.merrihurst.career.model.Fixture;

import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CarriedConfidenceTest {

    private static final Career CAREER = Worlds.founded();

    @Test
    void everyoneBringsTheConfidenceTheirFormGivesThem() {
        Clubs clubs = new Clubs(Worlds.CLUBS, CAREER);
        ComputerChoices computer = new ComputerChoices(Worlds.CLUBS, CricketLineUp.INSTANCE);
        Fixture fixture = CAREER.competition().fixtures().getFirst();
        Map<Integer, PlayerCondition> conditions = CAREER.squads().conditions();
        FixtureSetup setup = new Matchmaking(CAREER, clubs, MarketBook.open(CAREER.market(), CricketSport.SQUADS, CAREER.week()),
                _ -> computer).setup(fixture, conditions);

        Stream.concat(setup.home().xi().stream(), setup.away().xi().stream()).forEach(player -> {
            double expected = conditions.getOrDefault(player.id(), new PlayerCondition(0, 0, 0, 0, 0))
                    .restedTo(SeasonDays.start(fixture)).confidence();
            assertEquals(expected, setup.confidence().getOrDefault(player.id(), 0.0), 1e-12);
        });
        assertTrue(setup.confidence().values().stream().noneMatch(c -> c == 0), "nobody is listed who brings none");
        assertFalse(setup.confidence().isEmpty(), "a new season's form is drawn, so some bring some");
    }
}
