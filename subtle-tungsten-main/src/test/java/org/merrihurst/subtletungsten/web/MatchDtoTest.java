package org.merrihurst.subtletungsten.web;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MatchDtoTest {

    @Test
    void progressCountsTheInningsStarted() {
        assertEquals("Toss to come", MatchDto.progress(0, null));
        assertEquals("1st innings", MatchDto.progress(1, null));
        assertEquals("2nd innings", MatchDto.progress(2, null));
        assertEquals("3rd innings", MatchDto.progress(3, null));
        assertEquals("4th innings", MatchDto.progress(4, null));
    }

    @Test
    void progressSaysWhoWonTheTossBeforeTheFirstInnings() {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player("E" + i, new BattingAttributes(50), new BowlingAttributes(50)));
        }
        Team england = new Team(players.build(), "England", 1);
        assertEquals("England won the toss", MatchDto.progress(0, new Toss(Toss.Coin.HEADS, england, null)));
        assertEquals("1st innings", MatchDto.progress(1, new Toss(Toss.Coin.HEADS, england, england)));
    }
}
