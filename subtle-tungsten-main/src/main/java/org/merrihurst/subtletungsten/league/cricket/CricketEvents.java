package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.choices.ClubChoicesFor;
import org.merrihurst.career.event.EventPlayer;
import org.merrihurst.career.event.PlayedFixture;
import org.merrihurst.career.market.MarketBook;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.squad.Candidate;
import org.merrihurst.career.squad.PlayerCondition;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Cricket's events: each fixture's elevens are picked and set up by {@link Matchmaking}, all of a day's first and in
 * fixture order, then played together by a {@link FixturePlayer}, the simulator in the app and a quicker one in the
 * tests.
 */
@Component
public final class CricketEvents implements EventPlayer {

    private final FixturePlayer players;

    @Autowired
    public CricketEvents(FixtureSimulator simulator) {
        this((FixturePlayer) simulator);
    }

    public CricketEvents(FixturePlayer players) {
        this.players = players;
    }

    /**
     * @return what plays the fixtures, which the second elevens' week plays theirs with too, so that a test's quicker
     * stand-in plays them as quickly
     */
    public FixturePlayer players() {
        return players;
    }

    @Override
    public Matchday matchday(Career career, Clubs clubs, MarketBook book, ClubChoicesFor choices) {
        Matchmaking matchmaking = new Matchmaking(career, clubs, book, choices);
        return new Matchday() {
            @Override
            public List<PlayedFixture> play(List<Fixture> fixtures, Map<Integer, PlayerCondition> conditions) {
                return players.playAll(fixtures.stream().map(f -> matchmaking.setup(f, conditions)).toList());
            }

            @Override
            public List<Candidate> candidates(int clubId, Fixture fixture, Map<Integer, PlayerCondition> conditions) {
                return matchmaking.candidates(clubId, fixture, conditions);
            }
        };
    }
}
