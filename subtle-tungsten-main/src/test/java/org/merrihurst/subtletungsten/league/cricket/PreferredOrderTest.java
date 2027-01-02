package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.squad.Candidate;
import org.merrihurst.career.squad.Selection;
import org.merrihurst.career.squad.SquadFixtures;
import org.merrihurst.career.world.ClubRoster;
import org.merrihurst.career.world.GeneratedWorld;
import org.merrihurst.career.world.PlayerGenerator;
import org.merrihurst.career.world.WorldGenerator;
import org.merrihurst.career.Worlds;
import org.merrihurst.subtletungsten.model.players.BattingPreference;
import org.merrihurst.subtletungsten.model.players.BattingRole;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PreferredOrderTest {

    private static Candidate batter(int id, int rating, BattingPreference preference) {
        LeaguePlayer player = SquadFixtures.batter(id, rating);
        return SquadFixtures.candidate(new LeaguePlayer(id,
                new Cricketer(Cricketer.player(player).withPreference(preference)), player.age(),
                player.nationality(), player.overseas(), player.potential()), 0, true);
    }

    private static Candidate batter(int id, int rating, BattingRole role) {
        return batter(id, rating, new BattingPreference(role, BattingPreference.MOST));
    }

    private static Candidate anywhere(int id, int rating) {
        return batter(id, rating, BattingPreference.NONE);
    }

    private static List<Integer> order(Candidate... best) {
        return PreferredOrder.of(List.of(best), PreferredOrderTest::rating).stream().map(c -> c.player().id())
                .toList();
    }

    private static int rating(Candidate candidate) {
        return Cricketer.player(candidate.player()).battingAttributes().overallRating();
    }

    @Test
    void battersOfMuchTheSameStandardBatWhereTheyPrefer() {
        assertEquals(List.of(6, 7, 3, 4, 1, 2, 5), order(batter(1, 70, BattingRole.MIDDLE_ORDER),
                batter(2, 69, BattingRole.MIDDLE_ORDER), batter(3, 68, BattingRole.TOP_ORDER),
                batter(4, 67, BattingRole.TOP_ORDER), anywhere(5, 66), batter(6, 65, BattingRole.OPENER),
                batter(7, 64, BattingRole.OPENER)));
    }

    @Test
    void nobodyGoesInAheadOfAFarBetterBatterForLikingItThere() {
        List<Integer> order = order(batter(1, 80, BattingRole.MIDDLE_ORDER), batter(2, 79, BattingRole.MIDDLE_ORDER),
                anywhere(3, 78), anywhere(4, 77), anywhere(5, 76), batter(6, 63, BattingRole.OPENER),
                batter(7, 62, BattingRole.OPENER));
        assertEquals(List.of(6, 7), order.subList(5, 7));
        assertEquals(List.of(3, 4), order.subList(0, 2));
    }

    @Test
    void theSevenBestBattersFillTheFirstSevenPlaces() {
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 7, 8, 9), order(anywhere(1, 70), anywhere(2, 70), anywhere(3, 70),
                anywhere(4, 70), anywhere(5, 70), anywhere(6, 70), anywhere(7, 70), batter(8, 69, BattingRole.OPENER),
                batter(9, 69, BattingRole.MIDDLE_ORDER)));
    }

    @Test
    void aMildPreferenceIsNotWorthSendingABetterBatterInLower() {
        BattingPreference mild = new BattingPreference(BattingRole.OPENER, 10);
        assertEquals(List.of(1, 2, 3, 4, 5), order(anywhere(1, 70), anywhere(2, 69), batter(3, 61, mild),
                batter(4, 60, mild), anywhere(5, 59)));
    }

    @Test
    void aSideThatDoesNotMindWhereItBatsKeepsItsOrder() {
        List<Candidate> best = IntStream.rangeClosed(1, 11).mapToObj(id -> anywhere(id, 70 - id)).toList();
        assertEquals(best, PreferredOrder.of(best, PreferredOrderTest::rating));
        assertEquals(best, PreferredOrder.of(best, _ -> 60));
    }

    @Test
    void aShortSideIsStillWhole() {
        // With three there's an opening pair and one more, so somebody who'd rather not must open
        assertEquals(List.of(2, 3, 1), order(batter(1, 70, BattingRole.MIDDLE_ORDER), anywhere(2, 69),
                anywhere(3, 68)));
        assertEquals(List.of(), order());
    }

    /**
     * Over the clubs of a generated world, most batters bat in their place, and more of those who mind a good deal. {@code docs/batting-roles.md} records the numbers, which this prints.
     */
    @Test
    void mostBattersOfAGeneratedWorldBatWhereTheyPrefer() {
        GeneratedWorld world = new WorldGenerator(new PlayerGenerator(CricketAthletes.INSTANCE), CricketGrounds.INSTANCE)
                .generate(Worlds.CLUBS.clubs(), Worlds.CLUBS.startingDivisions(), 2027, new Random(11));
        int minding = 0;
        int inRole = 0;
        int farOut = 0;
        int strong = 0;
        int strongInRole = 0;
        double fit = 0;
        int sides = 0;
        for (CompetitionFormat format : CricketFormats.ALL) {
            Random random = new Random(5);
            for (int club : Worlds.CLUBS.startingDivisions().keySet().stream().sorted().toList()) {
                List<BattingPreference> order = preferences(world.roster(club), format, random);
                sides++;
                for (int i = 0; i < order.size(); i++) {
                    BattingPreference preference = order.get(i);
                    fit += preference.ratingPoints(i + 1);
                    if (preference.none()) {
                        continue;
                    }
                    int steps = preference.role().stepsFrom(BattingRole.at(i + 1));
                    boolean minds = preference.strength() >= 67;
                    minding++;
                    inRole += steps == 0 ? 1 : 0;
                    farOut += steps > 1 ? 1 : 0;
                    strong += minds ? 1 : 0;
                    strongInRole += minds && steps == 0 ? 1 : 0;
                }
            }
        }
        System.out.printf("Batting roles: %.0f%% in role, %.0f%% of the strong ones, %.0f%% two or more roles out;"
                + " fit %.2f points a side%n", 100.0 * inRole / minding, 100.0 * strongInRole / strong,
                100.0 * farOut / minding, fit / sides);
        assertTrue(inRole > 0.55 * minding, inRole + " of " + minding);
        assertTrue(strongInRole > 0.65 * strong, strongInRole + " of " + strong);
        assertTrue(farOut < 0.2 * minding, farOut + " of " + minding);
    }

    private static List<BattingPreference> preferences(ClubRoster roster, CompetitionFormat format, Random random) {
        List<Candidate> candidates = new ArrayList<>();
        roster.players().forEach(p -> candidates.add(
                new Candidate(p, CricketConditioning.INSTANCE.atStartOfSeason(random), true)));
        Fixture fixture = SquadFixtures.fixture(format);
        Selection selection = SquadSelector.select(candidates, fixture);
        Map<Integer, BattingPreference> byId = roster.players().stream()
                .collect(Collectors.toMap(LeaguePlayer::id, p -> Cricketer.player(p).preference()));
        return selection.xi().stream().map(byId::get).toList();
    }
}
