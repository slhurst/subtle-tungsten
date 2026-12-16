package org.merrihurst.subtletungsten.persistence;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.merrihurst.subtletungsten.Properties;
import org.merrihurst.subtletungsten.engine.RandomMatch;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;
import org.merrihurst.subtletungsten.persistence.MatchStore.Progress;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredMatch;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A match saved step by step, as the app saves it, loads as the same match, wherever play has got to, and can be
 * played on.
 */
class MatchSavePropertiesTest {

    private static final int MATCHES = 20;
    private static final int STEPS = 500;

    @TempDir
    private Path directory;

    @Test
    void aMatchSavedAsItIsPlayedLoadsAsItWas() throws Exception {
        try (SqliteMatchStore store = new SqliteMatchStore(directory.resolve("matches.db").toString())) {
            Properties.forAll(MATCHES, seed -> {
                RandomMatch game = new RandomMatch(seed);
                String client = "client" + seed;
                Progress progress = Progress.NOTHING;
                for (int step = 0; step < STEPS && game.step(); step++) {
                    Match match = game.match();
                    // Only what's new is written, as in the app, so a lost or stale row shows up
                    StoredMatch written = MatchMapper.encode(client, null, match, progress);
                    store.write(written);
                    progress = written.after(progress);
                    // Loading is the slow part, so only some steps are checked, and now and then play goes on from
                    // the loaded copy, as after a restart
                    if (game.random().nextInt(20) == 0) {
                        Match loaded = MatchMapper.decode(store.load(client).getFirst());
                        assertSameMatch(match, loaded);
                        if (game.random().nextInt(4) == 0) {
                            game.continueWith(loaded);
                        }
                    }
                }
                if (progress != Progress.NOTHING) {
                    assertSameMatch(game.match(), MatchMapper.decode(store.load(client).getFirst()));
                }
            });
        }
    }

    private static void assertSameMatch(Match expected, Match actual) {
        // Everything saved, written out whole. It can't show what's never written, which the rest looks for
        assertEquals(MatchMapper.encode("", null, expected, Progress.NOTHING),
                MatchMapper.encode("", null, actual, Progress.NOTHING));
        assertEquals(String.valueOf(expected.result()), String.valueOf(actual.result()));
        assertEquals(expected.situation(), actual.situation());
        assertEquals(expected.oversElapsed(), actual.oversElapsed());
        assertEquals(expected.injured(), actual.injured());
        assertEquals(expected.reservesLeft().toString(), actual.reservesLeft().toString());
        assertEquals(expected.inningses().size(), actual.inningses().size());
        for (int i = 0; i < expected.inningses().size(); i++) {
            Innings before = expected.inningses().get(i);
            Innings after = actual.inningses().get(i);
            assertEquals(before.toString(), after.toString());
            assertEquals(Scorecard.of(before), Scorecard.of(after));
            assertEquals(String.valueOf(before.getPartOver()), String.valueOf(after.getPartOver()));
            assertEquals(before.battersAtTheCrease(), after.battersAtTheCrease());
            assertEquals(before.getHurt(), after.getHurt());
            assertEquals(before.getReplaced(), after.getReplaced());
            assertEquals(before.getUnfit(), after.getUnfit());
            assertEquals(before.getField(), after.getField());
            assertEquals(before.getKeptFields(), after.getKeptFields());
            for (Appeal.Side side : Appeal.Side.values()) {
                assertEquals(before.reviewsLeft(side), after.reviewsLeft(side));
            }
            if (before.getPartOver() != null) {
                assertEquals(before.yetToBat(), after.yetToBat());
            }
            for (Player batter : before.getBattingTeam().players()) {
                assertEquals(before.getAggression(batter), after.getAggression(batter));
                assertEquals(before.ballsFaced(batter, before.getPartOver()),
                        after.ballsFaced(batter, after.getPartOver()));
            }
        }
    }
}
