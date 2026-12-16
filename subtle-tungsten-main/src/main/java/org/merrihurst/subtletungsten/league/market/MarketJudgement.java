package org.merrihurst.subtletungsten.league.market;

import org.merrihurst.subtletungsten.model.Difficulty;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.Comparator;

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
        int ability = PlayerValuation.ability(player.player());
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
     * @return what the club takes the player's captaincy to be, on {@link Team#captaincyScore}'s measure: as it is at
     * normal difficulty, and on a hard one, since captaincy is no promise of what's to come; and on an easy game one it
     * has wrong, by as much as {@link #MISJUDGEMENT} on each of management and tactics, the same each time it looks.
     * Nobody misjudges a player whose captaincy nobody has rated, so such a player stays worth only their ability
     */
    static int judgedCaptaincy(LeaguePlayer player, int clubId, Difficulty difficulty) {
        int score = Team.captaincyScore(player.player());
        if (difficulty != Difficulty.EASY || !Team.captaincyRated(player.player())) {
            return score;
        }
        double error = 2 * PlayerValuation.temperament(player, CAPTAINCY_SALT * (2L * clubId + 1)) - 1;
        return score + (int) Math.round(error * 2 * MISJUDGEMENT);
    }

    /**
     * @return what the club takes the player to be worth to its side, in points of ability: their ability and their
     * captaincy as it judges them (see {@link PlayerValuation#worth})
     */
    static double judgedWorth(LeaguePlayer player, int clubId, Difficulty difficulty) {
        return judged(player, clubId, difficulty)
                + PlayerValuation.captaincyPoints(judgedCaptaincy(player, clubId, difficulty));
    }

    static Comparator<LeaguePlayer> bestFirst(int clubId, Difficulty difficulty) {
        return Comparator.<LeaguePlayer>comparingDouble(p -> judgedWorth(p, clubId, difficulty)).reversed()
                .thenComparingInt(LeaguePlayer::id);
    }
}
