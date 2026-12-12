package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.board.JobMarket;
import org.merrihurst.subtletungsten.league.board.ManagementState;
import org.merrihurst.subtletungsten.league.competition.CupDraw;
import org.merrihurst.subtletungsten.league.competition.CupRound;
import org.merrihurst.subtletungsten.league.competition.CupRoundDraw;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Settles the cup round played in the week, and draws the round of the week the career comes to.
 */
final class WeeklyCup implements WeeklyStep {

    private final CupDraw cupDraw = new CupDraw();

    @Override
    public Career apply(Career career, Week week) {
        Clubs clubs = week.clubs();
        List<Fixture> fixtures = week.fixtures();
        List<NewsItem> news = week.news();
        CupState cup = career.competition().cup();
        CupRoundDraw drawn = cup.drawn();
        if (drawn == null || drawn.ties().stream().noneMatch(t -> fixtures.contains(t))) {
            return career;
        }
        CupRound round = drawn.round();
        List<FixtureResult> results = career.competition().results().stream()
                .filter(r -> drawn.ties().stream().anyMatch(t -> t.id() == r.fixtureId())).toList();
        List<Integer> through = drawn.winners(results);
        Map<Integer, Integer> reached = new HashMap<>(cup.reached());
        ManagementState management = career.management();
        Set<Integer> winners = new HashSet<>(through);
        for (Fixture tie : drawn.ties()) {
            for (int club : List.of(tie.homeClubId(), tie.awayClubId())) {
                reached.merge(club, round.number(), Math::max);
                if (!winners.contains(club) && !clubs.amateur(club)) {
                    management = JobMarket.cupRun(management, club, round.number(), false);
                }
            }
        }
        drawn.byes().forEach(club -> reached.merge(club, round.number(), Math::max));
        int winner = 0;
        if (round == CupRound.FINAL) {
            winner = through.getFirst();
            management = JobMarket.cupRun(management, winner, round.number(), true);
            news.add(new NewsItem(career.season(), career.week(), clubs.club(winner).name() + " have won the Challenge Cup"));
        }
        OptionalInt user = career.userClub();
        if (user.isPresent() && drawn.ties().stream().anyMatch(t -> t.involves(user.getAsInt()))
                && !winners.contains(user.getAsInt()) && round != CupRound.FINAL) {
            news.add(new NewsItem(career.season(), career.week(), "Your club is out of the cup, beaten in the "
                    + round.label().toLowerCase()));
        }
        CupState next = new CupState(round.number() + 1, through, null, reached, winner);
        return career.withManagement(management).withCompetition(career.competition().withCup(next));
    }

    /**
     * Draws the round that's played in the week the career has come to, if there is one. The draw is part of arriving
     * at a week, not of playing it, so that the user can see their tie before they decide how to play it.
     */
    Career drawCup(Career career) {
        CupState cup = career.competition().cup();
        if (cup.drawn() != null || cup.over()) {
            return career;
        }
        CupRound round = CupRound.of(cup.nextRound());
        if (SeasonCalendar.cupWeek(round) != career.week()) {
            return career;
        }
        List<Integer> amateurs = career.world().amateurClubs().stream().map(c -> c.id()).toList();
        List<Integer> entrants = cupDraw.entrants(round, cup.through(), career.competition().members(), amateurs);
        CupRoundDraw draw = cupDraw.draw(round, career.season(), entrants, career.competition().nextFixtureId(),
                Streams.of(career.seed(), Purpose.CUP_DRAW, career.season(), career.week()));
        List<Fixture> fixtures = new ArrayList<>(career.competition().fixtures());
        fixtures.addAll(draw.ties());
        Competition competition = career.competition().withFixtures(fixtures)
                .withNextFixtureId(career.competition().nextFixtureId() + draw.ties().size())
                .withCup(new CupState(cup.nextRound(), cup.through(), draw, cup.reached(), 0));
        return career.withCompetition(competition);
    }
}
