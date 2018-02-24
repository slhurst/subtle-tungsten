package org.merrihurst.gameengine.repository;

import com.google.common.base.Preconditions;
import org.merrihurst.gameengine.model.players.BattingAttributes;
import org.merrihurst.gameengine.model.players.BowlingAttributes;
import org.merrihurst.gameengine.model.players.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

//TODO: generalise - player, match, etc repos
public class PlayerRepository {
    private final Map<Long, Player> playersById;
    private final Map<String, Player> playersByName;
    private final AtomicLong idCreator;

    public PlayerRepository() {
        playersById = new HashMap<>();
        playersByName = new HashMap<>();
        idCreator = new AtomicLong();
    }


    public Player createPlayer(Long id, String name, BattingAttributes battingAttributes, BowlingAttributes bowlingAttributes) {
        Preconditions.checkArgument(!playersByName.containsKey(name), "Can't create a player that already exists!");
        Preconditions.checkArgument(!playersById.containsKey(id), "Can't create a player that already exists!");
        Player player = new Player(name, battingAttributes, bowlingAttributes);
        playersById.put(id, player);
        playersByName.put(name, player);
        return player;
    }

    public Player getPlayerByName(String name) {
        return playersByName.get(name);
    }
    public Player getPlayerById(Long id) {
        return playersById.get(id);
    }

}
