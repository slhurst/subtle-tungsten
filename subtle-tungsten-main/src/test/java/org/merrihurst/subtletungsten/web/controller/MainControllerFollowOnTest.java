package org.merrihurst.subtletungsten.web.controller;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.BasedOnPreviousSpellBowlerChooser;
import org.merrihurst.subtletungsten.engine.InningsCalculator;
import org.merrihurst.subtletungsten.engine.OverCalculator;
import org.merrihurst.subtletungsten.engine.SituationalBattingApproachChooser;
import org.merrihurst.subtletungsten.match.CoinToss;
import org.merrihurst.subtletungsten.match.MatchSaver;
import org.merrihurst.subtletungsten.match.MatchService;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;
import org.merrihurst.subtletungsten.persistence.MatchStore;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.merrihurst.subtletungsten.web.ClientSession;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The pages shown after a Test innings: between innings the follow-on is offered to the user's side, or the computer is
 * said to have enforced it, and a drawn match still shows who led.
 */
class MainControllerFollowOnTest {

    private final Team you = team("You", 1);
    private final Team them = team("Them", 2);
    private final UUID client = UUID.randomUUID();
    private final MatchRepository matchRepository = new MatchRepository(MatchStore.NONE);
    private final MainController controller = new MainController(new ClientSession(), null,
            new MatchService(matchRepository, new InningsCalculator(new OverCalculator(
                    (bowler, batter, type, aggression, pitch, ballsFaced) -> new BallResult(0, false, batter, null))),
                    new BasedOnPreviousSpellBowlerChooser(), new SituationalBattingApproachChooser(), new CoinToss(),
                    new MatchSaver(MatchStore.NONE, 1, Runnable::run)));

    private static Team team(String name, long id) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(50), i == 1));
        }
        return new Team(players.build(), name, id);
    }

    private Map<String, Object> afterFirstInningses(Team first, int firstRuns, int secondRuns) {
        long id = matchRepository.createMatch(client, you, them, MatchType.TEST).id();
        Team second = first.equals(you) ? them : you;
        matchRepository.update(client, id, match -> match
                .withInnings(InningsFixtures.innings(first, second, MatchType.TEST).runs(firstRuns).wickets(10).build())
                .withInnings(InningsFixtures.innings(second, first, MatchType.TEST).runs(secondRuns).wickets(10).build()));
        Map<String, Object> model = new HashMap<>();
        assertEquals("betweenInnings", controller.afterInnings(id, client, model).getViewName());
        return model;
    }

    @Test
    void aDrawnMatchKeepsTheLeadAfterItsLastInnings() {
        long id = matchRepository.createMatch(client, you, them, MatchType.TEST).id();
        matchRepository.update(client, id, match -> match.withInnings(declared(you, them, 100))
                .withInnings(declared(them, you, 100)).withInnings(declared(you, them, 100))
                .withInnings(declared(them, you, 60)));
        Map<String, Object> model = new HashMap<>();
        assertEquals("endMatch", controller.afterInnings(id, client, model).getViewName());
        assertEquals("You lead by 40", ((List<?>) model.get("innings")).stream()
                .map(card -> ((Scorecard) card).lead()).reduce((_, last) -> last).orElseThrow());
    }

    private static Innings declared(Team batting, Team bowling, int runs) {
        return InningsFixtures.innings(batting, bowling, MatchType.TEST).runs(runs).wickets(2).overs(120).declared()
                .build();
    }

    @Test
    void usersSideIsOfferedTheFollowOn() {
        Map<String, Object> model = afterFirstInningses(you, 400, 200);
        assertEquals(true, model.get("followOnChoice"));
        assertEquals(1L, model.get("playerTeamId"));
        assertEquals(2L, model.get("oppositionTeamId"));
        assertEquals("You lead Them by 200. You can enforce the follow-on", model.get("summary"));
    }

    @Test
    void computerEnforcesTheFollowOn() {
        Map<String, Object> model = afterFirstInningses(them, 400, 200);
        assertNull(model.get("followOnChoice"));
        assertEquals(1L, model.get("nextBattingTeamId"));
        assertEquals(2L, model.get("nextBowlingTeamId"));
        assertEquals("Them lead You by 200. Them enforce the follow-on", model.get("summary"));
    }

    @Test
    void sidesTakeTurnsWithoutAFollowOn() {
        Map<String, Object> model = afterFirstInningses(them, 399, 200);
        assertNull(model.get("followOnChoice"));
        assertEquals(2L, model.get("nextBattingTeamId"));
        assertEquals(1L, model.get("nextBowlingTeamId"));
        assertEquals("Them lead You by 199", model.get("summary"));
    }
}
