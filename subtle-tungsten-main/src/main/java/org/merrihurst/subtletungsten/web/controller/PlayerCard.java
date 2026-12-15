package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.career.SquadDesk;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What a match page shows of a player's abilities when the user asks about them mid-match. It's drawn from the player
 * as they play the match, so it works alike for a career's fixture and a single match, which has no career to describe
 * a player's age or contract.
 *
 * @param team  the side they play for, as the card's heading names it
 * @param hand  e.g. "Right-handed"
 * @param form       the rating points the player's form adds for this match, signed, e.g. {@code +3}
 * @param confidence how sure of themselves the player is from the matches before, in words, or {@code null} if they
 *                   brought nothing either way, as nobody does outside a career
 * @param captain    whether they captain the side, whose management and tactics are then shown: nobody else's count
 */
record PlayerCard(String name, String team, boolean keeper, String hand, int batting, int seam, int spin,
                  int attacking, int defending, int running, int power, int shortBall, int composure,
                  String bowlingType, int bowling, int speed, int accuracy, int movement, int stamina, int death,
                  int fielding, int keeping, int quickness, int closeCatching, int throwing, String form,
                  String confidence, boolean captain, int management, int tactics) {

    static PlayerCard of(Player player, Team team) {
        return of(player, team, Map.of());
    }

    /**
     * @param confidence by player name, how sure of themselves the match's players are (see
     *                   {@code MatchFitness.confidence})
     */
    static PlayerCard of(Player player, Team team, Map<String, Double> confidence) {
        Double brought = confidence.get(player.name());
        BattingAttributes bat = player.battingAttributes();
        BowlingAttributes bowl = player.bowlingAttributes();
        FieldingAttributes field = player.fielding();
        return new PlayerCard(player.name(), team.name(), player.equals(team.wicketkeeper()),
                bat.hand().description(), bat.overallRating(), bat.seamAbility(), bat.spinAbility(),
                bat.aggressiveAbility(), bat.defensiveAbility(), bat.runningAbility(), bat.powerAbility(),
                bat.shortBallAbility(), bat.composure(), bowl.bowlingType(), bowl.overallRating(),
                bowl.speedInMph(), bowl.accuracy(), bowl.movement(), bowl.stamina(), bowl.death(), field.fielding(),
                field.keeping(), field.speed(), field.closeCatching(), field.throwing(),
                String.format(Locale.ROOT, "%+d", player.form()),
                brought == null ? null : SquadDesk.confidence(brought).toLowerCase(Locale.ROOT),
                player.equals(team.captain()), player.captaincy().management(), player.captaincy().tactics());
    }

    /**
     * @param confidence as for {@link #of(Player, Team, Map)}
     * @return a card for each of the side's XI, in batting order
     */
    static List<PlayerCard> of(Team team, Map<String, Double> confidence) {
        return team.players().stream().map(p -> of(p, team, confidence)).toList();
    }
}
