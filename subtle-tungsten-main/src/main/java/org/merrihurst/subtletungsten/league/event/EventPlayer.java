package org.merrihurst.subtletungsten.league.event;

import java.util.List;
import java.util.Map;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.ClubChoicesFor;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.merrihurst.subtletungsten.league.squad.Candidate;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.model.league.Fixture;

/**
 * Plays the events of a career that the user doesn't play themselves, which is all a career's weekly loop needs of a
 * sport: given a day's fixtures, the sport picks its entrants' sides, sets each event up and plays it. Cricket's is
 * {@code CricketEvents}, which picks elevens and has a fixture player simulate them.
 * <p>
 * The core never sees how an event is set up, so a race with every team of a series in it is set up as a sport likes.
 * An implementation keeps nothing from one week to the next, and each event is seeded by the fixture alone, so that an
 * event is played the same whenever it's played.
 */
public interface EventPlayer {

    /**
     * Gets a week's play ready, once for the week, as what it's set up from (the clubs, the market, whose choices
     * are whose) stays the same through it.
     *
     * @param career  the career as it is when the week's play begins
     * @param clubs   its clubs this week
     * @param book    its market this week
     * @param choices whose decisions each club's are
     */
    Matchday matchday(Career career, Clubs clubs, MarketBook book, ClubChoicesFor choices);

    /**
     * Plays a week's events, a day's at a time.
     */
    interface Matchday {

        /**
         * Sets up and plays events that don't depend on each other, in any order or at once.
         *
         * @param conditions the players' conditions as the day begins, which the caller moves on after each day
         * @return what came of each, in the order given
         */
        List<PlayedFixture> play(List<Fixture> fixtures, Map<Integer, PlayerCondition> conditions);

        /**
         * Everyone a club could pick from for an event, as it would find them, which the user's dressing room judges
         * who was left out by. None by default, so that the dressing room counts nobody as left out.
         */
        default List<Candidate> candidates(int clubId, Fixture fixture, Map<Integer, PlayerCondition> conditions) {
            return List.of();
        }
    }
}
