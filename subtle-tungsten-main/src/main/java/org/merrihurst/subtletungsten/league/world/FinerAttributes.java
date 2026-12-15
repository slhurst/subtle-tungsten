package org.merrihurst.subtletungsten.league.world;

import org.merrihurst.subtletungsten.league.squad.Temperament;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.SplittableRandom;

/**
 * Gives a career's player their composure, stamina, death bowling, close catching and throwing, as gaps from the
 * ratings they're measured against (see {@code docs/player-attributes.md}). They're derived from the player's id and
 * those ratings, from a generator of their own, rather than drawn from the world's: so the world draws exactly what it
 * drew before they existed, and a career saved before is given them on loading just as a new one is when founded.
 * <p>
 * As the world rates a batter's other traits only for those picked to bat, and a bowler's accuracy and movement only
 * for those picked to bowl, only they get composure, or stamina and death bowling, of their own; anyone else's equal
 * their overall rating. Everyone fields, so everyone's close catching and throwing are their own.
 */
public final class FinerAttributes {

    /** How far a batter's composure can be from their overall rating, either way. */
    static final double COMPOSURE_SPREAD = 12;

    /** The standard deviation of the gaps between the other finer attributes and their headlines, in rating points. */
    static final double SPREAD = 8;

    /** Mixes a player's id into the seed of their finer attributes, so they're unrelated to anything else of theirs. */
    private static final long SALT = 0x2545F4914F6CDD1DL;

    private FinerAttributes() {
    }

    /**
     * @return the player with their finer attributes, worked out afresh from their id and their other ratings
     */
    public static LeaguePlayer of(LeaguePlayer player) {
        return new LeaguePlayer(player.id(), of(player.id(), player.player()), player.age(), player.nationality(),
                player.overseas(), player.potential(), player.category());
    }

    /**
     * @param id the player's id in the career, which seeds what's derived
     */
    public static Player of(int id, Player player) {
        SplittableRandom random = new SplittableRandom(id * SALT);
        // Drawn whether they're kept or not, so that each attribute's draw doesn't depend on whether others were
        double stamina = random.nextGaussian();
        double death = random.nextGaussian();
        double closeCatching = random.nextGaussian();
        double throwing = random.nextGaussian();

        BattingAttributes batting = player.battingAttributes();
        // Composure shares its root with Temperament's nature: 0 is the steadiest, 1 the most susceptible
        int composure = batting.rated()
                ? rating(batting.overallRating() + (1 - 2 * Temperament.nature(id)) * COMPOSURE_SPREAD)
                : batting.overallRating();
        BowlingAttributes bowling = player.bowlingAttributes();
        BowlingAttributes bowlingAfter = bowling.rated()
                ? bowling.withStaminaAndDeath(rating(bowling.overallRating() + stamina * SPREAD),
                rating(bowling.overallRating() + death * SPREAD))
                : bowling.withStaminaAndDeath(bowling.overallRating(), bowling.overallRating());
        FieldingAttributes fielding = player.fielding();
        return new Player(player.name(), batting.withComposure(composure), bowlingAfter, player.wicketkeeper(),
                player.form(), fielding.withCloseCatchingAndThrowing(
                rating(fielding.fielding() + closeCatching * SPREAD), rating(fielding.speed() + throwing * SPREAD)));
    }

    private static int rating(double rating) {
        return (int) Math.clamp(Math.round(rating), 0, 100);
    }
}
