package org.merrihurst.subtletungsten.league.world;

import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.ClubSide;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.league.Rivalry;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.ToDoubleFunction;

/**
 * The clubs a career is played among, which never change: cricket's come from the app's static data (the app's
 * {@code ClubRepository}), and another sport's, or a test's, from wherever it keeps them. The career asks this rather
 * than the database so that the core can be built and tested without the app.
 */
public interface ClubDirectory {

    /**
     * The id of the place that isn't a club's: where a fixture with no host is played, such as a cup final.
     */
    int HEADQUARTERS = 0;

    /**
     * @return the clubs that have no professional side, which a career's amateur world is made around
     */
    List<Club> towns();

    /**
     * @return the clubs' sides of a category
     */
    List<ClubSide> sides(Category category);

    /**
     * @return the professional clubs, in id order
     */
    List<Club> clubs();

    /**
     * @return the club with the id
     * @throws IllegalArgumentException if there's none
     */
    Club club(int id);

    /**
     * @return the club whose county a town club is in, if it is in one
     */
    OptionalInt countyOf(int clubId);

    /**
     * @return the division each professional club starts in
     */
    Map<Integer, Division> startingDivisions();

    /**
     * @return how far north each club is, which sorts out which of two clubs travels the further
     */
    ToDoubleFunction<Club> northing();

    /**
     * @return the club's home ground
     */
    Ground ground(int clubId);

    /**
     * @return the ground of {@link #HEADQUARTERS}
     */
    Ground headquarters();

    /**
     * @return every pair of clubs that are rivals
     */
    List<Rivalry> rivalries();

    /**
     * @return the rivalry between two clubs, if they have one
     */
    Optional<Rivalry> rivalry(int clubId, int otherClubId);
}
