package org.merrihurst.subtletungsten.league.market;

import org.merrihurst.subtletungsten.model.league.Athlete;
import org.merrihurst.subtletungsten.model.league.Difficulty;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/**
 * How well a computer club judges which players are the better ones, which the game's {@link Difficulty} varies. It
 * only changes the order a club wants players in: what they cost, and who it can afford, are the same for every club.
 * Nothing here draws from the career's generators.
 */
final class MarketJudgement {

    /** The furthest an easy game's club can be wrong about a player's ability, either way. */
    static final int MISJUDGEMENT = 8;

    /** The oldest a player can be for a shrewd club to see what he may yet become. */
    static final int PROMISING_AGE = 25;

    /** The age from which a shrewd club marks a player down, as one soon to decline. */
    static final int FADING_AGE = 33;

    static final int FADING_MARK = 4;

    private static final long SALT = 0xBB67AE8584CAA73BL;

    /** Sets an easy game's club's mistake about a player's captaincy apart from its mistake about their ability. */
    private static final long CAPTAINCY_SALT = 0x3C6EF372FE94F82BL;

    private MarketJudgement() {
    }

    /**
     * @return what the club takes the player's ability to be: their ability at normal difficulty; on an easy game one
     * it has wrong, by the same amount each time it looks; and on a hard one with an eye to the seasons to come
     */
    static int judged(LeaguePlayer player, int clubId, Difficulty difficulty) {
        int ability = PlayerValuation.ability(player);
        return switch (difficulty) {
            case NORMAL -> ability;
            case EASY -> {
                double error = 2 * PlayerValuation.temperament(player, SALT * (2L * clubId + 1)) - 1;
                yield ability + (int) Math.round(error * MISJUDGEMENT);
            }
            case HARD -> {
                if (player.age() <= PROMISING_AGE) {
                    yield ability + Math.max(0, player.potential() - ability) / 4;
                }
                yield player.age() >= FADING_AGE ? ability - FADING_MARK : ability;
            }
        };
    }

    /**
     * @return how far the club has the player's captaincy wrong, in points of their sport's measure of it: not at all at
     * normal difficulty, nor on a hard one, since captaincy is no promise of what's to come; and on an easy game by up to
     * twice {@link #MISJUDGEMENT} either way on the whole score, the same way each time it looks, any amount within that
     * as likely as another. Twice, because cricket's score is two ratings out of 100 (and a gap), so that it's as far out
     * as on ability for each of them at worst. Nobody misjudges a player whose captaincy nobody has rated, so such a
     * player stays worth only their ability
     */
    static int captaincyMisjudged(LeaguePlayer player, int clubId, Difficulty difficulty) {
        if (difficulty != Difficulty.EASY || !player.athlete().captaincyRated()) {
            return 0;
        }
        double error = 2 * PlayerValuation.temperament(player, CAPTAINCY_SALT * (2L * clubId + 1)) - 1;
        return (int) Math.round(error * 2 * MISJUDGEMENT);
    }

    /**
     * @return whether the club takes the player for a captain it would be content with (see
     * {@link Athlete#goodCaptain}), judging their captaincy as {@link #captaincyMisjudged} has it
     */
    static boolean thinksGoodCaptain(LeaguePlayer player, int clubId, Difficulty difficulty) {
        return player.athlete().goodCaptain(captaincyMisjudged(player, clubId, difficulty));
    }

    /**
     * @return what the club takes the player to be worth to its side, in points of ability: their ability and their
     * captaincy as it judges them (see {@link Athlete#worth})
     */
    static double judgedWorth(LeaguePlayer player, int clubId, Difficulty difficulty) {
        return judged(player, clubId, difficulty)
                + player.athlete().captaincyWorth(captaincyMisjudged(player, clubId, difficulty));
    }

    /**
     * @return the order the club wants players in, the one it judges worth most first. On an easy game each player's
     * worth is worked out once, the first time the order meets them, and kept for as long as the order is: a club's
     * mistake is a hash of who the player is, which a sort would otherwise work out again at every comparison. At the
     * other difficulties worth is a sum of ratings, cheaper to work out again than to look up. A player's ratings and
     * age don't change in the middle of the market's business, so an order must not be kept beyond the round it was
     * made for
     */
    static Comparator<LeaguePlayer> bestFirst(int clubId, Difficulty difficulty) {
        ToDoubleFunction<LeaguePlayer> judged = p -> judgedWorth(p, clubId, difficulty);
        if (difficulty == Difficulty.EASY) {
            // Not thread-safe, and stale once ratings change: one club's turn on one thread, never beyond the round
            Map<Integer, Double> worth = new HashMap<>();
            judged = p -> worth.computeIfAbsent(p.id(), _ -> judgedWorth(p, clubId, difficulty));
        }
        return Comparator.comparingDouble(judged)
                .reversed()
                .thenComparingInt(LeaguePlayer::id);
    }
}
