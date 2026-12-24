package org.merrihurst.subtletungsten.match;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toclient.CommentaryLine;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.api.dto.toclient.PlayControls;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.pitch.Rolled;
import org.merrihurst.subtletungsten.model.pitch.Roller;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Choosing a roller before an innings or a day's play of a match the user is playing.
 */
class RollerServiceTest extends MatchFixture {

    private Match match(long id) {
        return matchRepository.getMatch(client, id);
    }

    private MatchState state(MatchService.Reply reply) {
        return assertInstanceOf(MatchService.Reply.InPlay.class, reply,
                () -> String.valueOf(reply)).view().toMatchState();
    }

    private MatchState now(long id) {
        return state(service.handle(client, id, at(id), new MatchCommand.State()));
    }

    private MatchService.Reply use(long id, Roller roller) {
        return service.handle(client, id, at(id), new MatchCommand.UseRoller(roller));
    }

    private static Roller chosen(PlayControls.RollerOffer offer) {
        List<Roller> chosen = offer.options().stream().filter(PlayControls.RollerOption::chosen)
                .map(PlayControls.RollerOption::roller).toList();
        assertEquals(1, chosen.size());
        return chosen.getFirst();
    }

    /**
     * @return a Test whose first innings, of this many overs, the other side has finished
     */
    private long afterAnInningsOf(Team batting, int overs) {
        long id = newMatch();
        Team bowling = batting.equals(you) ? them : you;
        matchRepository.update(client, id, match -> match.withInnings(
                InningsFixtures.innings(batting, bowling, MatchType.TEST).runs(300).wickets(10).overs(overs).build()));
        return id;
    }

    @Test
    void theUserIsOfferedARollerBeforeTheirInnings() {
        long id = afterAnInningsOf(them, 150);
        PlayControls.RollerOffer offer = setup.rollerOffer(match(id));
        assertEquals(List.of(Roller.values()),
                offer.options().stream().map(PlayControls.RollerOption::roller).toList());
        assertEquals(Roller.HEAVY, chosen(offer));
        assertEquals("Your captain would use the heavy roller.", offer.advice());
        assertEquals(1, match(id).inningses().size(), "nothing has started");

        setup.startInnings(client, id, you.id(), them.id(), Roller.LIGHT);
        assertEquals(List.of(new Rolled(0, 150, Roller.LIGHT)), match(id).getLatestInnings().getRollings());
        assertEquals(Roller.LIGHT, chosen(now(id).controls().roller()));
    }

    @Test
    void onlyASideThatMayBatNextInAMatchWithDaysIsAsked() {
        assertNull(setup.rollerOffer(match(afterAnInningsOf(you, 100))));
        long limited = newMatch(MatchType.FIFTY_OVER);
        matchRepository.update(client, limited, match -> match.withInnings(
                InningsFixtures.innings(them, you, MatchType.FIFTY_OVER).runs(200).overs(50).build()));
        assertNull(setup.rollerOffer(match(limited)));
        setup.startInnings(client, limited, you.id(), them.id(), Roller.HEAVY);
        assertEquals(List.of(), match(limited).getLatestInnings().getRollings());
    }

    @Test
    void theUserMayChangeTheirMindUntilTheNextOver() {
        long id = afterAnInningsOf(them, 150);
        setup.startInnings(client, id, you.id(), them.id());
        assertEquals(Optional.empty(), match(id).getLatestInnings().getRollerForNextOver());
        assertEquals(Roller.HEAVY, chosen(now(id).controls().roller()), "as their captain advises");

        assertEquals(Roller.NONE, chosen(state(use(id, Roller.NONE)).controls().roller()));
        assertEquals(Roller.LIGHT, chosen(state(use(id, Roller.LIGHT)).controls().roller()));
        assertEquals("Please choose a roller, or none", refusal(use(id, null)));

        service.handle(client, id, at(id), new MatchCommand.NextOver());
        assertEquals(List.of(new Rolled(0, 150, Roller.LIGHT)), match(id).getLatestInnings().getRollings());
        assertNull(now(id).controls().roller());
        assertEquals("The pitch is only rolled before an innings or a day's play", refusal(use(id, Roller.HEAVY)));
    }

