package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.Clubs;
import org.merrihurst.career.event.PlayedFixture;
import org.merrihurst.career.model.Classification;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.versus.Outcome;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * A match given up before it begins, because a club has fewer than {@link Team#FEWEST} players who are fit and free. The
 * other side has won it, and if both are short nobody has, as if it had been washed out. Nobody plays, so nobody is
 * tired or hurt by it. What it costs in the table is {@link WeeklyConcededMatches}'s.
 *
 * @param clubs the ids of the clubs that concede, the home side first
 */
public record ConcededMatch(Fixture fixture, List<Integer> clubs) {

    public ConcededMatch {
        clubs = List.copyOf(clubs);
    }

    /**
     * @return the concession, if either side picked is too small to play
     */
    static Optional<ConcededMatch> of(Fixture fixture, Matchmaking.Picked home, Matchmaking.Picked away) {
        List<Integer> unable = Stream.concat(
                tooFew(home) ? Stream.of(Sides.home(fixture)) : Stream.empty(),
                tooFew(away) ? Stream.of(Sides.away(fixture)) : Stream.empty()).toList();
        return unable.isEmpty() ? Optional.empty() : Optional.of(new ConcededMatch(fixture, unable));
    }

    private static boolean tooFew(Matchmaking.Picked side) {
        return side.selection().xi().size() < Team.FEWEST;
    }

    public PlayedFixture result(Clubs names) {
        int home = Sides.home(fixture);
        int away = Sides.away(fixture);
        String conceded = names.club(clubs.getFirst()).name();
        // A cup tie has to send somebody through, so when neither side can play the visitors, who'd have had to travel,
        // are the ones who go out
        boolean both = clubs.size() == 2;
        Outcome outcome = both ? fixture.isCup() ? Outcome.HOME_WIN : Outcome.ABANDONED
                : clubs.getFirst() == home ? Outcome.AWAY_WIN : Outcome.HOME_WIN;
        String summary = both ? "Neither side could raise " + Team.FEWEST + " players"
                + (fixture.isCup() ? ", so " + names.club(home).name() + " go through as hosts" : "")
                : conceded + " conceded the match, unable to raise " + Team.FEWEST + " players";
        Classification classification = outcome.between(home, away);
        return new PlayedFixture(new FixtureResult(fixture.id(), classification, List.of(), summary, 0,
                new ScoreSummary(SideScore.NONE, SideScore.NONE, List.of(), 0, 0, clubs)), Set.of());
    }
}
