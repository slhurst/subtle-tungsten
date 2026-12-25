package org.merrihurst.subtletungsten.match;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.merrihurst.subtletungsten.engine.moment.MomentThreshold;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import java.util.List;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Matches the user plays with a side of fewer than eleven, through the service as the pages do.
 */
class ShortSidePlayTest extends MatchFixture {

    private Team shortened(Team team, int size) {
        return new Team(team.players().subList(0, size), team.name(), team.id());
    }

    private long match(int mine, int theirs) {
        long id = matchRepository.createMatch(client, shortened(you, mine), shortened(them, theirs),
                MatchType.TWENTY_OVER).id();
        setup.toss(client, id, landing);
        return id;
    }

    @ParameterizedTest
    @ValueSource(ints = {8, 9, 10})
    void aShortSidePlaysAWholeMatchWithItsMoments(int size) {
        SplittableRandom random = new SplittableRandom(size);
        ballCalculator = d -> random.nextInt(8) == 0
                ? new BallResult(0, true, d.batter(), random.nextBoolean() ? WicketType.CAUGHT : WicketType.BOWLED)
                : new BallResult(random.nextInt(3) * 2, false, d.batter(), null);
        long id = match(size, 11);

        List<MatchPlayer.Live> moments = MatchPlayer.playOut(service, setup, client, id, MomentThreshold.EVERY_WICKET_AND_SIX);

        Match played = service.match(client, id);
        assertFalse(moments.isEmpty());
        for (Innings innings : played.inningses()) {
            int most = innings.getBattingTeam().id() == you.id() ? size - 1 : 10;
            assertEquals(most, innings.getWicketsToLose());
            assertTrue(innings.getWickets() <= most);
            assertTrue(innings.getField().map(FieldSetting::field).stream()
                    .allMatch(f -> f.positions().size() == innings.getBowlingTeam().fielders()));
        }
        assertNotNull(played.result());
    }

    @Test
    void theUserSetsAFieldOfOnlyTheFieldersTheyHave() {
        long id = match(8, 11);
        setup.startInnings(client, id, them.id(), you.id());
        assertInstanceOf(MatchService.Reply.InPlay.class, service.handle(client, id, at(id),
                new MatchCommand.SetField(FieldPreset.POWERPLAY, "You2")));
        Field set = service.match(client, id).getLatestInnings().getField().orElseThrow().field();
        assertEquals(6, set.positions().size());

        // The same field sent back by the field editor is still the preset, not an adjusted one
        service.handle(client, id, at(id), new MatchCommand.SetCustomField(set.positions(), FieldPreset.POWERPLAY,
                "You2"));
        assertFalse(service.match(client, id).getLatestInnings().getField().orElseThrow().adjusted());

        Field full = FieldPreset.STANDARD.field(InningsPhase.POWERPLAY, BowlingStyle.FAST);
        MatchService.Reply refused = service.handle(client, id, at(id),
                new MatchCommand.SetCustomField(full.positions(), null, "You2"));
        assertTrue(assertInstanceOf(MatchService.Reply.Refused.class, refused).toString()
                .contains("A field needs 6 fielders"), refused.toString());
    }

    @Test
    void aHurtBowlerBowlsOnlyWhenNobodyFitCan() {
        long id = match(8, 11);
        setup.startInnings(client, id, them.id(), you.id());
        Innings innings = service.match(client, id).getLatestInnings();
        List<String> bowlers = List.of("You2", "You3", "You4", "You5", "You6", "You7", "You8");
        bowlers.subList(0, 6).forEach(name -> innings.injure(innings.getBowlingTeam().players().stream()
                .filter(p -> p.name().equals(name)).findFirst().orElseThrow()));
        assertInstanceOf(MatchService.Reply.Refused.class,
                service.handle(client, id, at(id), new MatchCommand.Bowl("You2")));
        assertInstanceOf(MatchService.Reply.InPlay.class,
                service.handle(client, id, at(id), new MatchCommand.Bowl("You8")));
        // The only one fit can't bowl two overs running
        assertInstanceOf(MatchService.Reply.InPlay.class,
                service.handle(client, id, at(id), new MatchCommand.Bowl("You2")));
    }
}
