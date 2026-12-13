package org.merrihurst.subtletungsten.league;

import org.merrihurst.subtletungsten.engine.Groundkeeping;
import org.merrihurst.subtletungsten.league.squad.Injuries;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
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
 * @param injuries     whether bowling can injure a player, as {@link Injuries#injuredBowling} says: the more tired and
 *                     the older, the likelier. An injured player bats on if they can but bowls no more in the match.
 *                     {@link Injuries#OFF} draws nothing
 * @param ground       where it's played, which the match keeps. It changes nothing about how the fixture plays yet
 * @param groundkeeping how well the ground is kept, which shapes its pitch and how long rain holds play up.
 *                     {@link Groundkeeping#STANDARD} draws as before groundstaff were counted
 */
public record FixtureSetup(Fixture fixture, FixtureSide home, FixtureSide away, PitchType pitchLeaning, int seed,
                           Influences influences, Map<Integer, Double> tiredness, Injuries injuries,
                           MatchGround ground, Groundkeeping groundkeeping) {
    public FixtureSetup {
        Objects.requireNonNull(fixture, "fixture");
        Objects.requireNonNull(home, "home");
        Objects.requireNonNull(away, "away");
        Objects.requireNonNull(pitchLeaning, "pitchLeaning");
        Objects.requireNonNull(influences, "influences");
        tiredness = Map.copyOf(tiredness);
        Objects.requireNonNull(injuries, "injuries");
        Objects.requireNonNull(ground, "ground");
        Objects.requireNonNull(groundkeeping, "groundkeeping");
        // A fixture's teams take their clubs' ids (FixtureSide.team), so the match's home team is the home club
        if (ground.homeTeamId().isPresent() && ground.homeTeamId().getAsLong() != fixture.homeClubId()) {
            throw new IllegalArgumentException("The ground isn't the home club's");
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
     * A fixture with every influence, everyone fresh and no injuries, at {@link MatchGround#NEUTRAL}, kept as
     * usual.
     */
    public static FixtureSetup of(Fixture fixture, FixtureSide home, FixtureSide away, PitchType pitchLeaning,
                                  int seed) {
        return new FixtureSetup(fixture, home, away, pitchLeaning, seed, Influences.ALL, Map.of(), Injuries.OFF,
                MatchGround.NEUTRAL, Groundkeeping.STANDARD);
    }

    public FixtureSetup withInfluences(Influences influences) {
        return new FixtureSetup(fixture, home, away, pitchLeaning, seed, influences, tiredness, injuries, ground,
                groundkeeping);
    }

    public FixtureSetup withTiredness(Map<Integer, Double> tiredness) {
        return new FixtureSetup(fixture, home, away, pitchLeaning, seed, influences, tiredness, injuries, ground,
                groundkeeping);
    }

    public FixtureSetup withInjuries(Injuries injuries) {
        return new FixtureSetup(fixture, home, away, pitchLeaning, seed, influences, tiredness, injuries, ground,
                groundkeeping);
    }

    public FixtureSetup withGround(MatchGround ground) {
        return new FixtureSetup(fixture, home, away, pitchLeaning, seed, influences, tiredness, injuries, ground,
                groundkeeping);
    }

    public FixtureSetup withGroundkeeping(Groundkeeping groundkeeping) {
        return new FixtureSetup(fixture, home, away, pitchLeaning, seed, influences, tiredness, injuries, ground,
                groundkeeping);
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
