package org.merrihurst.career;

import org.merrihurst.career.choices.ComputerChoices;
import org.merrihurst.subtletungsten.league.cricket.CricketSport;
import org.merrihurst.subtletungsten.league.cricket.Matchmaking;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CricketLineUp;
import org.merrihurst.subtletungsten.league.cricket.FixtureSetup;
import org.merrihurst.career.market.MarketBook;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.career.model.Difficulty;
import org.merrihurst.career.model.Fixture;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DifficultyFixtureTest {

    private static final Career CAREER = Worlds.founded().withDifficulty(Difficulty.EASY);
    private static final Clubs CLUBS = new Clubs(Worlds.CLUBS, CAREER);
    private static final ComputerChoices COMPUTER = new ComputerChoices(Worlds.CLUBS, CricketLineUp.INSTANCE);

    private static FixtureSetup setup(Fixture fixture) {
        return new Matchmaking(CAREER, CLUBS, MarketBook.open(CAREER.market(), CricketSport.SQUADS, CAREER.week()), _ -> COMPUTER)
                .setup(fixture, CAREER.squads().conditions());
    }

    @Test
    void onlyTheUsersOpponentsPlayAtTheCareersDifficulty() {
        int mine = CAREER.userClub().orElseThrow();
        Fixture own = CAREER.competition().fixtures().stream()
                .filter(f -> Sides.home(f) == mine).findFirst().orElseThrow();
        Fixture other = CAREER.competition().fixtures().stream()
                .filter(f -> Sides.home(f) != mine && Sides.away(f) != mine).findFirst().orElseThrow();

        assertEquals(Difficulty.NORMAL, setup(own).home().captaincy());
        assertEquals(Difficulty.EASY, setup(own).away().captaincy());
        assertEquals(Difficulty.NORMAL, setup(other).home().captaincy());
        assertEquals(Difficulty.NORMAL, setup(other).away().captaincy());
    }
}
