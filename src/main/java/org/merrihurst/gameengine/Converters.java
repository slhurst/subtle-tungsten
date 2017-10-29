package org.merrihurst.gameengine;

import org.merrihurst.gameengine.api.dto.toclient.InterfaceInnings;
import org.merrihurst.gameengine.api.dto.toclient.InterfaceOver;
import org.merrihurst.gameengine.eventbased.event.InningsCompletedEvent;
import org.merrihurst.gameengine.eventbased.event.OverCompletedEvent;
import org.merrihurst.gameengine.model.BallResult;
import org.merrihurst.gameengine.model.players.Player;
import org.merrihurst.gameengine.model.scorekeeping.Over;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Utility class to hold static methods for converting Guava collections to
 * standard Java for serialization purposes.
 */
public class Converters {

    public static InterfaceOver overCompleteConverter(Over over, Long matchId) {
        List<BallResult> ballResults = new ArrayList<>(over.getBallResults());
        List<Player> playersAtEndOfOver = new ArrayList<>(over.getBattersAtEndOfOver());
        return new InterfaceOver(matchId, ballResults, playersAtEndOfOver);
    }

    public static InterfaceInnings inningsCompleteConverter(InningsCompletedEvent event) {
        List<InterfaceOver> interfaceOvers = event.innings.overs.stream().map(o -> overCompleteConverter(o, event.matchId))
                .collect(Collectors.toList());
        return new InterfaceInnings(event.matchId, event.innings.runs, event.innings.wickets, interfaceOvers);
    }
}
