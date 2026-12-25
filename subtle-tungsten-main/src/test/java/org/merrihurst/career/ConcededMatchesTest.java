package org.merrihurst.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.squad.PlayerCondition;
import org.merrihurst.career.versus.Outcome;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.subtletungsten.league.cricket.ConcededMatch;
import org.merrihurst.subtletungsten.league.cricket.OwnMatches;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.merrihurst.subtletungsten.league.cricket.WeeklyConcededMatches;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Clubs with too few players who are fit and free concede their matches, whoever manages them.
 */
class ConcededMatchesTest {

    private static final int LONG_OUT = 1000;

    private final OwnMatches own = Worlds.own(Worlds.QUICK);
    /** Kent's first fixture, which the career is stopped at. */
    private final Career career = Worlds.QUICK.advance(Worlds.founded(), UserEvents.NONE).career();
    private final int kent = career.userClub().orElseThrow();
    private final Fixture fixture = Worlds.QUICK.own(career).getFirst();
    private final int opponent = Sides.home(fixture) == kent ? Sides.away(fixture) : Sides.home(fixture);

    /**
     * @return the career with everyone at the clubs injured for the season but so many of each's players
     */
    private static Career depleted(Career career, Set<Integer> clubs, int left) {
        Map<Integer, PlayerCondition> conditions = new HashMap<>(career.squads().conditions());
        for (int club : clubs) {
            List<Integer> squad = java.util.stream.Stream.concat(career.market().contracts().stream(),
                            career.women().market().contracts().stream())
                    .filter(c -> c.clubId() == club).map(c -> c.playerId()).sorted().toList();
            squad.stream().skip(left).forEach(id -> conditions.put(id, new PlayerCondition(0, 0, 0, LONG_OUT, 0)));
        }
        return career.withSquads(career.squads().withConditions(conditions));
    }

    private static Career weekPlayed(Career career, Fixture own) {
        return step(Worlds.QUICK.simulateOwn(career, own.id()));
    }

    private static FixtureResult result(Competition competition, Fixture fixture) {
        return competition.results().stream().filter(r -> r.fixtureId() == fixture.id()).findFirst().orElseThrow();
    }

    private static List<Integer> docked(Competition competition) {
        return competition.deductions().stream().filter(d -> WeeklyConcededMatches.REASON.equals(d.deduction().reason()))
                .map(d -> d.deduction().clubId()).toList();
    }

    @Test
    void aUserWithSevenConcedesAndIsDockedPoints() {
        assertTrue(own.conceded(career, fixture).isEmpty(), "with everyone fit there's a match");
        Career short7 = depleted(career, Set.of(kent), 7);
        assertEquals(List.of(kent), own.conceded(short7, fixture).orElseThrow().clubs());

        Career after = weekPlayed(short7, fixture);

        FixtureResult result = result(after.competition(), fixture);
        assertEquals(opponent, result.classification().winner().getAsInt());
        assertEquals(List.of(kent), ScoreSummary.of(result).conceded());
        assertTrue(result.summary().endsWith("conceded the match, unable to raise 8 players"), result.summary());
        assertTrue(docked(after.competition()).contains(kent));
        assertTrue(after.news().stream().anyMatch(n -> n.text().endsWith("points for conceding a match")));
    }

    @Test
    void anOpponentWithSevenGivesTheUserTheMatch() {
        Career after = weekPlayed(depleted(career, Set.of(opponent), 7), fixture);
        assertEquals(kent, result(after.competition(), fixture).classification().winner().getAsInt());
        assertTrue(docked(after.competition()).contains(opponent));
        assertFalse(docked(after.competition()).contains(kent));
    }

    @Test
    void nobodyWinsWhenNeitherSideCanPlay() {
        Career after = weekPlayed(depleted(career, Set.of(kent, opponent), 0), fixture);
        FixtureResult result = result(after.competition(), fixture);
        assertEquals(Outcome.ABANDONED, Outcome.of(fixture, result));
        assertTrue(docked(after.competition()).containsAll(List.of(kent, opponent)));
    }

    @Test
    void theHostsGoThroughWhenNeitherSideCanPlayACupTie() {
        Fixture tie = new Fixture(9, career.season(), 5, fixture.format(), null, 1, opponent, kent, false);
        FixtureResult result = new ConcededMatch(tie, List.of(opponent, kent)).result(new Clubs(Worlds.CLUBS, career))
                .result();
        assertEquals(opponent, result.classification().winner().getAsInt());
        assertTrue(result.summary().endsWith("go through as hosts"), result.summary());
    }

    @Test
    void aWomensSideConcedesInItsOwnCompetition() {
        Fixture womens = career.women().competition().fixtures().stream().filter(f -> !f.isCup())
                .min(java.util.Comparator.comparingInt(Fixture::week)).orElseThrow();
        Career now = Worlds.founded();
        while (now.week() < womens.week()) {
            now = step(now);
        }
        Career after = step(depleted(now, Set.of(Sides.home(womens)), 3));
        assertEquals(Sides.away(womens),
                result(after.women().competition(), womens).classification().winner().getAsInt());
        assertTrue(docked(after.women().competition()).contains(Sides.home(womens)));
        assertFalse(docked(after.competition()).contains(Sides.home(womens)));
    }

    private static Career step(Career career) {
        int week = career.week();
        Career now = career;
        while (now.week() == week) {
            Advance advance = Worlds.QUICK.advance(now, UserEvents.NONE, 1);
            now = advance.career();
            if (advance.decision() instanceof Decision.OwnFixture stopped) {
                now = Worlds.QUICK.simulateOwn(now, stopped.fixture().id());
            }
        }
        return now;
    }
}
