package org.merrihurst.subtletungsten.repository;

import com.google.common.base.Preconditions;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

//TODO: generalise - player, match, etc repos
@Component
public class PlayerRepository {
    private final Map<Long, Player> playersById;
    private final Map<String, Player> playersByName;
    private final AtomicLong idCreator;

    public PlayerRepository() {
        playersById = new ConcurrentHashMap<>();
        playersByName = new ConcurrentHashMap<>();
        idCreator = new AtomicLong();
    }


    public void createPlayer(String name, BattingAttributes battingAttributes, BowlingAttributes bowlingAttributes) {
        createPlayer(name, battingAttributes, bowlingAttributes, false);
    }

    public synchronized void createPlayer(String name, BattingAttributes battingAttributes, BowlingAttributes bowlingAttributes, boolean wicketkeeper) {
        Preconditions.checkArgument(!playersByName.containsKey(name), "Can't create a player that already exists!");
        long id = idCreator.incrementAndGet();
        Player player = new Player(name, battingAttributes, bowlingAttributes, wicketkeeper);
        playersById.put(id, player);
        playersByName.put(name, player);
    }

    public Player getPlayerByName(String name) {
        return playersByName.get(name);
    }
    public Player getPlayerById(Long id) {
        return playersById.get(id);
    }

}
