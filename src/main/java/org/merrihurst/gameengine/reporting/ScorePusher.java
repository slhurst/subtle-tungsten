package org.merrihurst.gameengine.reporting;

import com.google.common.eventbus.Subscribe;
import org.merrihurst.gameengine.eventbased.event.InningsCompletedEvent;
import org.merrihurst.gameengine.eventbased.event.OverCompletedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ScorePusher {

    private static final Logger logger = LoggerFactory.getLogger(ScorePusher.class);

    @Subscribe
    public void completedOver(OverCompletedEvent event) {
        logger.info("Completed an over {} for match {}", event.getOver(), event.getMatchId());
        //TODO: UniRest post somewhere
    }

    @Subscribe
    public void completedOver(InningsCompletedEvent event) {
        logger.info("Completed an innings {} for match {}", event.getInnings(), event.getMatchId());
        //TODO: UniRest post somewhere
    }
}
