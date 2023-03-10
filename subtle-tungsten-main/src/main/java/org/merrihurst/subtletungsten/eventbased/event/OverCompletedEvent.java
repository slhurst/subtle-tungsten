package org.merrihurst.subtletungsten.eventbased.event;

import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.UUID;

public record OverCompletedEvent(UUID clientId, long matchId, Over over) {
}
