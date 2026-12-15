package org.merrihurst.subtletungsten.match;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchFitness;
import org.merrihurst.subtletungsten.model.Reserves;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A user's batter concussed in a league match, and who they bring on.
 */
class RetirementServiceTest extends MatchFixture {

    private final Player sub1 = new Player("Sub1", new BattingAttributes(50), new BowlingAttributes(50), false);
    private final Player sub2 = new Player("Sub2", new BattingAttributes(50), new BowlingAttributes(50), false);
    private final MatchFitness knocking = new MatchFitness(Map.of(), Map.of(), Map.of(), 0.5);

    private long concussedFirstBall() {
        long id = leagueMatch(knocking, new Reserves(Map.of(you.id(), List.of(sub1, sub2))));
        setup.startInnings(client, id, you.id(), them.id());
        // The first ball hurts the batter, and concusses them
        knockDraws.addAll(List.of(0.0, 0.0));
        return id;
    }

    private static MatchState state(MatchService.Reply reply) {
        return assertInstanceOf(MatchService.Reply.InPlay.class, reply).view().toMatchState();
    }

    private static String refusal(MatchService.Reply reply) {
        return assertInstanceOf(MatchService.Reply.Refused.class, reply).reason();
    }

    @Test
    void theUserChoosesWhoReplacesTheirConcussedBatter() {
        long id = concussedFirstBall();

        MatchState stopped = state(service.handle(client, id, at(id), new MatchCommand.NextOver()));

        assertTrue(stopped.needsBatter());
        assertEquals("You1", stopped.replacement().concussed());
        assertEquals(List.of("Sub1", "Sub2"), stopped.replacement().choices().stream()
                .map(MatchState.Candidate::name).toList());
        assertTrue(stopped.wicket().contains("retired hurt"), stopped.wicket());
        assertEquals("Please choose who comes on",
                refusal(service.handle(client, id, at(id), new MatchCommand.Replace(null))));
        assertEquals("You5 isn't one of your reserves! Please choose someone else",
                refusal(service.handle(client, id, at(id), new MatchCommand.Replace("You5"))));

        MatchState replaced = state(service.handle(client, id, at(id), new MatchCommand.Replace("Sub2")));

        assertNull(replaced.replacement());
        assertTrue(replaced.needsBatter(), "then who goes in next");
        assertEquals("Sub2", replaced.batterChoices().getFirst().name());
        Match match = service.match(client, id);
        assertEquals(Set.of(you.players().getFirst()), match.injured());
        assertEquals(List.of(sub1), match.reservesLeft(you));
        assertEquals(sub2, match.getLatestInnings().getBattingTeam().players().getFirst());
    }

    @Test
    void onlyTheBattingSideBringsOnAReplacement() {
        long id = leagueMatch(knocking, new Reserves(Map.of(you.id(), List.of(sub1))));
        setup.startInnings(client, id, them.id(), you.id());

        assertEquals("Your side isn't batting",
                refusal(service.handle(client, id, at(id), new MatchCommand.Replace("Sub1"))));
    }

    @Test
    void outsideACareerNobodyIsHurt() {
        long id = leagueMatch(MatchFitness.NONE, new Reserves(Map.of(you.id(), List.of(sub1))));
        setup.startInnings(client, id, you.id(), them.id());
        knockDraws.addAll(List.of(0.0, 0.0));

        service.handle(client, id, at(id), new MatchCommand.NextOver());

        assertEquals(Set.of(), service.match(client, id).injured());
        assertEquals(2, knockDraws.size(), "nothing was drawn");
    }
}
