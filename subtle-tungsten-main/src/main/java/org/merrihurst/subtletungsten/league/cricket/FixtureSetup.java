package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.subtletungsten.engine.Groundkeeping;
import org.merrihurst.subtletungsten.engine.TimeOfYear;
import org.merrihurst.subtletungsten.model.HeadToHead;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.pitch.Groundsperson;
import org.merrihurst.subtletungsten.model.pitch.PitchRequest;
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
 * @param pitchRequest what the home club asked its groundsperson for
 * @param groundsperson the head groundsperson who prepares the pitch, or {@code null} if the ground has none, as a
 *                      neutral one hasn't
 * @param nerves       by player id, how much the occasion weighs on each player (see {@code PlayerMind.nerves}).
 *                     Anyone not listed feels nothing of it, so with none listed it plays as an ordinary match
 * @param confidence   by player id, how sure of themselves each player is from the matches before, from -1 to 1 (see
 *                     {@code PlayerMind.confidence}). Anyone not listed has nothing to be sure or unsure of, so with
 *                     none listed it plays as a match outside a career
 * @param history      who of those playing has got whom out before, which the captains and bowlers go by
 * @param time         the time of year it's played at, which shapes its weather and pitch. {@link TimeOfYear#UNKNOWN}
 *                     draws as a match outside a career does
 * @param dayNight     whether it's a four-day match played into the evening with a pink ball (see {@link DayNightRounds})
 */
