package org.merrihurst.subtletungsten.eventbased;

import com.google.common.collect.ImmutableList;
import com.google.common.eventbus.Subscribe;
import org.merrihurst.subtletungsten.BowlerChooser;
import org.merrihurst.subtletungsten.eventbased.event.ChooseBowlerEvent;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class WaitForInputBowlerChooser implements BowlerChooser {
    private static final Logger logger = LoggerFactory.getLogger(WaitForInputBowlerChooser.class);

    private volatile Player bowler;

    @Override
    public Player apply(Team team, ImmutableList<Over> overs) {
        while (true) {
            if (bowler != null) {
                Player temp = bowler;
                bowler = null;
                logger.debug("Chosen bowler {}", temp.getName());
                return temp;
            }
        }
    }

    @Subscribe
    public void inputBowler(ChooseBowlerEvent chooseBowlerEvent) {
        logger.debug("ChooseBowlerEvent {}", chooseBowlerEvent.getBowler());
        bowler = chooseBowlerEvent.getBowler();
    }
}
