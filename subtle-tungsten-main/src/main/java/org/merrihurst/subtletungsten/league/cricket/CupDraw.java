package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.competition.CupRoundDraw;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;

import java.util.*;
import java.util.random.RandomGenerator;

/**
 * Draws the Challenge Cup a round at a time. The draw is open with no seeding, and the first club drawn is at home
 * whatever its tier. The final is at a neutral ground.
 */
public class CupDraw {

    /**
     * @param winners   those that came through the round before; empty for the first
     * @param divisions the clubs in each division this season
     * @param amateurs  the amateur clubs, which all enter in the first round
     * @return everyone who is in the draw for the round
     */
    public List<Integer> entrants(CupRound round, List<Integer> winners, Map<Division, List<Integer>> divisions,
                                  List<Integer> amateurs) {
        List<Integer> entrants = new ArrayList<>(round == CupRound.FIRST_QUALIFYING ? amateurs : winners);
        for (Division division : CountyPyramid.PYRAMID.of(Category.MEN)) {
            if (round.joining().contains(division)) {
                entrants.addAll(divisions.getOrDefault(division, List.of()));
            }
        }
        return List.copyOf(entrants);
    }

    /**
     * @param firstFixtureId the id of the first tie; the rest count up from it
     * @throws IllegalArgumentException if the entrants can't be cut to the round's number of survivors in one round
     */
    public CupRoundDraw draw(CupRound round, int season, List<Integer> entrants, long firstFixtureId,
                             RandomGenerator random) {
        return draw(round, round.survivors(), season, entrants, firstFixtureId, random);
    }

    /**
     * As {@link #draw(CupRound, int, List, long, RandomGenerator)}, for a cup whose rounds leave other numbers through,
     * as the Women's Cup's do.
     *
     * @param survivors how many go through the round
     */
    public CupRoundDraw draw(CupRound round, int survivors, int season, List<Integer> entrants, long firstFixtureId,
                             RandomGenerator random) {
        int ties = entrants.size() - survivors;
        if (ties < 0 || 2 * ties > entrants.size()) {
            throw new IllegalArgumentException(
                    "The " + round.label() + " can't be drawn with " + entrants.size() + " clubs");
        }
        List<Integer> hat = new ArrayList<>(entrants);
        Collections.shuffle(hat, random);
        List<Fixture> fixtures = new ArrayList<>(ties);
        for (int i = 0; i < ties; i++) {
            fixtures.add(new Fixture(firstFixtureId + i, season, SeasonCalendar.cupWeek(round.number()),
                    CricketFormats.ONE_DAY, null, round.number(), hat.get(2 * i), hat.get(2 * i + 1),
                    round == CupRound.FINAL));
        }
        return new CupRoundDraw(round.number(), fixtures, hat.subList(2 * ties, hat.size()));
    }
}
