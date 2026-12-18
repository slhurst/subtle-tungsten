package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.model.league.Athlete;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.CaptaincyAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.Objects;

/**
 * Cricket's {@link Athlete}: a career's player as the match engine sees them, without any form. This package is
 * cricket's side of the career's seams (see {@code docs/sports-framework.md}), so cricket's code may look inside a
 * {@link LeaguePlayer} through it and the career's own code may not.
 *
 * @param player the player's attributes. Players are equal by name, so cricketers are too, whatever their attributes:
 *               as a {@code LeaguePlayer} was when it held the player itself
 */
public record Cricketer(Player player) implements Athlete {

    /**
     * The most points of ability a captain is worth over their own game: as many as the best captain's management
     * lifts each of the rest of their side by. It's modest, about 7% on a wage and 9% on a fee for each point, because
     * only one player in a side captains, and a captain lifts the others by no more than a day's form.
     */
    public static final double CAPTAINCY_POINTS = CaptaincyAttributes.MANAGEMENT_POINTS;

    /**
     * The captaincy, on {@link Team#captaincyScore}'s measure, that a club wants of the best captain in its side, or it
     * looks for one. It's about one spread above an average captain's (management and tactics are each about 50 with a
     * spread of 15), so most sides already have one and only a few go looking.
     */
    public static final int GOOD_CAPTAIN = Team.AVERAGE_CAPTAINCY + 20;

    public Cricketer {
        Objects.requireNonNull(player, "player");
    }

    /**
     * @return the cricketer a career's player is, which every player of a cricket career is
     * @throws IllegalArgumentException if the player is another sport's
     */
    public static Player player(LeaguePlayer player) {
        if (player.athlete() instanceof Cricketer cricketer) {
            return cricketer.player();
        }
        throw new IllegalArgumentException(player.name() + " isn't a cricketer but a "
                + player.athlete().getClass().getSimpleName());
    }

    @Override
    public String name() {
        return player.name();
    }

    @Override
    public int ability() {
        return ability(player);
    }

    /**
     * @return the player's overall ability out of 100: their stronger discipline, with something for the other
     */
    public static int ability(Player player) {
        int batting = player.battingAttributes().overallRating();
        int bowling = player.bowlingAttributes().overallRating();
        int ability = Math.max(batting, bowling) + Math.max(0, Math.min(batting, bowling) - 40) / 4;
        if (player.wicketkeeper()) {
            ability = Math.max(ability, (batting + player.fielding().keeping()) / 2);
        }
        return Math.min(100, ability);
    }

    /**
     * A wicketkeeper, as a side must have one.
     */
    @Override
    public boolean essential() {
        return player.wicketkeeper();
    }

    @Override
    public SquadNeed place() {
        return SquadNeed.of(player);
    }

    @Override
    public boolean captaincyRated() {
        return Team.captaincyRated(player);
    }

    /**
     * Captaincy is worth nothing up to the average captain's {@link Team#captaincyScore}, and rises evenly to
     * {@link #CAPTAINCY_POINTS} for a captain twice as good. A player whose captaincy nobody has rated is the average
     * captain, so worth only their ability.
     */
    @Override
    public double captaincyWorth(int misjudged) {
        return pointsForCaptaincyScore(Team.captaincyScore(player) + misjudged);
    }

    /**
     * @param score how well a player would captain on {@link Team#captaincyScore}'s scale (management plus tactics plus
     *              the composure gap, {@link Team#AVERAGE_CAPTAINCY} for an average captain), as it is or as a club
     *              judges it
     * @return the points of ability that captaincy adds to the player's worth
     */
    public static double pointsForCaptaincyScore(int score) {
        int average = Team.AVERAGE_CAPTAINCY;
        return Math.clamp((score - average) / (double) average, 0, 1) * CAPTAINCY_POINTS;
    }

    /**
     * @return the points of ability the player's captaincy adds to their worth, as {@link #captaincyWorth} has it for a
     * club that sees it as it is
     */
    public static double captaincyPoints(Player player) {
        return pointsForCaptaincyScore(Team.captaincyScore(player));
    }

    @Override
    public boolean goodCaptain(int misjudged) {
        return Team.captaincyScore(player) + misjudged >= GOOD_CAPTAIN;
    }
}
