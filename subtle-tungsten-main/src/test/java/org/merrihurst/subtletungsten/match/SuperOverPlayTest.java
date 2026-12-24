package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.model.RareCall;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.moment.MomentThreshold;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.SuperOvers;
import org.merrihurst.subtletungsten.model.TieBreak;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.persistence.MatchMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A tied match's super overs, played through the service as the pages do.
 */
class SuperOverPlayTest extends MatchFixture {

    /**
     * @return a tied T20 in which your side batted second, so bats first in the super over
     */
    private long tied(TieBreak.Rule rule) {
        long id = untossed(MatchType.TWENTY_OVER);
        setup.setTieBreak(client, id, rule);
        setup.toss(client, id, landing);
        matchRepository.update(client, id, match -> match.withInnings(innings(them)).withInnings(innings(you)));
        return id;
    }

    private Innings innings(Team batting) {
        return InningsFixtures.innings(batting, batting.equals(you) ? them : you, MatchType.TWENTY_OVER)
                .runs(120).wickets(5).overs(20).build();
    }

    private List<String> names(int... places) {
        return java.util.Arrays.stream(places).mapToObj(i -> you.players().get(i).name()).toList();
    }

    @Test
    void theUserPlaysOneWithTheBattersTheyNamed() {
        long id = tied(TieBreak.Rule.MUST_BE_SETTLED);
        Match superOver = setup.superOver(client, id);
        assertEquals(superOver.id(), setup.superOver(client, id).id(), "asking twice makes one");
        assertNotEquals(id, superOver.id());

        setup.startSuperOver(client, superOver.id(), names(4, 6, 8));
        Innings first = matchRepository.getMatch(client, superOver.id()).getLatestInnings();
        assertEquals(you, first.getBattingTeam());
        assertEquals(names(4, 6), first.battersAtTheCrease().stream().map(Player::name).sorted().toList());

        // Two wickets end it, the second without anyone asked to come in
        ballCalculator = d -> new BallResult(0, true, d.batter(), WicketType.BOWLED);
        MatchService.Reply reply = service.handle(client, superOver.id(), at(superOver.id()), new MatchCommand.NextOver());
        if (reply instanceof MatchService.Reply.InPlay(InningsView view)) {
            assertEquals(names(8), view.batterChoices().stream().map(Player::name).toList());
            reply = service.handle(client, superOver.id(), at(superOver.id()),
                    new MatchCommand.NextBatter(names(8).getFirst(), null));
        }
        assertInstanceOf(MatchService.Reply.InningsComplete.class, reply);
        assertEquals(2, first.getWickets());

        ballCalculator = d -> new BallResult(1, false, d.batter(), null);
        MatchPlayer.playOut(service, setup, client, superOver.id(), MomentThreshold.OFF);

        SuperOvers settled = service.superOvers(client, superOver.id());
        assertEquals("Match tied (Them won the super over)", settled.summary());
        assertEquals(2, service.match(client, id).inningses().size(), "the match itself is as it was");
        assertTrue(service.match(client, superOver.id()).inningses().stream()
                .allMatch(innings -> innings.getRollings().isEmpty()), "the pitch isn't rolled for it");
        assertEquals(MatchService.RequestRefused.Reason.CONFLICT,
                assertThrows(MatchService.RequestRefused.class, () -> setup.superOver(client, id)).reason());
    }

    @Test
    void battersWhoCannotBeNamedAreRefusedAndNothingStarts() {
        Match superOver = setup.superOver(client, tied(TieBreak.Rule.MUST_BE_SETTLED));
        for (List<String> batters : List.of(names(1, 1, 2), names(1, 2), List.of("A", "B", "C"))) {
            assertEquals(MatchService.RequestRefused.Reason.BAD_REQUEST, assertThrows(MatchService.RequestRefused.class,
                    () -> setup.startSuperOver(client, superOver.id(), batters)).reason());
        }
        assertNull(matchRepository.getMatch(client, superOver.id()).getLatestInnings());
        long ordinary = newMatch(MatchType.TWENTY_OVER);
        assertThrows(MatchService.RequestRefused.class, () -> setup.startSuperOver(client, ordinary, names(1, 2, 3)));
    }

    @Test
    void theLastSuperOversBowlerIsRefusedAndSaidToBeOutOfIt() {
        long id = tied(TieBreak.Rule.MUST_BE_SETTLED);
        setup.playOut(client, setup.superOver(client, id).id());
        // Every ball was a dot, so there's another, in which your side bowls first
        Match second = setup.superOver(client, id);
        assertEquals(them, second.nextBattingTeam());
        String bowled = second.superOver().side(you).haveBowled().iterator().next();
        setup.startSuperOver(client, second.id(), names(1, 2, 3));

        MatchService.Reply reply = service.handle(client, second.id(), at(second.id()), new MatchCommand.Bowl(bowled));

        assertTrue(assertInstanceOf(MatchService.Reply.Refused.class, reply).reason()
                .contains("bowled an earlier super over"));
        InningsView view = service.inningsInPlay(client, second.id());
        assertNotEquals(bowled, view.controls().suggestedBowler());
        assertEquals("Bowled an earlier super over", view.controls().bowlers().stream()
                .filter(b -> b.name().equals(bowled)).findFirst().orElseThrow().unavailable());
    }

    @Test
    void simulatingGoesOnUntilOneIsWonOrThereHaveBeenEnough() {
        SuperOvers level = setup.playSuperOversOut(client, tied(TieBreak.Rule.MAY_BE_SETTLED));
        assertTrue(level.allTied());
        assertEquals(SuperOvers.MOST, level.played().size());

        ballCalculator = d -> new BallResult(d.batter().name().startsWith("You") ? 4 : 1, false, d.batter(), null);
        SuperOvers won = setup.playSuperOversOut(client, tied(TieBreak.Rule.MAY_BE_SETTLED));
        assertEquals(you, won.winner().orElseThrow());
        assertEquals(1, won.played().size());
    }

