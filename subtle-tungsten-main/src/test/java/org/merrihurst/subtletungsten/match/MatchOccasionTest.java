package org.merrihurst.subtletungsten.match;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Crowd;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Floodlights;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Kit;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Light;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentGround;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentSetting;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Sky;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.StandState;
import org.merrihurst.subtletungsten.engine.InningsCalculator;
import org.merrihurst.subtletungsten.engine.OverCalculator;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.engine.moment.MomentBall;
import org.merrihurst.subtletungsten.engine.moment.MomentThreshold;
import org.merrihurst.subtletungsten.engine.moment.Occasion;
import org.merrihurst.subtletungsten.engine.moment.Stakes;
import org.merrihurst.subtletungsten.engine.moment.Stands;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A match that is an occasion, as a career's fixture is: the service asks what it is before it takes any lock, and
 * what it's told dresses the reply and lifts its moments.
 */
class MatchOccasionTest extends MatchFixture {

    private static final int BOUNDARY_M = 74;
    private static final Stakes FINAL = new Stakes(15);

    private static final Occasion CUP_FINAL = new Occasion(
            new MomentGround(BOUNDARY_M, Stands.around(BOUNDARY_M, List.of(
                    new Stands.Sized("Pavilion Stand", 8_000, StandState.OPEN, 1),
                    new Stands.Sized("New Stand", 2_000, StandState.BUILDING, 0))),
                    Floodlights.OFF, new Crowd("#1b4d8f", "#7b1e3a", 0.5), null, null),
            new Occasion.Colours("#1b4d8f", "#f2c200"), new Occasion.Colours("#7b1e3a", "#c9a227"), false, FINAL);

    /** What was asked of the occasions, and whether the innings' lock was held when it was. */
    private final List<Long> asked = new ArrayList<>();
    private final List<Boolean> lockedWhenAsked = new ArrayList<>();
    private Occasion occasion = CUP_FINAL;

    private final Occasions occasions = (clientId, match) -> {
        assertEquals(client, clientId);
        asked.add(match.id());
        Innings latest = match.getLatestInnings();
        lockedWhenAsked.add(latest != null && Thread.holdsLock(latest));
        return occasion;
    };

    private final MatchService dressed = new MatchService(matchRepository,
            new InningsCalculator(new OverCalculator(d -> ballCalculator.calculateBall(d))), new RulebookCaptain(),
            unsaved(), occasions);

    /** A T20 the user's side is batting in, in which every ball bowls the batter. */
    private long wickets() {
        long id = newMatch(MatchType.TWENTY_OVER);
        setup.startInnings(client, id, you.id(), them.id());
        ballCalculator = d -> new BallResult(0, true, d.batter(), WicketType.BOWLED);
        return id;
    }

    private static InningsView view(MatchService.Reply reply) {
        return ((MatchService.Reply.InPlay) reply).view();
    }

    @Test
    void theOccasionIsAskedForBeforeTheInningsIsLocked() {
        long id = wickets();
        dressed.handle(client, id, at(id), new MatchCommand.NextOver(), MomentThreshold.EVERY_WICKET_AND_SIX);
        dressed.handle(client, id, null, new MatchCommand.State(), MomentThreshold.DEFAULT);
        dressed.inningsInPlay(client, id);
        assertEquals(List.of(id, id, id), asked);
        assertEquals(List.of(false, false, false), lockedWhenAsked,
                "the career's lock comes before a match's, so it can't be asked for under one");
    }

    @Test
    void theReplySaysWhereTheMatchIsPlayedAndWhatTheSidesWear() {
        long id = wickets();
        InningsView view = view(dressed.handle(client, id, at(id), new MatchCommand.NextOver(),
                MomentThreshold.EVERY_WICKET_AND_SIX));
        MomentSetting setting = view.setting();
        assertEquals(BOUNDARY_M, setting.ground().boundaryM());
        assertEquals(CUP_FINAL.ground().stands(), setting.ground().stands());
        assertEquals(Floodlights.OFF, setting.ground().floodlights());
        assertEquals(CUP_FINAL.ground().crowd(), setting.ground().crowd());
        assertEquals(Sky.CLOUDY, setting.ground().sky());
        assertEquals(Light.DAY, setting.ground().light());
        assertEquals(new Kit("#1b4d8f", "#1b4d8f", "#f2c200"), setting.batting());
        assertEquals(new Kit("#7b1e3a", "#7b1e3a", "#c9a227"), setting.fielding());
        assertEquals(setting, view.toMatchState().setting());
        assertEquals(setting, dressed.inningsInPlay(client, id).setting());
    }

