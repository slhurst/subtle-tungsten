package org.merrihurst.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.choices.ComputerChoices;
import org.merrihurst.career.event.PlayedFixture;
import org.merrihurst.career.market.MarketBook;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.subtletungsten.league.cricket.CricketEvents;
import org.merrihurst.subtletungsten.league.cricket.CricketLineUp;
import org.merrihurst.subtletungsten.league.cricket.CricketSport;
import org.merrihurst.subtletungsten.league.cricket.FixturePlayer;
import org.merrihurst.subtletungsten.league.cricket.FixtureSetup;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class CricketEventsTest {

    @Test
    void aDaysFixturesAreAllSetUpBeforeAnyIsPlayedAndComeBackInTheOrderGiven() {
        Career career = Worlds.founded();
        List<Fixture> fixtures = career.competition().fixtures().stream().filter(f -> f.week() == 1)
                .sorted(Comparator.comparingLong(Fixture::id).reversed()).limit(3).toList();
        assertFalse(fixtures.isEmpty());
        List<List<Long>> batches = new ArrayList<>();
        FixturePlayer recording = new FixturePlayer() {
            @Override
            public PlayedFixture play(FixtureSetup setup) {
                throw new AssertionError("a day's fixtures are played together");
            }

            @Override
            public List<PlayedFixture> playAll(List<FixtureSetup> setups) {
                batches.add(setups.stream().map(s -> s.fixture().id()).toList());
                return new QuickFixtures().playAll(setups);
            }
        };
        ComputerChoices computer = new ComputerChoices(Worlds.CLUBS, CricketLineUp.INSTANCE);

        List<PlayedFixture> played = new CricketEvents(recording)
                .matchday(career, new Clubs(Worlds.CLUBS, career), MarketBook.open(career.market(), CricketSport.SQUADS, 1), _ -> computer)
                .play(fixtures, career.squads().conditions());

        assertEquals(List.of(fixtures.stream().map(Fixture::id).toList()), batches);
        assertEquals(fixtures.size(), played.size());
    }
}
