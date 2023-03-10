package org.merrihurst.subtletungsten.eventbased.event;

import org.merrihurst.subtletungsten.model.players.Team;

import java.util.UUID;

public record NewMatchRequestEvent(UUID clientID, Team team1, Team team2) {
}
