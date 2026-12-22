package org.merrihurst.subtletungsten.league.cricket.seconds;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.Advance;
import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.Decision;
import org.merrihurst.career.UserEvents;
import org.merrihurst.career.WeeklyStep;
import org.merrihurst.career.Worlds;
import org.merrihurst.career.event.PlayedFixture;
import org.merrihurst.career.market.MarketBook;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.squad.Candidate;
import org.merrihurst.career.squad.PlayerCondition;
import org.merrihurst.career.squad.Selection;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.league.cricket.CricketEvents;
import org.merrihurst.subtletungsten.league.cricket.CricketLine;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.cricket.FixtureSetup;
import org.merrihurst.subtletungsten.league.cricket.FixtureSide;
import org.merrihurst.subtletungsten.league.cricket.FixtureSimulator;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.persistence.CareerMapper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecondElevenWeekTest {

    /**
     * The founded career once its second elevens' first round has been played, with the stand-in cricket, and everyone
     * who played for a first team in that round's week.
     */
    private static final class AfterFirstRound {
        static final Set<Integer> FIRST_TEAMS = new HashSet<>();
        static final Career CAREER = playTo(Worlds.founded(), SecondElevenSchedule.WEEKS[0] + 1, FIRST_TEAMS);
    }

    private static Career playTo(Career from, int week, Set<Integer> firstTeams) {
        Career career = from;
        while (career.season() == from.season() && career.week() < week) {
            Advance advance = Worlds.QUICK.advance(career, UserEvents.NONE);
            career = advance.career();
            advance.played().stream().filter(r -> r.week() == SecondElevenSchedule.WEEKS[0])
                    .forEach(r -> r.result().performances().forEach(p -> firstTeams.add(p.playerId())));
            if (advance.decision() instanceof Decision.OwnFixture own) {
                career = Worlds.QUICK.simulateOwn(career, own.fixture().id());
            }
        }
        return career;
    }

    @Test
    void theFirstRoundIsPlayedInItsWeek() {
        Career career = AfterFirstRound.CAREER;
        SecondElevens seconds = SecondElevens.of(career);
        assertEquals(career.season(), seconds.season());
        List<Fixture> round = seconds.fixtures().stream().filter(f -> f.week() == SecondElevenSchedule.WEEKS[0])
                .toList();
        assertFalse(round.isEmpty());
        Set<Long> played = new HashSet<>();
        seconds.results().forEach(r -> played.add(r.fixtureId()));
        assertTrue(round.stream().filter(f -> played.contains(f.id())).count() > round.size() * 3 / 4,
                "most clubs raise a side: " + played.size() + " of " + round.size());
        assertTrue(seconds.results().stream().allMatch(r -> r.performances().isEmpty()),
                "the results are kept as a fixture list needs them, the figures apart");
        assertEquals(round.size(), SecondElevens.fixtures(career).stream()
                .filter(f -> f.week() == SecondElevenSchedule.WEEKS[0]).count());
    }

    @Test
    void nobodyWhoPlayedForTheFirstTeamThatWeekPlaysForTheSecondEleven() {
        Career career = AfterFirstRound.CAREER;
        assertFalse(AfterFirstRound.FIRST_TEAMS.isEmpty());
        Set<Integer> seconds = SecondElevens.of(career).figures().keySet();
        assertFalse(seconds.isEmpty());
        assertTrue(seconds.stream().noneMatch(AfterFirstRound.FIRST_TEAMS::contains));
    }

    @Test
    void aCareerSavedWithoutSecondElevensPlaysThemFromItsNextRound() {
        Career saved = AfterFirstRound.CAREER.withExtension(SecondElevens.EXTENSION, null);
        Career career = playTo(saved, SecondElevenSchedule.WEEKS[1] + 1, new HashSet<>());

        Map<Long, Integer> weeks = new java.util.HashMap<>();
        SecondElevens.fixtures(career).forEach(f -> weeks.put(f.id(), f.week()));
        assertEquals(career.season(), SecondElevens.of(career).season());
        assertFalse(SecondElevens.of(career).results().isEmpty());
        assertTrue(SecondElevens.of(career).results().stream()
                .allMatch(r -> weeks.get(r.fixtureId()) == SecondElevenSchedule.WEEKS[1]));
    }

    @Test
    void everyoneWhoPlayedHasAnAppearanceForTheSeason() {
        Career career = AfterFirstRound.CAREER;
        SecondElevens seconds = SecondElevens.of(career);
        int played = SecondElevens.results(career).size();
        long appearances = seconds.figures().keySet().stream()
                .mapToInt(id -> SecondElevens.appearances(career, id, career.season())).sum();
        assertEquals(22L * played, appearances);
        assertTrue(seconds.figures().keySet().stream().allMatch(id -> seconds.appearances(id, career.season()) == 1));
    }

    @Test
    void academyYoungstersPlayForTheSecondEleven() {
        Career career = AfterFirstRound.CAREER;
        assertTrue(career.squads().academy().players()
                .anyMatch(p -> SecondElevens.appearances(career, p.id(), career.season()) > 0));
    }

    @Test
    void aRoundOfRealMatchesChangesNothingButTheSecondElevens() {
        Career career = Worlds.founded();
        int round = SecondElevenSchedule.WEEKS[0];
        WeeklyStep.Week week = new WeeklyStep.Week(career.season(), round, new Clubs(Worlds.CLUBS, career),
                MarketBook.open(career.market(), career.sport().squads(), round), List.of(), Map.of(),
                new ArrayList<>(), new ArrayList<>(), career, career,
                new CricketEvents(new FixtureSimulator(new RainForecast())));

        Career after = new SecondElevenWeek().apply(career, week);

        assertEquals(career, after.withExtension(SecondElevens.EXTENSION, null));
        SecondElevens seconds = SecondElevens.of(after);
        assertFalse(seconds.results().isEmpty());
        assertTrue(seconds.results().stream().anyMatch(r -> r.summary().contains(" 2nd XI won by ")),
                "the results name the sides as their 2nd XIs");
        int runs = seconds.figures().values().stream()
                .mapToInt(r -> CricketLine.of(r.total()).runs()).sum();
        assertTrue(runs > 200 * seconds.results().size(), "a one-day match's runs: " + runs);
    }

    @Test
    void theSecondElevensReadBackAsTheyWere() {
        Career career = AfterFirstRound.CAREER;
        assertEquals(SecondElevens.of(career),
                SecondElevens.of(CareerMapper.decode(CareerMapper.encode(career))));
    }

    @Test
    void aNewSeasonForgetsThoseWhoHaveLeftTheGame() {
        SecondElevens seconds = SecondElevens.of(AfterFirstRound.CAREER);
        int kept = seconds.figures().keySet().iterator().next();
        SecondElevens next = seconds.startingSeason(seconds.season() + 1, List.of(), id -> id == kept);
        assertEquals(Set.of(kept), next.figures().keySet());
        assertTrue(next.results().isEmpty());
        assertEquals(seconds.season() + 1, next.season());
    }

    @Test
    void nothingIsPlayedWithoutCricketsEvents() {
        Career career = Worlds.founded();
        WeeklyStep.Week week = new WeeklyStep.Week(career.season(), SecondElevenSchedule.WEEKS[0], null, null,
                List.of(), Map.of(), List.of(), List.of(), career, career, null);
        assertSame(career, new SecondElevenWeek().apply(career, week));
    }

    @Test
    void theFirstTeamIsLeftOut() {
        Career career = Worlds.founded();
        Fixture fixture = SecondElevens.fixtures(career).getFirst();
        int club = Sides.home(fixture);
        MarketBook book = MarketBook.open(career.market(), career.sport().squads(), fixture.week());
        Clubs clubs = new Clubs(Worlds.CLUBS, career);
        List<LeaguePlayer> roster = book.eligible(club, Sides.away(fixture));
        Set<Integer> firstTeam = new HashSet<>();
        roster.stream().limit(11).forEach(p -> firstTeam.add(p.id()));

        FixtureSide side = SecondElevenWeek.side(career, clubs, book, fixture, club, Map.of(club, firstTeam));

        assertNotNull(side);
        assertTrue(side.xi().stream().noneMatch(p -> firstTeam.contains(p.id())));
        assertTrue(side.name().endsWith(" 2nd XI"), side.name());
    }

    @Test
    void aClubThatCantRaiseElevenDoesntPlay() {
        Career career = Worlds.founded();
        Fixture fixture = SecondElevens.fixtures(career).getFirst();
        int club = Sides.home(fixture);
        MarketBook book = MarketBook.open(career.market(), career.sport().squads(), fixture.week());
        Set<Integer> everyone = new HashSet<>();
        book.eligible(club, Sides.away(fixture)).forEach(p -> everyone.add(p.id()));
        career.squads().academy().of(club).stream().limit(3).forEach(p -> everyone.add(p.id()));

        assertNull(SecondElevenWeek.side(career, new Clubs(Worlds.CLUBS, career), book, fixture, club,
                Map.of(club, everyone)));
    }

    @Test
    void aSideWithNobodyToKeepPlaysItsBestEleven() {
        Career career = Worlds.founded();
        List<Candidate> pool = career.market().players().stream()
                .filter(p -> !Cricketer.player(p).wicketkeeper())
                .limit(30)
                .map(p -> new Candidate(p, new PlayerCondition(0, 0, 0, 0, 0), true))
                .toList();

        Selection selection = SecondElevenWeek.withoutKeeper(pool);

        assertEquals(11, selection.xi().size());
        assertNull(selection.specialistId());
        assertTrue(pool.stream().filter(c -> selection.xi().contains(c.player().id()))
                .filter(c -> c.player().overseas()).count() <= 2);
    }

    @Test
    void sidesWithNobodyToKeepPlayAMatchOut() {
        Career career = Worlds.founded();
        Fixture fixture = SecondElevens.fixtures(career).getFirst();
        List<LeaguePlayer> fielders = career.market().players().stream()
                .filter(p -> !Cricketer.player(p).wicketkeeper()).limit(60).toList();
        FixtureSide home = keeperless(fielders.subList(0, 30), Sides.home(fixture), "Home");
        FixtureSide away = keeperless(fielders.subList(30, 60), Sides.away(fixture), "Away");

        PlayedFixture played = new FixtureSimulator(new RainForecast()).play(FixtureSetup.of(fixture, home, away,
                PitchType.BALANCED, FixtureSimulator.seedFor(career.seed(), fixture.id())));

        assertEquals(22, played.result().performances().size());
    }

    private static FixtureSide keeperless(List<LeaguePlayer> players, int club, String name) {
        Selection selection = SecondElevenWeek.withoutKeeper(players.stream()
                .map(p -> new Candidate(p, new PlayerCondition(0, 0, 0, 0, 0), true)).toList());
        return new FixtureSide(club, name, selection.xi().stream()
                .map(id -> players.stream().filter(p -> p.id() == id).findFirst().orElseThrow()).toList(), null);
    }
}
