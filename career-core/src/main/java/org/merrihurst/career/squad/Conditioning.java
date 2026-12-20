package org.merrihurst.career.squad;

import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.LeaguePlayer;

import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * A sport's rules for what playing does to a player's {@link PlayerCondition}: their form, how tired a fixture leaves
 * them and who gets hurt. The career keeps the conditions, rests players between fixtures and pays the medical staff
 * ({@link Medical}); only the sport knows what a performance says about form, or what makes someone break down (see
 * {@code docs/sports-framework.md}).
 */
public interface Conditioning {

    /**
     * @return a player starting a season rested and fit, in whatever form chance gives them
     */
    PlayerCondition atStartOfSeason(RandomGenerator random);

    /**
     * @param lift what the club's head coach adds, in rating points, before the form is rounded, so that nothing
     *             changes with the usual head coach
     * @return the form to play a fixture in: the rolling form, the coach's lift and a little luck on the day
     */
    int matchForm(PlayerCondition condition, RandomGenerator random, double lift);

    /**
     * @return the form to play a fixture in with the usual head coach, who lifts nothing
     */
    default int matchForm(PlayerCondition condition, RandomGenerator random) {
        return matchForm(condition, random, 0);
    }

    /**
     * Carries a played fixture into the form, tiredness and appearances of those who took part. Injuries aren't drawn
     * here; see {@link #injuries}, which comes next.
     * <p>
     * Only those who took part are returned, for the career to put among the rest ({@code putAll}): it keeps a
     * condition for every player in the world, and copying them all for each fixture took longer than a week's other
     * rules together.
     *
     * @param players       the players who took part, by id, and any others
     * @param medicalShares each club's medical spending against its division's standard, by club id; a club not
     *                      listed spends the standard
     * @return the conditions of those who played, as they now are. Someone with no condition yet is taken to have
     *         been fresh
     */
    Map<Integer, PlayerCondition> afterFixture(Map<Integer, PlayerCondition> conditions,
                                               Map<Integer, LeaguePlayer> players, Fixture fixture,
                                               FixtureResult result, Map<Integer, Double> medicalShares);

    /**
     * Draws the injuries picked up in a fixture, once {@link #afterFixture} has added what it took out of everyone,
     * drawing only from the generator given, which should be theirs alone.
     *
     * @param conditions      everyone's, with what {@link #afterFixture} returned put among them
     * @param injuredInMatch  the ids of those the fixture itself hurt, who are out for a spell and not drawn for again
     * @param medicalSpending each club's, by club id; a club not listed spends nothing
     * @return the conditions of those hurt, now out of action, and of nobody else, to be put among the rest
     *         ({@code putAll}) as {@link #afterFixture}'s are
     */
    Map<Integer, PlayerCondition> injuries(Map<Integer, PlayerCondition> conditions,
                                           Map<Integer, LeaguePlayer> players, FixtureResult result,
                                           Set<Integer> injuredInMatch, Map<Integer, Long> medicalSpending,
                                           RandomGenerator random);

    /**
     * @param load the player's carried tiredness
     * @return how likely playing a fixture in this state is to hurt them, in words
     */
    InjuryRisk risk(LeaguePlayer player, double load);
}