public record FixtureSetup(Fixture fixture, FixtureSide home, FixtureSide away, PitchType pitchLeaning, int seed,
                           Influences influences, Map<Integer, Double> tiredness, Injuries injuries,
                           MatchGround ground, Groundkeeping groundkeeping, PitchRequest pitchRequest,
                           Groundsperson groundsperson, Map<Integer, Double> nerves, Map<Integer, Double> confidence,
                           HeadToHead history, TimeOfYear time, boolean dayNight) {
    public FixtureSetup {
        nerves = nerves == null ? Map.of() : Map.copyOf(nerves);
        confidence = confidence == null ? Map.of() : Map.copyOf(confidence);
        history = history == null ? HeadToHead.NONE : history;
        pitchRequest = pitchRequest == null ? PitchRequest.AS_IT_COMES : pitchRequest;
        Objects.requireNonNull(fixture, "fixture");
        Objects.requireNonNull(home, "home");
        Objects.requireNonNull(away, "away");
        Objects.requireNonNull(pitchLeaning, "pitchLeaning");
        Objects.requireNonNull(influences, "influences");
        tiredness = Map.copyOf(tiredness);
        Objects.requireNonNull(injuries, "injuries");
        Objects.requireNonNull(ground, "ground");
        Objects.requireNonNull(groundkeeping, "groundkeeping");
        Objects.requireNonNull(time, "time");
        // A fixture's teams take their clubs' ids (FixtureSide.team), so the match's home team is the home club
        if (ground.homeTeamId().isPresent() && ground.homeTeamId().getAsLong() != Sides.home(fixture)) {
            throw new IllegalArgumentException("The ground isn't the home club's");
        }
        if (home.clubId() != Sides.home(fixture) || away.clubId() != Sides.away(fixture)) {
            throw new IllegalArgumentException("The sides aren't the fixture's clubs");
        }
        // The engine tells players apart by name, and the result by id
        Set<String> names = new HashSet<>();
        Set<Integer> ids = new HashSet<>();
        for (LeaguePlayer player : Stream.concat(home.xi().stream(), away.xi().stream()).toList()) {
            if (!names.add(player.name()) || !ids.add(player.id())) {
                throw new IllegalArgumentException(player.name() + " is picked twice, or shares a name or id");
            }
        }
    }

    /**
     * A fixture with every influence, everyone fresh and no injuries, at {@link MatchGround#NEUTRAL}, kept as
     * usual, at no time of year in particular.
     */
    public static FixtureSetup of(Fixture fixture, FixtureSide home, FixtureSide away, PitchType pitchLeaning,
                                  int seed) {
        return new FixtureSetup(fixture, home, away, pitchLeaning, seed, Influences.ALL, Map.of(), Injuries.OFF,
                MatchGround.NEUTRAL, Groundkeeping.STANDARD, PitchRequest.AS_IT_COMES, null, Map.of(), Map.of(),
                HeadToHead.NONE, TimeOfYear.UNKNOWN, false);
    }

    /**
     * A fixture whose pitch is prepared as it comes.
     */
    public FixtureSetup(Fixture fixture, FixtureSide home, FixtureSide away, PitchType pitchLeaning, int seed,
                        Influences influences, Map<Integer, Double> tiredness, Injuries injuries, MatchGround ground,
                        Groundkeeping groundkeeping) {
        this(fixture, home, away, pitchLeaning, seed, influences, tiredness, injuries, ground, groundkeeping,
                PitchRequest.AS_IT_COMES, null, Map.of(), Map.of(), HeadToHead.NONE, TimeOfYear.UNKNOWN, false);
    }

    /**
     * A fixture nobody is nervous about, or brings any confidence to.
     */
    public FixtureSetup(Fixture fixture, FixtureSide home, FixtureSide away, PitchType pitchLeaning, int seed,
                        Influences influences, Map<Integer, Double> tiredness, Injuries injuries, MatchGround ground,
                        Groundkeeping groundkeeping, PitchRequest pitchRequest, Groundsperson groundsperson) {
        this(fixture, home, away, pitchLeaning, seed, influences, tiredness, injuries, ground, groundkeeping,
                pitchRequest, groundsperson, Map.of(), Map.of(), HeadToHead.NONE, TimeOfYear.UNKNOWN, false);
    }

    public FixtureSetup withInfluences(Influences influences) {
        return new FixtureSetup(fixture, home, away, pitchLeaning, seed, influences, tiredness, injuries, ground,
                groundkeeping, pitchRequest, groundsperson, nerves, confidence, history, time, dayNight);
    }

    public FixtureSetup withTiredness(Map<Integer, Double> tiredness) {
        return new FixtureSetup(fixture, home, away, pitchLeaning, seed, influences, tiredness, injuries, ground,
                groundkeeping, pitchRequest, groundsperson, nerves, confidence, history, time, dayNight);
    }

    public FixtureSetup withInjuries(Injuries injuries) {
        return new FixtureSetup(fixture, home, away, pitchLeaning, seed, influences, tiredness, injuries, ground,
                groundkeeping, pitchRequest, groundsperson, nerves, confidence, history, time, dayNight);
    }

    public FixtureSetup withGround(MatchGround ground) {
        return new FixtureSetup(fixture, home, away, pitchLeaning, seed, influences, tiredness, injuries, ground,
                groundkeeping, pitchRequest, groundsperson, nerves, confidence, history, time, dayNight);
    }

    public FixtureSetup withGroundkeeping(Groundkeeping groundkeeping) {
        return new FixtureSetup(fixture, home, away, pitchLeaning, seed, influences, tiredness, injuries, ground,
                groundkeeping, pitchRequest, groundsperson, nerves, confidence, history, time, dayNight);
    }

    /**
     * @param newRequest       what the home club asks for
     * @param newGroundsperson who prepares the pitch, or {@code null} for no one
     */
    public FixtureSetup withPitchRequest(PitchRequest newRequest, Groundsperson newGroundsperson) {
        return new FixtureSetup(fixture, home, away, pitchLeaning, seed, influences, tiredness, injuries, ground,
                groundkeeping, newRequest, newGroundsperson, nerves, confidence, history, time, dayNight);
    }

    public FixtureSetup withNerves(Map<Integer, Double> nerves) {
        return new FixtureSetup(fixture, home, away, pitchLeaning, seed, influences, tiredness, injuries, ground,
                groundkeeping, pitchRequest, groundsperson, nerves, confidence, history, time, dayNight);
    }

    public FixtureSetup withConfidence(Map<Integer, Double> confidence) {
        return new FixtureSetup(fixture, home, away, pitchLeaning, seed, influences, tiredness, injuries, ground,
                groundkeeping, pitchRequest, groundsperson, nerves, confidence, history, time, dayNight);
    }

    public FixtureSetup withHistory(HeadToHead history) {
        return new FixtureSetup(fixture, home, away, pitchLeaning, seed, influences, tiredness, injuries, ground,
                groundkeeping, pitchRequest, groundsperson, nerves, confidence, history, time, dayNight);
    }

    public FixtureSetup at(TimeOfYear time) {
        return new FixtureSetup(fixture, home, away, pitchLeaning, seed, influences, tiredness, injuries, ground,
                groundkeeping, pitchRequest, groundsperson, nerves, confidence, history, time, dayNight);
    }

    public FixtureSetup withDayNight(boolean dayNight) {
        return new FixtureSetup(fixture, home, away, pitchLeaning, seed, influences, tiredness, injuries, ground,
                groundkeeping, pitchRequest, groundsperson, nerves, confidence, history, time, dayNight);
    }

    /**
     * @return the format of the match the fixture is played as
     */
    public MatchType matchType() {
        return matchType(fixture.format());
    }

    public static MatchType matchType(CompetitionFormat format) {
        return CricketFormats.pick(format, MatchType.FOUR_DAY, MatchType.FIFTY_OVER, MatchType.TWENTY_OVER);
    }
}
