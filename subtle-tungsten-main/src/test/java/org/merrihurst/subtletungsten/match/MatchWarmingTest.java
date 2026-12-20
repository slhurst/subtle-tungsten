package org.merrihurst.subtletungsten.match;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.Position;
import org.merrihurst.subtletungsten.engine.InningsCalculator;
import org.merrihurst.subtletungsten.engine.OverCalculator;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Playing an over has the chart of the chances warmed (docs/win-probability.md), once the innings' lock is released,
 * and only asking where the match stands doesn't.
 */
class MatchWarmingTest extends MatchFixture {

    /** The overs each warmed match had, and whether its innings' lock was held when it was warmed. */
    private final List<Integer> warmed = new ArrayList<>();
    private final List<Boolean> lockedWhenWarmed = new ArrayList<>();

    private final WinChances chances = new WinChances(1) {
        @Override
        public CompletableFuture<Void> warm(Match match) {
            Innings latest = match.getLatestInnings();
            warmed.add(latest.getOvers().size());
            lockedWhenWarmed.add(Thread.holdsLock(latest));
            return CompletableFuture.completedFuture(null);
        }
    };

    private final MatchService warming = new MatchService(matchRepository,
            new InningsCalculator(new OverCalculator(d -> ballCalculator.calculateBall(d))), new RulebookCaptain(),
            unsaved(), Occasions.NONE, chances);

    /** A T20 the user's side is batting in. */
    private long batting() {
        long id = newMatch(MatchType.TWENTY_OVER);
        setup.startInnings(client, id, you.id(), them.id());
        return id;
    }

    @Test
    void anOverPlayedWarmsTheChartOutsideTheLock() {
        long id = batting();

        warming.handle(client, id, at(id), new MatchCommand.NextOver());
        warming.handle(client, id, at(id), new MatchCommand.NextOver());

        assertEquals(List.of(1, 2), warmed);
        assertEquals(List.of(false, false), lockedWhenWarmed);
    }

    @Test
    void askingWhereTheMatchStandsWarmsNothing() {
        long id = batting();

        warming.handle(client, id, null, new MatchCommand.State());
        warming.handle(client, id, new Position(1, 99), new MatchCommand.NextOver());

        assertEquals(List.of(), warmed);
    }
}
