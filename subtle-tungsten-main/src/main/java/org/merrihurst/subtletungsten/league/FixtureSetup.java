package org.merrihurst.subtletungsten.league;

import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Everything needed to play a fixture. The same setup always plays out the same way.
 *
 * @param pitchLeaning the sort of pitch the ground tends to produce: the home ground's, or the neutral ground's for a
 *                     fixture at a neutral venue
 * @param seed         seeds the match; see {@link FixtureSimulator#seedFor}
 * @param tiredness    by player id, the overs of effort each bowler still feels from earlier matches (see
 *                     {@code Workload.Tiredness}). Anyone not listed starts fresh
 * @param tiredness and injuryChance may not hold nulls
 * @param injuryChance by player id, the chance that each over a player bowls injures them, so that they bowl no more
 *                     in the match. Nothing is drawn for anyone not listed, or listed at zero
 */
public record FixtureSetup(Fixture fixture, FixtureSide home, FixtureSide away, PitchType pitchLeaning, int seed,
                           Influences influences, Map<Integer, Double> tiredness, Map<Integer, Double> injuryChance) {
    public FixtureSetup {
        Objects.requireNonNull(fixture, "fixture");
        Objects.requireNonNull(home, "home");
        Objects.requireNonNull(away, "away");
        Objects.requireNonNull(pitchLeaning, "pitchLeaning");
        Objects.requireNonNull(influences, "influences");
        tiredness = Map.copyOf(tiredness);
        injuryChance = Map.copyOf(injuryChance);
        if (injuryChance.values().stream().anyMatch(chance -> chance < 0 || chance > 1)) {
            throw new IllegalArgumentException("An injury chance is between 0 and 1");
        }
        if (home.clubId() != fixture.homeClubId() || away.clubId() != fixture.awayClubId()) {
            throw new IllegalArgumentException("The sides aren't the fixture's clubs");
        }
        // The engine tells players apart by name, and the result by id
        Set<String> names = new HashSet<>();
        Set<Integer> ids = new HashSet<>();
        for (LeaguePlayer player : Stream.concat(home.xi().stream(), away.xi().stream()).toList()) {
            if (!names.add(player.player().name()) || !ids.add(player.id())) {
                throw new IllegalArgumentException(player.player().name() + " is picked twice, or shares a name or id");
            }
        }
    }

    /**
     * A fixture with every influence, everyone fresh and nobody at risk of injury.
     */
    public static FixtureSetup of(Fixture fixture, FixtureSide home, FixtureSide away, PitchType pitchLeaning,
                                  int seed) {
        return new FixtureSetup(fixture, home, away, pitchLeaning, seed, Influences.ALL, Map.of(), Map.of());
    }

    public FixtureSetup withInfluences(Influences influences) {
        return new FixtureSetup(fixture, home, away, pitchLeaning, seed, influences, tiredness, injuryChance);
    }

    public FixtureSetup withTiredness(Map<Integer, Double> tiredness) {
        return new FixtureSetup(fixture, home, away, pitchLeaning, seed, influences, tiredness, injuryChance);
    }

    public FixtureSetup withInjuryChance(Map<Integer, Double> injuryChance) {
        return new FixtureSetup(fixture, home, away, pitchLeaning, seed, influences, tiredness, injuryChance);
    }

    /**
     * @return the format of the match the fixture is played as
     */
    public MatchType matchType() {
        return matchType(fixture.format());
    }

    public static MatchType matchType(CompetitionFormat format) {
        return switch (format) {
            case FOUR_DAY -> MatchType.FOUR_DAY;
            case ONE_DAY -> MatchType.FIFTY_OVER;
            case T20 -> MatchType.TWENTY_OVER;
        };
    }
}
