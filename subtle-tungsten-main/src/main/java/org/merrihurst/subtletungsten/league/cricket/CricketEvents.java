package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.ClubChoicesFor;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.event.EventPlayer;
import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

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

    @Override
    public Matchday matchday(Career career, Clubs clubs, MarketBook book, ClubChoicesFor choices) {
        Matchmaking matchmaking = new Matchmaking(career, clubs, book, choices);
        return (fixtures, conditions) -> players.playAll(fixtures.stream()
                .map(f -> matchmaking.setup(f, conditions)).toList());
    }
}
