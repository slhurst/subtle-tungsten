package org.merrihurst.subtletungsten.web.controller;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.InningsCalculator;
import org.merrihurst.subtletungsten.engine.OverCalculator;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.match.CoinToss;
import org.merrihurst.subtletungsten.match.MatchSaver;
import org.merrihurst.subtletungsten.match.Highlights;
import org.merrihurst.subtletungsten.match.MatchService;
import org.merrihurst.subtletungsten.match.MatchSetup;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.persistence.MatchStore;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.merrihurst.subtletungsten.web.ClientSession;
import jakarta.servlet.http.Cookie;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Looking at a match whose last save failed saves it again, so even a finished match gets saved.
 */
class SaveRetryPagesTest {

    private final Team you = team("You", 1);
    private final Team them = team("Them", 2);
    private final List<Long> written = new ArrayList<>();
    private boolean failing;

    private final MatchStore store = new MatchStore() {
        @Override
        public List<StoredMatch> load(String clientId) {
            return List.of();
        }

        @Override
        public void write(StoredMatch match) {
            if (failing) {
                throw new MatchStoreException("Disk full", null);
            }
            written.add(match.matchId());
        }
    };

    private final MatchRepository matchRepository = new MatchRepository(store);
    private final MatchService service = new MatchService(matchRepository, new InningsCalculator(new OverCalculator(
            d -> new BallResult(0, false, d.batter(), null))),
            new RulebookCaptain(), new MatchSaver(store, 1, Runnable::run));
    private final MatchSetup setup = new MatchSetup(service, matchRepository, new CoinToss());
    private final ClientSession clientSession = new ClientSession();
    private final MainController controller = new MainController(clientSession, null, service, setup, new Highlights(service),
            new Resumption(org.mockito.Mockito.mock(CareerService.class), service, null), new SingleMatchMode(false), null, null);
    private final UUID client = UUID.randomUUID();
    private final MockHttpServletRequest request = browser(client);

    private static MockHttpServletRequest browser(UUID client) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/");
        request.setCookies(new Cookie(ClientSession.CLIENT_ID_COOKIE, client.toString()));
        return request;
    }

    private static Team team(String name, long id) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(50), i == 1));
        }
        return new Team(players.build(), name, id);
    }

    /**
     * @return a match whose first save failed, with the store working again
     */
    private long unsavedMatch() {
        failing = true;
        long id = setup.createMatch(client, you, them, MatchType.TWENTY_OVER).id();
        failing = false;
        return id;
    }

    private Map<String, Object> show(long id) {
        Map<String, Object> model = new HashMap<>();
        controller.showMatch(id, false, false, request, new MockHttpServletResponse(), model);
        return model;
    }

    @Test
    void theTossPageRetries() {
        long id = unsavedMatch();

        assertNull(show(id).get("saveWarning"), "the page shows how the retry went");
        show(id);

        assertEquals(List.of(id), written);
    }

    @Test
    void theMainMenuRetriesEveryUnsavedMatchAndNoOthers() {
        setup.createMatch(client, you, them, MatchType.TWENTY_OVER);
        long first = unsavedMatch();
        long second = unsavedMatch();
        written.clear();

        Map<String, Object> model = new HashMap<>();
        controller.home(request, new MockHttpServletResponse(), model);
        controller.home(request, new MockHttpServletResponse(), new HashMap<>());

        assertEquals(List.of(first, second), written.stream().sorted().toList());
        assertEquals(List.of(), model.get("unsaved"));
    }

    @Test
    void theResultPageRetries() {
        long id = unsavedMatch();
        matchRepository.update(client, id, match -> match
                .withInnings(InningsFixtures.innings(you, them, MatchType.TWENTY_OVER).runs(100).wickets(10).build())
                .withInnings(InningsFixtures.innings(them, you, MatchType.TWENTY_OVER).runs(50).wickets(10).build()));

        // Opening a finished match only redirects to its result, which is where it's saved, once
        show(id);
        assertEquals(List.of(), written);
        Map<String, Object> model = new HashMap<>();
        assertEquals("endMatch", controller.showAfterInnings(id, false, request, new MockHttpServletResponse(), model).getViewName());
        controller.showAfterInnings(id, false, request, new MockHttpServletResponse(), new HashMap<>());

        assertEquals(List.of(id), written);
        assertNull(model.get("saveWarning"));
    }
}
