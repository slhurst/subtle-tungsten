package org.merrihurst.subtletungsten.league.board;

import java.util.List;

/**
 * The job market after something has happened in it.
 */
public record JobUpdate(ManagementState state, List<JobEvent> events) {
    public JobUpdate {
        events = List.copyOf(events);
    }
}
