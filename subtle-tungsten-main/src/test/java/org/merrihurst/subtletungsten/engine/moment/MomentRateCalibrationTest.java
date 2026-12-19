package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.league.cricket.CricketGrounds;
import org.jooq.CloseableDSLContext;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketAthletes;
import org.merrihurst.subtletungsten.league.cricket.CricketConditioning;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.FixtureSetup;
import org.merrihurst.subtletungsten.league.cricket.FixtureSide;
import org.merrihurst.subtletungsten.league.cricket.FixtureSimulator;
import org.merrihurst.subtletungsten.league.cricket.SquadSelector;
import org.merrihurst.subtletungsten.league.squad.Candidate;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.league.squad.Selection;
import org.merrihurst.subtletungsten.league.world.ClubRoster;
import org.merrihurst.subtletungsten.league.world.GeneratedWorld;
import org.merrihurst.subtletungsten.league.world.PlayerGenerator;
import org.merrihurst.subtletungsten.league.world.WorldGenerator;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Plays fixtures between generated sides of the same division and counts the moments that get past each
 * {@link MomentThreshold}, which is how {@link MomentRule}'s weights were set: a moment every over would make a
 * four-day match unplayable, and none in a T20 would leave nothing to watch. {@code docs/3d-moments.md} aims for
 * about one a session in a four-day match and three or four in a T20 innings by default. It prints what it saw, so
 * that the weights can be tuned by running it with more matches, e.g. {@code -DmomentMatches=100}; the bands it
 * asserts on a short run are looser than the aim.
 */
@Slow
class MomentRateCalibrationTest {

    private static final int MATCHES = Integer.getInteger("momentMatches", 30);

    private static ClubRepository clubs;
    private static GeneratedWorld world;

    @BeforeAll
    static void generate() {
        try (CloseableDSLContext create = DSL.using("jdbc:sqlite::resource:db/static-data.db?open_mode=1")) {
            clubs = new ClubRepository(create);
        }
        world = new WorldGenerator(new PlayerGenerator(CricketAthletes.INSTANCE), CricketGrounds.INSTANCE).generate(clubs.clubs(), clubs.startingDivisions(), 2027,
                new Random(11));
    }

    private static FixtureSide side(int clubId, String name, Fixture fixture, Random random) {
        ClubRoster roster = world.roster(clubId);
        List<Candidate> candidates = roster.players().stream()
                .map(p -> new Candidate(p, CricketConditioning.INSTANCE.atStartOfSeason(random), true)).toList();
        Selection selection = SquadSelector.select(candidates, fixture);
        List<LeaguePlayer> xi = selection.xi().stream()
                .map(id -> roster.players().stream().filter(p -> p.id() == id).findFirst().orElseThrow()).toList();
        return new FixtureSide(clubId, name, xi, selection.specialistId());
    }

    /**
     * What a format's matches came to.
     *
     * @param passing how many moments got past each threshold
     * @param byKind  how many moments got past the default threshold, by kind
     */
    private record Count(int inningses, int overs, Map<MomentThreshold, Integer> passing,
                         Map<Moment.Kind, Integer> byKind) {

        double perInnings(MomentThreshold threshold) {
            return (double) passing.get(threshold) / inningses;
        }

        double perOvers(MomentThreshold threshold, int span) {
            return (double) passing.get(threshold) * span / overs;
        }
    }

    private static Count play(CompetitionFormat format) {
        FixtureSimulator simulator = new FixtureSimulator(new RainForecast());
        List<Integer> division = clubs.startingDivisions().entrySet().stream()
                .filter(e -> e.getValue() == CountyPyramid.TWO).map(Map.Entry::getKey).sorted().toList();
        Random random = new Random(5);
        int inningses = 0;
        int overs = 0;
        Map<MomentThreshold, Integer> passing = new EnumMap<>(MomentThreshold.class);
        for (MomentThreshold threshold : MomentThreshold.values()) {
            passing.put(threshold, 0);
        }
        Map<Moment.Kind, Integer> byKind = new EnumMap<>(Moment.Kind.class);
        for (int i = 0; i < MATCHES; i++) {
            int home = division.get(i % division.size());
            int away = division.get((i + 1 + i / division.size() % (division.size() - 1)) % division.size());
            Fixture fixture = new Fixture(i, 2027, 1, format, CountyPyramid.TWO, 0, home, away, false);
            FixtureSetup setup = FixtureSetup.of(fixture, side(home, "Home " + home, fixture, random),
                    side(away, "Away " + away, fixture, random), PitchType.BALANCED, FixtureSimulator.seedFor(7, i));
            Match match = simulator.simulate(setup).match();
            for (Innings innings : match.inningses()) {
                inningses++;
                overs += innings.getOvers().size();
                List<Moment> moments = MomentRule.of(match, innings, Stakes.NONE).stream()
                        .flatMap(List::stream).flatMap(Optional::stream).toList();
                for (Moment moment : moments) {
                    for (MomentThreshold threshold : MomentThreshold.values()) {
                        if (threshold.lets(moment)) {
                            passing.merge(threshold, 1, Integer::sum);
                        }
                    }
                    if (MomentThreshold.DEFAULT.lets(moment)) {
                        byKind.merge(moment.kind(), 1, Integer::sum);
                    }
                }
            }
        }
        return new Count(inningses, overs, passing, byKind);
    }

    @Test
    void aFourDayMatchHasAboutOneBigMomentASession() {
        Count count = play(CricketFormats.FOUR_DAY);
        int session = MatchType.FOUR_DAY.getOversPerDay() / 3;
        double big = count.perOvers(MomentThreshold.BIG_MOMENTS, session);
        double all = count.perOvers(MomentThreshold.EVERY_WICKET_AND_SIX, session);
        System.out.printf("Moment calibration, %d four-day matches: %.2f a session by default (%s), %.2f with every"
                + " wicket and six%n", MATCHES, big, count.byKind(), all);

        assertTrue(big > 0.6 && big < 1.6, "big moments a session " + big);
        assertTrue(all > big, "every wicket and six a session " + all);
        assertEquals(0, count.passing().get(MomentThreshold.OFF));
    }

    @Test
    void aT20InningsHasThreeOrFourBigMoments() {
        Count count = play(CricketFormats.T20);
        double big = count.perInnings(MomentThreshold.BIG_MOMENTS);
        double all = count.perInnings(MomentThreshold.EVERY_WICKET_AND_SIX);
        System.out.printf("Moment calibration, %d T20 matches: %.2f an innings by default (%s), %.2f with every"
                + " wicket and six%n", MATCHES, big, count.byKind(), all);

        assertTrue(big > 2.5 && big < 4.5, "big moments an innings " + big);
        assertTrue(all > big, "every wicket and six an innings " + all);
        assertEquals(0, count.passing().get(MomentThreshold.OFF));
    }
}
