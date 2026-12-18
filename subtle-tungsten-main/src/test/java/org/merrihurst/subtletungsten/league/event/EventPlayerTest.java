package org.merrihurst.subtletungsten.league.event;

import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.FixtureSetup;
import org.merrihurst.subtletungsten.league.LeagueFixtures;
import org.merrihurst.subtletungsten.league.PlayedFixture;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.league.cricket.SideScore;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.List;
import java.util.Set;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EventPlayerTest {

    @Test
    void playingAllGivesWhatCameOfEachInTheOrderGiven() {
        EventPlayer byId = setup -> new PlayedFixture(new FixtureResult(setup.fixture().id(),
                Outcome.HOME_WIN.classify(setup.fixture()), List.of(), "", 1,
                new ScoreSummary(new SideScore(1, 0, 1), new SideScore(0, 0, 1))), Set.of());
        List<FixtureSetup> setups = LongStream.of(3, 1, 2)
                .mapToObj(id -> LeagueFixtures.setup(id, CompetitionFormat.T20, PitchType.BALANCED, 0)).toList();
        assertEquals(List.of(3L, 1L, 2L),
                byId.playAll(setups).stream().map(p -> p.result().fixtureId()).toList());
    }
}