    @Test
    void playingOnLeavesItToTheUsersCaptain() {
        long id = afterAnInningsOf(them, 150);
        setup.startInnings(client, id, you.id(), them.id());
        MatchState played = state(service.handle(client, id, at(id), new MatchCommand.NextOver()));

        assertEquals(List.of(new Rolled(0, 150, Roller.HEAVY)), match(id).getLatestInnings().getRollings());
        assertEquals(List.of("You had the heavy roller on the pitch before the innings, which should flatten it for a"
                        + " while"), played.balls().getFirst().commentary().callouts().stream()
                .filter(c -> c.kind() == CommentaryLine.Kind.ROLLER).map(CommentaryLine.Callout::text).toList());
    }

    @Test
    void theComputersSideChoosesItsOwn() {
        long id = afterAnInningsOf(you, 150);
        setup.startInnings(client, id, them.id(), you.id(), Roller.NONE);
        assertEquals(List.of(new Rolled(0, 150, Roller.HEAVY)), match(id).getLatestInnings().getRollings());
        assertNull(now(id).controls().roller());
        assertEquals("Your side isn't batting", refusal(use(id, Roller.HEAVY)));
    }

    @Test
    void aNewDayBringsTheRollerOut() {
        long id = afterAnInningsOf(them, 150);
        setup.startInnings(client, id, you.id(), them.id());
        Innings innings = match(id).getLatestInnings();
        for (int over = 0; over < 30; over++) {
            service.handle(client, id, at(id), new MatchCommand.NextOver());
        }
        assertEquals(30, innings.getOvers().size());
        assertNotNull(now(id).controls().roller());
        for (int over = 0; over < 2; over++) {
            service.handle(client, id, at(id), new MatchCommand.NextOver());
        }
        assertEquals(List.of(0, 30), innings.getRollings().stream().map(Rolled::over).toList());
    }

    @Test
    void playingAMatchOutRollsThePitchForBothSides() {
        long id = afterAnInningsOf(them, 150);
        setup.playOut(client, id);
        Match over = match(id);
        assertTrue(over.isComplete());
        assertTrue(over.inningses().stream().skip(1).allMatch(i -> i.getRollings().getFirst().over() == 0));
    }

    @Test
    void aSideThatForfeitsDoesNotRollAndTheOneThatBatsDoes() {
        long id = newMatch();
        // Too few for the other side to enforce the follow-on once the user's forfeits
        matchRepository.update(client, id, match -> match.withInnings(
                InningsFixtures.innings(them, you, MatchType.TEST).runs(150).wickets(10).overs(150).build()));
        assertNotNull(setup.rollerOffer(match(id)));
        assertTrue(match(id).canForfeit(you), "both are offered on the same page");

        setup.forfeit(client, id);

        assertTrue(match(id).getLatestInnings().isForfeited());
        assertEquals(List.of(), match(id).getLatestInnings().getRollings());
        assertNull(setup.rollerOffer(match(id)), "the other side bats");
        setup.startInnings(client, id, them.id(), you.id(), Roller.LIGHT);
        assertEquals(List.of(new Rolled(0, 150, Roller.HEAVY)), match(id).getLatestInnings().getRollings(),
                "the computer's own choice, not the one the user had made");
    }

    @Test
    void aSideThatFollowsOnAfterForfeitingMayHaveARoller() {
        long id = newMatch();
        matchRepository.update(client, id, match -> match.withInnings(
                InningsFixtures.innings(them, you, MatchType.TEST).runs(600).wickets(10).overs(150).build()));
        setup.forfeit(client, id);
        assertTrue(match(id).isFollowOnAvailable());
        assertNotNull(setup.rollerOffer(match(id)));

        setup.startInnings(client, id, you.id(), them.id(), Roller.LIGHT);

        assertEquals(List.of(new Rolled(0, 150, Roller.LIGHT)), match(id).getLatestInnings().getRollings());
    }

    private static String refusal(MatchService.Reply reply) {
        return assertInstanceOf(MatchService.Reply.Refused.class, reply).reason();
    }
}
