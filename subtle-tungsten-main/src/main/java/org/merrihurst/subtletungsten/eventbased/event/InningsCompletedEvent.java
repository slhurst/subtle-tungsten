package org.merrihurst.subtletungsten.eventbased.event;

import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import java.util.UUID;

public record InningsCompletedEvent(UUID clientId, long matchId, Innings innings) {
}
