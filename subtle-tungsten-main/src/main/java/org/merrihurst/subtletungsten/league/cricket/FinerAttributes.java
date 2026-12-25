package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.squad.Temperament;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingDetail;
import org.merrihurst.subtletungsten.model.players.CaptaincyAttributes;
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
 * <p>
 * Everyone could captain, so everyone's captaincy is their own too (see {@link #captaincy}). A bowler picked to bowl
 * has the finer detail of their kind of bowling too (see {@link #detail}).
 */
public final class FinerAttributes {

    /** How far a batter's composure can be from their overall rating, either way. */
    static final double COMPOSURE_SPREAD = 12;

    /** The standard deviation of the gaps between the other finer attributes and their headlines, in rating points. */
    static final double SPREAD = 8;

    /** The standard deviation of a player's management and tactics about an average captain's, in rating points. */
    static final double CAPTAINCY_SPREAD = 15;

    /**
     * The standard deviation of a seamer's lean towards swing and away from seam, or the other way, and of their bounce
     * and a spinner's flight and variation, about their headlines, in rating points.
     */
    static final double DETAIL_SPREAD = 8;

    /** The widest gap a bowler's detail is given, three of its spreads, so that a rare draw makes no freak. */
    static final int MOST_DETAIL = 24;

    /**
     * Mixes a player's id into the seed of their bowling detail. It has a generator of its own, as the detail came after
     * the rest, and drawing it from theirs would have changed what's drawn there.
     */
    private static final long DETAIL_SALT = 0xD1B54A32D192ED03L;

    /** Mixes a player's id into the seed of their finer attributes, so they're unrelated to anything else of theirs. */
    private static final long SALT = 0x2545F4914F6CDD1DL;

    /**
     * Mixes a player's id into the seed of their captaincy. It has a generator of its own, as captaincy came after the
     * rest, and drawing it from theirs would have changed nothing of what's drawn there.
     */
    private static final long CAPTAINCY_SALT = 0x9E3779B97F4A7C15L;

    private FinerAttributes() {
    }

    /**
     * @return the player with their finer attributes, worked out afresh from their id and their other ratings
     */
    public static LeaguePlayer of(LeaguePlayer player) {
        return new LeaguePlayer(player.id(), new Cricketer(of(player.id(), Cricketer.player(player))), player.age(), player.nationality(),
                player.overseas(), player.potential(), player.category(),
                player.acclaim());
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
        bowlingAfter = bowlingAfter.withDetail(bowling.rated() ? detail(id, bowling) : BowlingDetail.NEUTRAL);
        FieldingAttributes fielding = player.fielding();
        return new Player(player.name(), batting.withComposure(composure), bowlingAfter, player.wicketkeeper(),
                player.form(), fielding.withCloseCatchingAndThrowing(
                rating(fielding.fielding() + closeCatching * SPREAD), rating(fielding.speed() + throwing * SPREAD)),
                captaincy(id), player.preference());
    }

    /**
     * @return a bowler's finer detail, from their id and the kind of bowler they are: a seamer leans to swing or to
     * seam, by as much one way as the other, so that their movement stays the average of the two, and has a bounce of
     * their own; a spinner has flight and variation of their own; and everyone's composure under pressure shares its
     * root with a batter's, {@link Temperament}'s nature, so a player who keeps their head does with bat and ball
     */
    static BowlingDetail detail(int id, BowlingAttributes bowling) {
        SplittableRandom random = new SplittableRandom(id * DETAIL_SALT);
        // Drawn whatever the kind of bowler, so that changing someone's style wouldn't change the rest of their detail
        int lean = gap(random.nextGaussian());
        int bounce = gap(random.nextGaussian());
        int flight = gap(random.nextGaussian());
        int variation = gap(random.nextGaussian());
        int composure = (int) Math.round((1 - 2 * Temperament.nature(id)) * COMPOSURE_SPREAD);
        return bowling.style().isSpin()
                ? new BowlingDetail(0, 0, 0, flight, variation, composure)
                : new BowlingDetail(lean, -lean, bounce, 0, 0, composure);
    }

    private static int gap(double deviations) {
        return (int) Math.clamp(Math.round(deviations * DETAIL_SPREAD), -MOST_DETAIL, MOST_DETAIL);
    }

    /**
     * @return the player's management and tactics, from their id alone, each about an average captain's. Nothing else
     * of theirs counts, so a fine batter is no likelier to be a fine captain, and a career saved before captains were
     * gives each player exactly the captaincy a new one would
     */
    public static CaptaincyAttributes captaincy(int id) {
        SplittableRandom random = new SplittableRandom(id * CAPTAINCY_SALT);
        int management = rating(CaptaincyAttributes.AVERAGE_RATING + random.nextGaussian() * CAPTAINCY_SPREAD);
        int tactics = rating(CaptaincyAttributes.AVERAGE_RATING + random.nextGaussian() * CAPTAINCY_SPREAD);
        return new CaptaincyAttributes(management, tactics);
    }

    private static int rating(double rating) {
        return (int) Math.clamp(Math.round(rating), 0, 100);
    }
}
