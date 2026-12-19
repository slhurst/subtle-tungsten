package org.merrihurst.subtletungsten.league.cricket.groundspeople;

import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.pitch.PitchRequest;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalDouble;

/**
 * What a computer club asks its groundsperson for at home. It plays to its strength: a dustbowl when its spinners are
 * clearly better than the visitors', a green seamer when its seamers are, and a road for a T20 when there are seats to
 * sell, since runs bring a crowd. Otherwise it takes the pitch as it comes.
 * <p>
 * It looks at the squads, not the sides picked, because the pitch is prepared before anyone is picked.
 */
public final class PitchRequestRule {

    /** How many of a squad's best bowlers of a kind are counted. */
    static final int BOWLERS = 2;
    /** How much better, in rating, a club's bowlers of a kind must be than the visitors' to ask for a pitch for them. */
    static final double EDGE = 8;
    /** Above this share of its seats filled, on average, a club has no crowd to win with a road. */
    static final double FULL_ENOUGH = 0.9;

    private PitchRequestRule() {
    }

    /**
     * @param recentFill the share of its ground the club's recent crowds filled, or empty if it has had none yet
     * @param cautious   whether the club has been marked down by the pitch inspector this season, after which it asks
     *                   for nothing {@linkplain PitchRequest#extreme extreme}
     */
    public static PitchRequest request(CompetitionFormat format, Collection<Player> home, Collection<Player> away,
                                       OptionalDouble recentFill, boolean cautious) {
        double spin = strength(home, true) - strength(away, true);
        double seam = strength(home, false) - strength(away, false);
        if (!cautious && Math.max(spin, seam) >= EDGE) {
            return PitchRequest.of(spin >= seam ? PitchType.DUSTBOWL : PitchType.GREEN_SEAMER);
        }
        if (CricketFormats.T20.equals(format) && recentFill.orElse(0) < FULL_ENOUGH) {
            return PitchRequest.of(PitchType.ROAD);
        }
        return PitchRequest.AS_IT_COMES;
    }

    /**
     * @return the mean rating of a squad's best bowlers of a kind, counting a missing one as no bowler at all
     */
    static double strength(Collection<Player> squad, boolean spin) {
        List<Integer> best = squad.stream().map(Player::bowlingAttributes)
                .filter(b -> b.style().isSpin() == spin)
                .map(BowlingAttributes::overallRating)
                .sorted(Comparator.reverseOrder()).limit(BOWLERS).toList();
        return best.stream().mapToInt(Integer::intValue).sum() / (double) BOWLERS;
    }
}