    @Test
    void anUnfinishedOneComesBackFromItsSaveWithItsRules() {
        long id = tied(TieBreak.Rule.MUST_BE_SETTLED);
        setup.playOut(client, setup.superOver(client, id).id());
        Match second = setup.superOver(client, id);
        setup.startSuperOver(client, second.id(), names(1, 2, 3));

        Match restored = MatchMapper.decode(service.export(client, second.id()).orElseThrow());

        Innings before = matchRepository.getMatch(client, second.id()).getLatestInnings();
        Innings after = restored.getLatestInnings();
        assertEquals(before.getBatters(), after.getBatters());
        assertEquals(before.getCannotBowl(), after.getCannotBowl());
        assertFalse(after.getCannotBowl().isEmpty());
        assertEquals(names(1, 2, 3), restored.battingSide(you).players().stream().limit(3).map(Player::name).toList());
    }

    @Test
    void theRuleIsSetOnlyUntilTheTossAndNeverForAMultiDayMatch() {
        long test = untossed(MatchType.TEST);
        assertEquals(TieBreak.NONE, setup.setTieBreak(client, test, TieBreak.Rule.MUST_BE_SETTLED).tieBreak());
        long tossed = newMatch(MatchType.TWENTY_OVER);
        assertEquals(TieBreak.NONE, setup.setTieBreak(client, tossed, TieBreak.Rule.MUST_BE_SETTLED).tieBreak());
    }

    @Test
    void evenAFourInASuperOverIsABigMoment() {
        Match superOver = setup.superOver(client, tied(TieBreak.Rule.MUST_BE_SETTLED));
        ballCalculator = d -> new BallResult(4, false, d.batter(), null);

        List<MatchPlayer.Live> live = MatchPlayer.playOut(service, setup, client, superOver.id(),
                MomentThreshold.BIG_MOMENTS);

        assertFalse(live.isEmpty(), "a four is shown among the big moments");
        assertTrue(live.stream().allMatch(l -> l.moment().weight() >= MomentThreshold.BIG_MOMENTS.weight()));
    }

    @Test
    void theChancesAreWorkedOutWithinItsRules() {
        Match superOver = setup.superOver(client, tied(TieBreak.Rule.MUST_BE_SETTLED));
        setup.startSuperOver(client, superOver.id(), names(1, 2, 3));
        setup.playOut(client, superOver.id());

        assertFalse(new WinChances(20).report(service.match(client, superOver.id())).points().isEmpty());
    }

    @Test
    void penaltyRunsToTheFieldingSideCountInItsSuperOver() {
        Match superOver = setup.superOver(client, tied(TieBreak.Rule.MUST_BE_SETTLED));
        setup.startSuperOver(client, superOver.id(), names(1, 2, 3));
        int[] balls = {0};
        // Your batters make 6, with one warned off the pitch, and the reply is worth 1 from the bat
        ballCalculator = d -> {
            boolean yours = d.batter().name().startsWith("You");
            int ball = balls[0]++;
            return yours ? ball == 0 ? new BallResult(6, false, d.batter(), null)
                    : ball == 1 ? new BallResult(0, false, d.batter(), null).withRareCall(RareCall.BATTER_ON_PITCH)
                    : new BallResult(0, false, d.batter(), null)
                    : new BallResult(ball == 6 ? 2 : 0, false, d.batter(), null);
        };
        service.handle(client, superOver.id(), at(superOver.id()), new MatchCommand.NextOver());

        Match between = service.match(client, superOver.id());
        assertEquals(6, between.getLatestInnings().getRuns());
        assertEquals("Them need 2 runs to win", between.situation());
        setup.playOut(client, superOver.id());

        Match over = service.match(client, superOver.id());
        assertEquals(7, over.getLatestInnings().getRuns(), "five it opened with and two off the bat");
        assertEquals(7, over.getLatestInnings().getRunsToWin());
        assertEquals(them, over.result().winner());
        assertEquals(them, service.superOvers(client, superOver.id()).winner().orElseThrow());
        Match restored = MatchMapper.decode(service.export(client, superOver.id()).orElseThrow());
        assertEquals(5, restored.getLatestInnings().getOpeningPenalties());
        assertEquals(them, restored.result().winner());
    }

    @Test
    void aSuperOverWonByPenaltyRunsAloneEndsWithItsFirstBall() {
        Match superOver = setup.superOver(client, tied(TieBreak.Rule.MUST_BE_SETTLED));
        setup.startSuperOver(client, superOver.id(), names(1, 2, 3));
        int[] balls = {0};
        ballCalculator = d -> balls[0]++ == 0
                ? new BallResult(0, false, d.batter(), null).withRareCall(RareCall.BATTER_ON_PITCH)
                : d.batter().name().startsWith("You") ? new BallResult(0, false, d.batter(), null)
                : BallResult.runOut(0, d.batter(), false);
        service.handle(client, superOver.id(), at(superOver.id()), new MatchCommand.NextOver());
        assertEquals("Them have the runs they need already", service.match(client, superOver.id()).situation());

        setup.playOut(client, superOver.id());

        Innings reply = service.match(client, superOver.id()).getLatestInnings();
        assertEquals(1, reply.getOvers().getFirst().ballResults().size());
        assertEquals(5, reply.getRuns());
        assertEquals(them, service.match(client, superOver.id()).result().winner());
    }
}
