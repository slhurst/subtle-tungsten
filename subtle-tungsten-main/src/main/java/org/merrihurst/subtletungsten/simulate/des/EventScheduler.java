package org.merrihurst.subtletungsten.simulate.des;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Comparator;
import java.util.PriorityQueue;

public class EventScheduler {
    private final PriorityQueue<Event> queue;
    private int now = 0;
    private volatile boolean ended = false;
    private static final Logger logger = LoggerFactory.getLogger(EventScheduler.class);

    public EventScheduler() {
        this.queue = new PriorityQueue<>((o1, o2) -> Comparator.comparing(Event::getEventTime).compare(o1, o2));
    }

    public void add(Event event) {
        queue.add(event);
    }

    public void end() {
        ended = true;
    }

    public void start() {
        while(!ended) {
            Event nextEvent = queue.peek();
            while (nextEvent != null && nextEvent.getEventTime() <= now) {
                queue.remove(nextEvent);
                boolean execute = nextEvent.execute();
                if (!execute) {
                    ended = true;
                    logger.error("Event {} failed to execute", nextEvent);
                }
            }
            now++;
        }
    }
}
