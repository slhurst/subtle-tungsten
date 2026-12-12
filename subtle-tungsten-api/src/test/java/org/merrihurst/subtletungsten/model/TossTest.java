package org.merrihurst.subtletungsten.model;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TossTest {

    private final Team england = team("England", 1);
    private final Team southAfrica = team("South Africa", 2);

    private static Team team(String name, long id) {
        return Teams.numbered(name, id, name);
    }

    @Test
    void summarySaysWhoWonAndWhatTheyChose() {
        assertEquals("England won the toss", new Toss(Toss.Coin.HEADS, england, null).summary());
        assertEquals("England won the toss and chose to bat", new Toss(Toss.Coin.HEADS, england, england).summary());
        assertEquals("England won the toss and chose to bowl", new Toss(Toss.Coin.TAILS, england, southAfrica).summary());
    }

    @Test
    void theCoinIsNamedAsPeopleSayIt() {
        assertEquals("heads", Toss.Coin.HEADS.label());
        assertEquals("tails", Toss.Coin.TAILS.label());
    }
}
