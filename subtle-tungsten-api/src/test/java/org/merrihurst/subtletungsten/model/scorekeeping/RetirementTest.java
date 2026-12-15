package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Reserves;
import org.merrihurst.subtletungsten.model.RetiredHurt;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RetirementTest {

    private final Team batting = Teams.numbered("Bat", 1, "Bat", (i, b) -> b.keeper(i == 2));
    private final Team bowling = Teams.numbered("Bowl", 2, "Bowl");
    private final Player opener = batting.players().get(0);
    private final Player partner = batting.players().get(1);
    private final Player third = batting.players().get(2);
    private final Player bowler = bowling.players().getLast();
    private final Player reserve = Players.player("Reserve");
    private final Player another = Players.player("Another");

    private static BallResult dot(Player batter, Player nonStriker) {
        return new BallResult(0, false, batter, null).withNonStriker(nonStriker);
    }

    private Innings innings() {
        Innings innings = new Innings(bowling, batting, _ -> false, MatchType.TEST);
        innings.setMaxOvers(90);
        return innings;
    }

    /**
     * @return an over whose first ball sends the opener off hurt, after which the third batter and the partner see it
     * out
     */
    private Over retiringOver(RetiredHurt retired) {
        List<BallResult> balls = new ArrayList<>();
        balls.add(dot(opener, partner).withRetired(retired));
        for (int i = 0; i < 5; i++) {
            balls.add(dot(third, partner));
        }
        return new Over(bowler, ImmutableList.copyOf(balls), partner, third);
    }

    private Over maiden() {
        return new Over(bowler, ImmutableList.of(dot(partner, third), dot(partner, third), dot(partner, third),
                dot(partner, third), dot(partner, third), dot(partner, third)), third, partner);
    }

    @Test
    void aBatterOutOrAppealedAgainstCannotAlsoRetire() {
        RetiredHurt knock = new RetiredHurt(RetiredHurt.Injury.KNOCK);
        assertThrows(IllegalArgumentException.class,
                () -> new BallResult(0, true, opener, WicketType.BOWLED).withRetired(knock));
        BallResult appealed = dot(opener, partner).withAppeal(Appeal.pending(WicketType.LBW, null, false, false, 3));
        assertThrows(IllegalArgumentException.class, () -> appealed.withRetired(knock));
        assertNull(dot(opener, partner).withRetired(knock).withAppeal(
                Appeal.pending(WicketType.LBW, null, false, false, 3)).retired());
    }

    @Test
    void onlyAConcussedBatterIsReplaced() {
        assertTrue(RetiredHurt.Injury.KNOCK.resumes());
        assertFalse(RetiredHurt.Injury.SERIOUS.resumes());
        assertFalse(new RetiredHurt(RetiredHurt.Injury.KNOCK).awaitingReplacement());
        RetiredHurt concussed = new RetiredHurt(RetiredHurt.Injury.CONCUSSION);
        assertTrue(concussed.awaitingReplacement());
        assertFalse(concussed.withReplacement(reserve).awaitingReplacement());
        assertThrows(IllegalStateException.class,
                () -> new RetiredHurt(RetiredHurt.Injury.SERIOUS).withReplacement(reserve));
        assertThrows(IllegalArgumentException.class, () -> new RetiredHurt(RetiredHurt.Injury.KNOCK, reserve));
    }

    @Test
    void aKnockedBatterComesBackOnceRecovered() {
        Innings innings = innings();
        innings.addOver(retiringOver(new RetiredHurt(RetiredHurt.Injury.KNOCK)));

        assertFalse(innings.yetToBat().contains(opener));
        assertEquals("retired hurt", dismissalOf(innings, opener));
        assertEquals(Set.of(), innings.getHurt());
        for (int over = 0; over < 4; over++) {
            innings.addOver(maiden());
        }
        assertFalse(innings.yetToBat().contains(opener), "29 balls aren't long enough to recover");

        innings.addOver(maiden());

        // Back where they batted, ahead of those yet to come in
        assertEquals(opener, innings.yetToBat().getFirst());
        assertEquals(0, innings.getWickets());
    }

    @Test
    void aBatterWhoHasResumedIsNotOutAgain() {
        Innings innings = innings();
        innings.addOver(retiringOver(new RetiredHurt(RetiredHurt.Injury.KNOCK)));
        for (int over = 0; over < 5; over++) {
            innings.addOver(maiden());
        }
        innings.addOver(new Over(bowler, ImmutableList.of(dot(partner, opener), dot(partner, opener),
                dot(partner, opener), dot(partner, opener), dot(partner, opener), dot(partner, opener)),
                opener, partner));

        assertEquals("not out", dismissalOf(innings, opener));
        assertFalse(innings.yetToBat().contains(opener));
    }

    @Test
    void aKnockedBatterRecoversDuringTheOverBeingBowled() {
        Innings innings = innings();
        innings.addOver(retiringOver(new RetiredHurt(RetiredHurt.Injury.KNOCK)));
        for (int over = 0; over < 4; over++) {
            innings.addOver(maiden());
        }
        PartOver oneMore = new PartOver(bowler, ImmutableList.of(dot(partner, third)), partner, third);

        assertEquals(opener, innings.yetToBat(oneMore).getFirst());
    }

    @Test
    void aSeriouslyHurtBatterIsHurtForTheMatch() {
        Innings innings = innings();
        innings.addOver(retiringOver(new RetiredHurt(RetiredHurt.Injury.SERIOUS)));
        for (int over = 0; over < 6; over++) {
            innings.addOver(maiden());
        }

        assertFalse(innings.yetToBat().contains(opener));
        assertEquals(Set.of(opener), innings.getHurt());
        assertEquals(Set.of(), innings.getReplaced());
    }

    @Test
    void aConcussionReplacementTakesTheConcussedBattersPlace() {
        Innings innings = innings();
        innings.addOver(retiringOver(new RetiredHurt(RetiredHurt.Injury.CONCUSSION, reserve)));

        assertEquals(reserve, innings.getBattingTeam().players().getFirst());
        assertEquals(11, innings.getBattingTeam().players().size());
        assertEquals(reserve, innings.yetToBat().getFirst());
        assertEquals(Set.of(opener), innings.getHurt());
        assertEquals(Set.of(opener), innings.getReplaced());
        assertEquals("retired hurt (concussed; replaced by Reserve)", dismissalOf(innings, opener));
        assertEquals(List.of(another), innings.bench(List.of(reserve, another), PartOver.start(bowler, partner,
                third)));
    }

    @Test
    void aConcussedBatterWaitsInThePartOverToBeReplaced() {
        Innings innings = innings();
        PartOver stopped = new PartOver(bowler, ImmutableList.of(
                dot(opener, partner).withRetired(new RetiredHurt(RetiredHurt.Injury.CONCUSSION))), null, partner);
        innings.setPartOver(stopped);

        assertEquals(opener, stopped.awaitingReplacement());
        assertTrue(stopped.needsBatter());
        assertEquals(Set.of(opener), innings.getHurt());
        assertEquals(Set.of(), innings.getReplaced());
        assertEquals("retired hurt (concussed)", dismissalOf(innings, opener));
        assertEquals(List.of(reserve), innings.bench(List.of(reserve), stopped));

        PartOver replaced = stopped.withReplacement(reserve);
        innings.setPartOver(replaced);

        assertNull(replaced.awaitingReplacement());
        assertThrows(IllegalStateException.class, () -> replaced.withReplacement(another));
        assertEquals(reserve, innings.getBattingTeam().players().getFirst());
        assertEquals(Set.of(opener), innings.getReplaced());
        assertEquals(reserve, innings.yetToBat(replaced).getFirst());
        assertEquals(List.of(), innings.bench(List.of(reserve), replaced));
        assertThrows(IllegalStateException.class, () -> PartOver.start(bowler, opener, partner)
                .withReplacement(reserve));
        assertNull(PartOver.start(bowler, opener, partner).awaitingReplacement());
    }

    @Test
    void aReplacedKeeperTakesTheGlovesOff() {
        Player keeper = batting.wicketkeeper();
        Team replaced = batting.withReplacement(keeper, reserve);

        assertEquals(reserve, replaced.players().get(batting.players().indexOf(keeper)));
        assertNotEquals(keeper, replaced.wicketkeeper());
        assertEquals(keeper, batting.withReplacement(opener, reserve).wicketkeeper());
        assertThrows(IllegalArgumentException.class, () -> batting.withReplacement(reserve, another));
        assertThrows(IllegalArgumentException.class, () -> batting.withReplacement(opener, partner));
    }

    @Test
    void anInningsEndedByARetirementIsAllOut() {
        Innings innings = innings();
        innings.addOver(new Over(bowler, ImmutableList.of(dot(opener, partner).withRetired(
                new RetiredHurt(RetiredHurt.Injury.SERIOUS))), null, partner));

        assertEquals(InningsStatus.COMPLETE, innings.getStatus());
        assertTrue(innings.isAllOut());
        assertEquals(0, innings.getWickets());
    }

    @Test
    void aMatchKnowsItsSidesAsTheyStandAndWhoIsLeftToComeOn() {
        Innings first = innings();
        first.addOver(retiringOver(new RetiredHurt(RetiredHurt.Injury.CONCUSSION, reserve)));
        Match match = new Match(1, ImmutableList.of(first), batting, bowling, MatchType.TEST,
                new Toss(Toss.Coin.HEADS, bowling, bowling))
                .withReserves(new Reserves(Map.of(batting.id(), List.of(reserve, another))));

        assertEquals(reserve, match.asItStands(batting).players().getFirst());
        assertEquals(bowling.players(), match.asItStands(bowling).players());
        assertEquals(List.of(another), match.reservesLeft(batting));
        assertEquals(List.of(), match.reservesLeft(bowling));
        assertEquals(List.of(another), match.reservesLeft().of(batting));
        assertEquals(Set.of(opener), match.injured());
        Innings second = new Innings(match.asItStands(batting), bowling, _ -> false, MatchType.TEST);
        assertEquals(reserve, match.withInnings(second).asItStands(batting).players().getFirst());
        Match unstarted = new Match(2, ImmutableList.of(), batting, bowling, MatchType.TEST);
        assertSame(batting, unstarted.asItStands(batting));
        assertSame(Reserves.NONE, unstarted.reservesLeft());
    }

    @Test
    void reservesAreKeptBySide() {
        Reserves reserves = new Reserves(Map.of(batting.id(), List.of(reserve)));

        assertEquals(List.of(reserve), reserves.of(batting));
        assertEquals(List.of(), reserves.of(bowling));
        assertEquals(List.of(), Reserves.NONE.of(batting));
    }

    @Test
    void anInjuredBowlerIsShownOnTheScorecard() {
        Innings innings = innings();
        innings.addOver(maiden());
        innings.injure(bowler);

        Scorecard.Bowler card = Scorecard.of(innings).bowlers().getFirst();

        assertTrue(card.injured());
        assertFalse(new Scorecard.Bowler("A", "1", 0, 0, 0).injured());
    }

    private static String dismissalOf(Innings innings, Player batter) {
        return Scorecard.of(innings).batters().stream().filter(b -> b.name().equals(batter.name())).findFirst()
                .orElseThrow().dismissal();
    }
}
