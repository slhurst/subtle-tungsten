package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.Properties;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchResult;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * What must be true of the scorebook whatever is bowled: checked after every over, and every stop, of many
 * {@linkplain RandomMatch random matches}.
 */
class ScorebookPropertiesTest {

    private static final int MATCHES = 150;
    /** Enough to finish any limited-overs match and play most of the way through a multi-day one. */
    private static final int STEPS = 600;

    @Test
    void theScorebookAddsUpAfterEveryStep() {
        Properties.forAll(MATCHES, seed -> {
            RandomMatch game = new RandomMatch(seed);
            for (int step = 0; step < STEPS && game.step(); step++) {
                Match match = game.match();
                Innings latest = match.getLatestInnings();
                checkOvers(latest);
                checkWhoIsAtTheCrease(latest);
                checkScorecard(latest);
                checkMatch(match);
            }
        });
    }

    /**
     * @return every ball of the innings, over by over, the one in progress last
     */
    private static List<List<BallResult>> overs(Innings innings) {
        List<List<BallResult>> overs = new ArrayList<>();
        innings.getOvers().forEach(over -> overs.add(over.ballResults()));
        if (innings.getPartOver() != null) {
            overs.add(innings.getPartOver().balls());
        }
        return overs;
    }

    private static void checkOvers(Innings innings) {
        List<List<BallResult>> overs = overs(innings);
        List<BallResult> balls = overs.stream().flatMap(List::stream).toList();
        int ballsPerOver = innings.getMatchType().ballsPerOver();
        int opening = innings.getOpeningPenalties();
        assertEquals(opening + balls.stream().mapToInt(BallResult::runs).sum(), innings.getRuns(), "runs");
        assertEquals(balls.stream().filter(BallResult::wicket).count(), innings.getWickets(), "wickets");
        // What the innings keeps of its finished overs is what the engine reads in place of adding them up again
        assertEquals(opening + innings.getOvers().stream().flatMap(over -> over.ballResults().stream())
                .mapToInt(BallResult::runs).sum(), innings.getRunsInFinishedOvers(), "runs in finished overs");
        assertTrue(innings.getWickets() <= 10, () -> innings.getWickets() + " wickets");
        assertEquals(balls.size(), innings.ballsBowled(innings.getPartOver()));
        assertTrue(innings.getOvers().size() <= innings.getMaxOvers(), "too many overs");
        for (int i = 0; i < overs.size(); i++) {
            int legal = Over.legalBalls(overs.get(i));
            assertTrue(legal <= ballsPerOver, () -> legal + " legal balls in an over");
            // Only the over that ends an innings can be short
            boolean last = i == overs.size() - 1
                    && (innings.getStatus() == InningsStatus.COMPLETE || innings.getPartOver() != null);
            if (!last) {
                assertEquals(ballsPerOver, legal, "legal balls in over " + i);
            }
        }
        for (int i = 1; i < innings.getOvers().size(); i++) {
            assertNotEquals(innings.getOvers().get(i - 1).bowler(), innings.getOvers().get(i).bowler(),
                    "bowled two overs running");
        }
        Integer target = innings.getRunsToWin();
        // Penalty runs alone can pass a tiny target, and then the first ball ends it
        if (target != null && innings.getRuns() >= target && !balls.isEmpty()) {
            assertEquals(InningsStatus.COMPLETE, innings.getStatus(), "the chase has been won");
        }
    }

    /**
     * Follows the batters from ball to ball: who is on strike is settled by the runs run and who was out, nobody out
     * comes back, and nobody is at both ends.
     */
    private static void checkWhoIsAtTheCrease(Innings innings) {
        Set<Player> gone = new HashSet<>();
        List<List<BallResult>> overs = overs(innings);
        Player striker = null;
        Player nonStriker = null;
        for (int i = 0; i < overs.size(); i++) {
            for (BallResult ball : overs.get(i)) {
                // An empty end, and both before the first ball, takes whoever is there next
                if (striker != null) {
                    assertEquals(striker, ball.batter(), "on strike");
                }
                if (nonStriker != null) {
                    assertEquals(nonStriker, ball.nonStriker(), "at the non-striker's end");
                }
                striker = ball.batter();
                nonStriker = ball.nonStriker();
                assertNotEquals(striker, nonStriker, "at both ends");
                assertFalse(gone.contains(striker), striker.name() + " is out, but batting again");
                assertFalse(gone.contains(nonStriker), nonStriker.name() + " is out, but batting again");
                Player leaves = ball.wicket() ? ball.dismissed() : null;
                if (ball.runsRun() % 2 != 0) {
                    Player crossed = striker;
                    striker = nonStriker;
                    nonStriker = crossed;
                }
                if (ball.retired() != null) {
                    leaves = ball.batter();
                }
                if (leaves != null) {
                    if (ball.retired() == null || !ball.retired().injury().resumes()) {
                        gone.add(leaves);
                    }
                    if (leaves.equals(striker)) {
                        striker = null;
                    } else {
                        nonStriker = null;
                    }
                }
            }
            if (i < innings.getOvers().size()) {
                Over over = innings.getOvers().get(i);
                Player next = over.nextOverStriker();
                Player other = over.nextOverNonStriker();
                if (next != null && other != null) {
                    // The batters change ends, so an end left empty by the over's last ball changes too
                    if (nonStriker != null) {
                        assertEquals(nonStriker, next, "on strike for the next over");
                    }
                    if (striker != null) {
                        assertEquals(striker, other, "at the other end for the next over");
                    }
                }
                striker = next;
                nonStriker = other;
            }
        }
    }