    @Test
    void scriptsAreMadeForTheGroundsRopeAndCarryNothingElseOfIt() {
        long id = wickets();
        MatchState.Ball wicket = view(dressed.handle(client, id, at(id), new MatchCommand.NextOver(),
                MomentThreshold.EVERY_WICKET_AND_SIX)).balls().getFirst();
        assertEquals(new MomentGround(BOUNDARY_M), wicket.moment().script().ground());
        assertNull(wicket.moment().script().cast().batting());
    }

    @Test
    void theStakesLiftEveryMoment() {
        long id = wickets();
        int lifted = view(dressed.handle(client, id, at(id), new MatchCommand.NextOver(),
                MomentThreshold.EVERY_WICKET_AND_SIX)).balls().getFirst().moment().weight();

        long plain = wickets();
        int unlifted = view(service.handle(client, plain, at(plain), new MatchCommand.NextOver(),
                MomentThreshold.EVERY_WICKET_AND_SIX)).balls().getFirst().moment().weight();

        assertEquals(unlifted + FINAL.lift(), lifted);
        assertTrue(MomentThreshold.BIG_MOMENTS.lets(lifted), "any wicket of a cup final is a big moment");
        assertFalse(MomentThreshold.BIG_MOMENTS.lets(unlifted));
    }

    @Test
    void theOverThatEndsAnInningsIsScriptedAtTheGroundToo() {
        long id = wickets();
        MatchService.Reply reply = null;
        // Every ball is a wicket, so ten of them end the innings, the batters being sent in as they're asked for
        for (int i = 0; i < 40 && !(reply instanceof MatchService.Reply.InningsComplete); i++) {
            Match match = matchRepository.getMatch(client, id);
            boolean needsBatter = match.getLatestInnings().getPartOver() != null
                    && match.getLatestInnings().getPartOver().needsBatter();
            reply = dressed.handle(client, id, at(id), needsBatter
                    ? new MatchCommand.NextBatter(match.getLatestInnings().yetToBat().getFirst().name(), null)
                    : new MatchCommand.NextOver(), MomentThreshold.EVERY_WICKET_AND_SIX);
        }
        List<MatchState.Ball> last = ((MatchService.Reply.InningsComplete) reply).balls();
        assertEquals(BOUNDARY_M, last.getLast().moment().script().ground().boundaryM());
    }

    @Test
    void aMatchNobodyDressesIsPlain() {
        long id = wickets();
        InningsView view = view(service.handle(client, id, at(id), new MatchCommand.NextOver(),
                MomentThreshold.EVERY_WICKET_AND_SIX));
        assertEquals(new MomentGround(MomentBall.DEFAULT_BOUNDARY_M, null, null, null, Sky.CLOUDY, Light.DAY),
                view.setting().ground());
        assertNull(view.setting().batting());
        assertNull(view.setting().fielding());
        assertEquals(MomentBall.DEFAULT_BOUNDARY_M, view.balls().getFirst().moment().script().ground().boundaryM());
        assertSame(Occasion.PLAIN, Occasions.NONE.of(client, matchRepository.getMatch(client, id)));
    }

    @Test
    void aRequestAboutNoMatchAsksForNoOccasion() {
        dressed.handle(null, 1L, null, new MatchCommand.State(), MomentThreshold.DEFAULT);
        dressed.handle(client, null, null, new MatchCommand.State(), MomentThreshold.DEFAULT);
        dressed.handle(client, 12_345L, null, new MatchCommand.State(), MomentThreshold.DEFAULT);
        dressed.handle(UUID.randomUUID(), 1L, null, new MatchCommand.State(), MomentThreshold.DEFAULT);
        assertEquals(List.of(), asked);
    }

    @Test
    void theSettingIsSentOnceWithTheReplyNotInEveryScript() {
        long id = wickets();
        MatchState state = view(dressed.handle(client, id, at(id), new MatchCommand.NextOver(),
                MomentThreshold.EVERY_WICKET_AND_SIX)).toMatchState();
        JsonMapper mapper = JsonMapper.builder().build();
        JsonNode json = mapper.readTree(mapper.writeValueAsString(state));
        assertEquals(List.of("ground", "batting", "fielding", "ball"), List.copyOf(json.get("setting").propertyNames()));
        assertEquals(2, json.get("setting").get("ground").get("stands").size());
        JsonNode script = json.get("balls").get(0).get("moment").get("script");
        assertNotNull(script);
        assertTrue(script.get("ground").get("stands").isNull());
        assertEquals(BOUNDARY_M, script.get("ground").get("boundaryM").asInt());
    }
}
