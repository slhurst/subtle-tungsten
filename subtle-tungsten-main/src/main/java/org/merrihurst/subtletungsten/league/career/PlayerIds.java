package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * The ids for the players a career makes.
 */
final class PlayerIds {

    private PlayerIds() {
    }

    /**
     * @return the id for the next man the career makes: one above the highest a man has. Women's ids, from
     * {@link Women#FIRST_PLAYER_ID}, are left out, as their records are kept with the men's, so that a man's id is what
     * it would have been without them
     */
    static int nextMan(Career career) {
        return everyId(career).filter(id -> id < Women.FIRST_PLAYER_ID).max().orElse(0) + 1;
    }

    /**
     * @return the id for the next woman the career makes: one above the highest anyone has, and never below
     * {@link Women#FIRST_PLAYER_ID}
     */
    static int nextWoman(Career career) {
        return Math.max(everyId(career).max().orElse(0) + 1, Women.FIRST_PLAYER_ID);
    }

    /**
     * @return the id of every player the career knows of, past ones with a record included
     */
    private static IntStream everyId(Career career) {
        IntStream players = Stream.of(career.market().players().stream(),
                        career.world().amateurRosters().stream().flatMap(r -> r.players().stream()),
                        career.squads().academy().players(), career.women().players())
                .flatMap(s -> s).mapToInt(LeaguePlayer::id);
        return IntStream.concat(players, career.squads().records().keySet().stream().mapToInt(Integer::intValue));
    }
}