    private static void checkScorecard(Innings innings) {
        List<BallResult> balls = overs(innings).stream().flatMap(List::stream).toList();
        Scorecard card = Scorecard.of(innings);
        assertEquals(innings.getRuns(), card.batters().stream().mapToInt(Scorecard.Batter::runs).sum()
                + card.extras().total(), "the batting card adds up");
        assertEquals(balls.stream().filter(BallResult::faced).count(),
                card.batters().stream().mapToInt(Scorecard.Batter::balls).sum(), "balls faced");
        int unchargedToBowlers = balls.stream()
                .filter(b -> b.extra() == Extra.BYE || b.extra() == Extra.LEG_BYE)
                .mapToInt(BallResult::runs).sum();
        int penalties = innings.getOpeningPenalties() + balls.stream().mapToInt(BallResult::penaltyRuns).sum();
        assertEquals(innings.getRuns() - unchargedToBowlers - penalties,
                card.bowlers().stream().mapToInt(Scorecard.Bowler::runs).sum(), "the bowling figures add up");
        assertEquals(balls.stream().filter(b -> b.wicket() && b.wicketType().bowlerCredit).count(),
                card.bowlers().stream().mapToInt(Scorecard.Bowler::wickets).sum(), "bowlers' wickets");
        long dismissed = card.batters().stream()
                .map(Scorecard.Batter::dismissal)
                .filter(how -> !how.isEmpty() && !how.equals("not out") && !how.startsWith("retired hurt"))
                .count();
        assertEquals(innings.getWickets(), dismissed, () -> "dismissals on the card: " + card.batters());
        Set<String> names = new HashSet<>();
        card.batters().forEach(batter -> assertTrue(names.add(batter.name()), batter.name() + " listed twice"));
        card.didNotBat().forEach(name -> assertTrue(names.add(name), name + " batted and didn't"));
    }

    private static void checkMatch(Match match) {
        for (int i = 0; i < match.inningses().size(); i++) {
            Innings innings = match.inningses().get(i);
            // Every penalty run given to the side in the field opens its first innings, and no other
            int given = i != 1 ? 0 : overs(match.inningses().getFirst()).stream().flatMap(List::stream)
                    .filter(b -> b.rareCall() != null).mapToInt(b -> b.rareCall().toFieldingSide()).sum();
            assertEquals(given, innings.getOpeningPenalties(), "penalty runs opening innings " + i);
            assertEquals(innings.isForfeited(), Scorecard.of(innings).forfeited());
        }
        int runs = match.inningses().stream().mapToInt(Innings::getRuns).sum();
        assertEquals(runs, match.runsFor(match.playerTeam()) + match.runsFor(match.opposingTeam()));
        assertTrue(match.inningses().size() <= 2 * match.type().getMaxInningsesPerTeam());
        MatchResult result = match.result();
        assertEquals(match.isComplete(), result != null);
        // None of these may fail, whatever state the match is in
        match.situation();
        match.requiredRunRate();
        match.parScore();
        match.currentBreak();
        match.nextBreakSummary();
        if (result == null || result.winner() == null) {
            return;
        }
        assertNotEquals(result.winner(), result.loser());
        assertEquals(match.runsFor(result.winner()), result.winnerRuns());
        assertEquals(match.runsFor(result.loser()), result.loserRuns());
        String margin = result.margin();
        int by = Integer.parseInt(margin.replaceAll("^by (an innings and )?(\\d+).*", "$2"));
        assertTrue(by > 0, margin);
        if (margin.endsWith("runs") || margin.endsWith("run")) {
            assertEquals(result.winnerRuns() - result.loserRuns(), by, margin);
        }
    }
}
