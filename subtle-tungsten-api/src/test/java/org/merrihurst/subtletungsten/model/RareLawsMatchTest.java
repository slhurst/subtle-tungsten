package org.merrihurst.subtletungsten.model;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import static org.junit.jupiter.api.Assertions.*;

/**
 * What penalty runs and forfeited innings do to a match.
 */
class RareLawsMatchTest {

    private final Team you = Teams.numbered("You", 1, "You");
    private final Team them = Teams.numbered("Them", 2, "Them");

    private Match match(MatchType type, Innings... inningses) {
        return new Match(1, ImmutableList.copyOf(inningses), you, them, type);
    }

    private static Innings innings(Team batting, Team bowling, int runs) {
        return InningsFixtures.innings(batting, bowling, MatchType.TEST).runs(runs).wickets(10).overs(100).build();
    }

    private Innings forfeited(Team batting, Match before) {
        Innings innings = new Innings(batting.equals(you) ? them : you, batting, _ -> false, before.type())
                .comingAfter(before);
        innings.forfeit();
        return innings;
    }

    private Innings bowled(Team batting, Team bowling, MatchType type, RareCall... calls) {
        Innings innings = new Innings(bowling, batting, _ -> false, type);
        ImmutableList.Builder<BallResult> balls = ImmutableList.builder();
        for (int i = 0; i < 6; i++) {
            BallResult ball = new BallResult(0, false, batting.players().getFirst(), null);
            balls.add(i < calls.length ? ball.withRareCall(calls[i]) : ball);
        }
        innings.addOver(new Over(bowling.players().getLast(), balls.build(), batting.players().get(1),
                batting.players().getFirst()));
        return innings;
    }

    @Test
    void penaltyRunsAreInTheExtrasAndNobodysFigures() {
        Innings innings = bowled(you, them, MatchType.TEST, RareCall.HELMET_STRUCK);
        Scorecard card = Scorecard.of(innings);
        assertEquals(5, innings.getRuns());
        assertEquals("p 5", card.extras().detail());
        assertEquals(5, card.extras().total());
        assertEquals(0, card.bowlers().getFirst().runs());
        assertEquals(1, card.bowlers().getFirst().maidens(), "it's still a maiden");
    }

    @Test
    void theFieldingSidesPenaltyRunsOpenItsInnings() {
        Innings first = bowled(you, them, MatchType.TEST, RareCall.BATTER_ON_PITCH, RareCall.BATTER_ON_PITCH);
        first.declare();
        Match match = match(MatchType.TEST, first);
        Innings reply = new Innings(you, them, _ -> false, MatchType.TEST).comingAfter(match);

        assertEquals(0, first.getRuns());
        assertEquals(10, reply.getRuns());
        assertEquals(10, reply.getRunsInFinishedOvers());
        assertEquals(10, Scorecard.of(reply).extras().total());
        assertEquals(0, match.penaltiesOwedTo(you));
        assertFalse(reply.areFieldersYetToBat());
        Match both = match.withInnings(reply);
        assertEquals(0, both.penaltiesOwedTo(them), "they've had them");
    }

    @Test
    void aForfeitedInningsIsOverWithNothingBowled() {
        Match match = match(MatchType.TEST, innings(you, them, 300));
        Innings forfeited = forfeited(them, match);
        assertEquals(InningsStatus.COMPLETE, forfeited.getStatus());
        assertTrue(forfeited.isDeclared());
        assertTrue(Scorecard.of(forfeited).forfeited());
        assertFalse(Scorecard.of(match.getLatestInnings()).forfeited());
        assertThrows(IllegalStateException.class, () -> bowled(you, them, MatchType.TEST).forfeit());
    }

    @Test
    void aForfeitedInningsTakesNoTime() {
        Match before = match(MatchType.TEST, innings(you, them, 300), innings(them, you, 200));
        Match after = before.withInnings(forfeited(you, before));
        assertEquals(before.maxOversForNextInnings(), after.maxOversForNextInnings());
        assertTrue(after.isFinalInningsNext());
        assertEquals(them, after.nextBattingTeam());
        assertNull(after.result());
    }

    @Test
    void onlyAnInningsThatSetsUpAResultCanBeForfeited() {
        assertFalse(match(MatchType.TEST).canForfeit(you), "nothing to set up");
        Innings first = innings(them, you, 300);
        assertTrue(match(MatchType.TEST, first).canForfeit(you));
        assertFalse(match(MatchType.TEST, first).canForfeit(them), "not their turn");
        assertFalse(match(MatchType.TEST, innings(you, them, 200), innings(them, you, 250)).canForfeit(you),
                "it would concede the match");
        assertTrue(match(MatchType.TEST, innings(you, them, 300), innings(them, you, 250)).canForfeit(you));
        assertFalse(match(MatchType.TEST, innings(you, them, 300), innings(them, you, 250), innings(you, them, 100))
                .canForfeit(them), "it would concede the match");
        assertFalse(match(MatchType.TEST, bowled(them, you, MatchType.TEST)).canForfeit(you), "still being played");
    }

    @Test
    void aSideThatCanEnforceTheFollowOnHasNoCallToForfeit() {
        Match yours = match(MatchType.TEST, innings(you, them, 400), innings(them, you, 200));
        Match theirs = match(MatchType.TEST, innings(them, you, 400), innings(you, them, 200));
        for (Match match : new Match[]{yours, theirs}) {
            assertFalse(match.canForfeit(you));
            assertFalse(match.canForfeit(them));
        }
    }

    @Test
    void aSideThatForfeitsItsFirstInningsMayHaveToFollowOn() {
        Match match = match(MatchType.TEST, innings(them, you, 300));
        Match after = match.withInnings(forfeited(you, match));
        assertTrue(after.isFollowOnAvailable());
        assertFalse(after.canForfeit(you), "they trail");
    }

    @Test
    void aChaseNeedsFewerByTheRunsItOpensWith() {
        Innings first = new Innings(them, you, _ -> false, MatchType.TWENTY_OVER);
        first.setMaxOvers(1);
        BallResult six = new BallResult(6, false, you.players().getFirst(), null);
        BallResult dot = new BallResult(0, false, you.players().getFirst(), null);
        first.addOver(new Over(them.players().getLast(), ImmutableList.of(six, six, dot, dot, dot,
                dot.withRareCall(RareCall.BATTER_ON_PITCH)), you.players().get(1), you.players().getFirst()));
        Match match = match(MatchType.TWENTY_OVER, first);
        assertEquals(13, match.target());
        assertEquals("Them need 8 runs to win", match.situation(), "between innings");

        Innings chase = new Innings(you, them, _ -> false, MatchType.TWENTY_OVER).comingAfter(match);
        chase.setRunsToWin(match.target());
        assertEquals("Them need 8 runs to win", match.withInnings(chase).situation(), "once it has begun");
    }
}
