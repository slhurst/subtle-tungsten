package org.merrihurst.subtletungsten.model;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TossTest {

    private final Team england = team("England", 1);
    private final Team southAfrica = team("South Africa", 2);

    private static Team team(String name, long id) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(50)));
        }
        return new Team(players.build(), name, id);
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
