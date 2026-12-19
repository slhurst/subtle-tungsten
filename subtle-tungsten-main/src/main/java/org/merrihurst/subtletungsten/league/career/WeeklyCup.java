package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.board.JobMarket;
import org.merrihurst.subtletungsten.league.board.ManagementState;
import org.merrihurst.subtletungsten.league.competition.CompetitionStructure;
import org.merrihurst.subtletungsten.league.competition.CupRoundDraw;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.model.Category;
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
        CompetitionStructure structure = career.sport().structure();
        int round = drawn.round();
        List<FixtureResult> results = career.competition().results().stream()
                .filter(r -> drawn.ties().stream().anyMatch(t -> t.id() == r.fixtureId())).toList();
        List<Integer> through = drawn.winners(results);
        Map<Integer, Integer> reached = new HashMap<>(cup.reached());
        ManagementState management = career.management();
        Set<Integer> winners = new HashSet<>(through);
        for (Fixture tie : drawn.ties()) {
            for (int club : tie.entrants()) {
                reached.merge(club, round, Math::max);
                if (!winners.contains(club) && !clubs.amateur(club)) {
                    management = JobMarket.cupRun(management, club, round, false);
                }
            }
        }
        drawn.byes().forEach(club -> reached.merge(club, round, Math::max));
        int winner = 0;
        if (structure.isFinal(round)) {
            winner = through.getFirst();
            management = JobMarket.cupRun(management, winner, round, true);
            news.add(new NewsItem(career.season(), career.week(), clubs.club(winner).name() + " have won the "
                    + structure.cupName(Category.MEN)));
        }
        OptionalInt user = career.userClub();
        if (user.isPresent() && drawn.ties().stream().anyMatch(t -> t.involves(user.getAsInt()))
                && !winners.contains(user.getAsInt()) && !structure.isFinal(round)) {
            news.add(new NewsItem(career.season(), career.week(), "Your club is out of the cup, beaten in the "
                    + structure.cupRoundLabel(round).toLowerCase()));
        }
        CupState next = new CupState(round + 1, through, null, reached, winner);
        return career.withManagement(management).withCompetition(career.competition().withCup(next));
    }

    /**
     * Draws the round that's played in the week the career has come to, if there is one. The draw is part of arriving
     * at a week, not of playing it, so that the user can see their tie before they decide how to play it.
     */
    Career drawCup(Career career) {
        CupState cup = career.competition().cup();
        CompetitionStructure structure = career.sport().structure();
        if (cup.drawn() != null || cup.over(structure.cupRounds())) {
            return career;
        }
        int round = cup.nextRound();
        if (SeasonCalendar.cupWeek(round) != career.week()) {
            return career;
        }
        List<Integer> amateurs = career.world().amateurClubs().stream().map(c -> c.id()).toList();
        CupRoundDraw draw = structure.drawCup(Category.MEN, round, career.season(), cup.through(), amateurs,
                career.competition().members(career.sport().pyramid()), career.competition().nextFixtureId(),
                Streams.of(career.seed(), Purpose.CUP_DRAW, career.season(), career.week()));
        List<Fixture> fixtures = new ArrayList<>(career.competition().fixtures());
        fixtures.addAll(draw.ties());
        Competition competition = career.competition().withFixtures(fixtures)
                .withNextFixtureId(career.competition().nextFixtureId() + draw.ties().size())
                .withCup(new CupState(cup.nextRound(), cup.through(), draw, cup.reached(), 0));
        return career.withCompetition(competition);
    }
}
