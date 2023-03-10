package org.merrihurst.subtletungsten.eventbased.event;

import java.util.UUID;

public record NewMatchCreatedEvent(UUID clientId, long matchId) {
}
