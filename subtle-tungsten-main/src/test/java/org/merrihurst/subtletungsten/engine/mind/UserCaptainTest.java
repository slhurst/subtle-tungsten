package org.merrihurst.subtletungsten.engine.mind;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.BasedOnPreviousSpellBowlerChooser;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.NewBallRule;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.merrihurst.subtletungsten.model.players.BattingAggression.ATTACK;
import static org.merrihurst.subtletungsten.model.players.BattingAggression.DEFEND;
import static org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures.innings;

class UserCaptainTest {

    private final Team batting = team("Bat", 1);
    private final Team bowling = team("Bowl", 2);

    private static Team team(String name, long id) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(40 + i), i == 1));
        }
        return new Team(players.build(), name, id);
    }

    private static Appeal appeal(int doubt) {
        return Appeal.pending(WicketType.LBW, null, true, false, doubt);
    }

    @Test
    void asksTheUserWhoGoesInNext() {
        Innings innings = innings(batting, bowling, MatchType.TEST).overs(20).wickets(2).inProgress().build();
        PartOver stopped = new PartOver(bowling.players().get(5),
                ImmutableList.of(new BallResult(0, true, innings.nextStriker(), WicketType.BOWLED)), null,
                innings.nextNonStriker());

        assertEquals(Decision.askUser(), new UserCaptain().nextBatter(innings, stopped, Workload.NONE));
    }

    @Test
    void asksTheUserWhetherToReviewWhileTheyHaveReviewsLeft() {
        UserCaptain captain = new UserCaptain();

        assertEquals(Decision.askUser(), captain.review(appeal(0), 1, false));
        assertEquals(Decision.askUser(), captain.review(appeal(100), 2, true));
    }

    @Test
    void neverReviewsWithNoReviewsLeft() {
        UserCaptain captain = new UserCaptain();

        assertEquals(Decision.made(false), captain.review(appeal(100), 0, true));
        assertEquals(Decision.made(false), captain.review(appeal(100), -1, false));
    }

    @Test
    void neverDeclaresForTheUser() {
        Match match = new Match(1, ImmutableList.of(), batting, bowling, MatchType.TEST);
        ImmutableList<Over> big = innings(bowling, batting, MatchType.TEST).overs(130).runs(650).inProgress().build()
                .getOvers();
        UserCaptain captain = new UserCaptain();

        assertFalse(captain.declare(match, bowling).apply(big));
        assertFalse(captain.declare(MatchType.TEST).apply(big));
    }

    @Test
    void leavesTheUsersInstructionsToTheirBatters() {
        Innings innings = innings(batting, bowling, MatchType.FIFTY_OVER).overs(45).inProgress().build();
        batting.players().forEach(batter -> innings.setAggression(batter, DEFEND));
        UserCaptain captain = new UserCaptain(new RulebookCaptain(new BasedOnPreviousSpellBowlerChooser(), _ -> ATTACK));

        captain.instructBatters(innings);

        batting.players().forEach(batter -> assertEquals(DEFEND, innings.getAggression(batter), batter.name()));
    }

    @Test
    void suggestsTheBowlerItsAdviserWould() {
        Innings innings = innings(batting, bowling, MatchType.FIFTY_OVER).overs(10).inProgress().build();

        assertEquals(new RulebookCaptain().chooseBowler(innings, MatchStage.NO_MATCH),
                new UserCaptain().chooseBowler(innings, MatchStage.NO_MATCH));
    }

    @Test
    void advisesOnTheTossAsItsAdviserWould() {
        RulebookCaptain adviser = new RulebookCaptain();
        UserCaptain captain = new UserCaptain(adviser);

        for (MatchType type : MatchType.values()) {
            Match match = new Match(1, ImmutableList.of(), batting, bowling, type);
            assertEquals(adviser.batFirst(match), captain.batFirst(match), type.name());
        }
    }

    @Test
    void takesTheNewBallByTheSameRuleAsTheComputer() {
        Innings innings = innings(bowling, batting, MatchType.TEST).overs(85).inProgress().build();

        assertEquals(NewBallRule.ballFor(innings), new UserCaptain().takeNewBall(innings));
    }

    @Test
    void needsAnAdviser() {
        assertThrows(NullPointerException.class, () -> new UserCaptain(null));
    }
}
