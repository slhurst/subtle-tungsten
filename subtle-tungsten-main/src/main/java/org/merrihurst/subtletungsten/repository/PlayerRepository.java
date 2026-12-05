package org.merrihurst.subtletungsten.repository;

import com.google.common.base.Preconditions;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class PlayerRepository {
    private final Map<String, Player> playersByName = new ConcurrentHashMap<>();

    public void createPlayer(String name, BattingAttributes battingAttributes, BowlingAttributes bowlingAttributes) {
        createPlayer(name, battingAttributes, bowlingAttributes, false);
    }

    public void createPlayer(String name, BattingAttributes battingAttributes, BowlingAttributes bowlingAttributes, boolean wicketkeeper) {
        createPlayer(name, battingAttributes, bowlingAttributes, wicketkeeper, FieldingAttributes.AVERAGE);
    }

    public synchronized void createPlayer(String name, BattingAttributes battingAttributes, BowlingAttributes bowlingAttributes,
                                          boolean wicketkeeper, FieldingAttributes fielding) {
        Preconditions.checkArgument(!playersByName.containsKey(name), "Can't create a player that already exists!");
        playersByName.put(name, new Player(name, battingAttributes, bowlingAttributes, wicketkeeper, 0, fielding));
    }

    public Player getPlayerByName(String name) {
        return playersByName.get(name);
    }
}
