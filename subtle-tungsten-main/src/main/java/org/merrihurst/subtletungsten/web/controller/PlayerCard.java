package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.List;
import java.util.Locale;

/**
 * What a match page shows of a player's abilities when the user asks about them mid-match. It's drawn from the player
 * as they play the match, so it works alike for a career's fixture and a single match, which has no career to describe
 * a player's age or contract.
 *
 * @param team  the side they play for, as the card's heading names it
 * @param hand  e.g. "Right-handed"
 * @param form  the rating points the player's form adds for this match, signed, e.g. {@code +3}
 */
record PlayerCard(String name, String team, boolean keeper, String hand, int batting, int seam, int spin,
                  int attacking, int defending, int running, int power, int shortBall, int composure,
                  String bowlingType, int bowling, int speed, int accuracy, int movement, int stamina, int death,
                  int fielding, int keeping, int quickness, int closeCatching, int throwing, String form) {

    static PlayerCard of(Player player, Team team) {
        BattingAttributes bat = player.battingAttributes();
        BowlingAttributes bowl = player.bowlingAttributes();
        FieldingAttributes field = player.fielding();
        return new PlayerCard(player.name(), team.name(), player.equals(team.wicketkeeper()),
                bat.hand().description(), bat.overallRating(), bat.seamAbility(), bat.spinAbility(),
                bat.aggressiveAbility(), bat.defensiveAbility(), bat.runningAbility(), bat.powerAbility(),
                bat.shortBallAbility(), bat.composure(), bowl.bowlingType(), bowl.overallRating(),
                bowl.speedInMph(), bowl.accuracy(), bowl.movement(), bowl.stamina(), bowl.death(), field.fielding(),
                field.keeping(), field.speed(), field.closeCatching(), field.throwing(),
                String.format(Locale.ROOT, "%+d", player.form()));
    }

    /**
     * @return a card for each of the side's XI, in batting order
     */
    static List<PlayerCard> of(Team team) {
        return team.players().stream().map(p -> of(p, team)).toList();
    }
}
