package org.merrihurst.subtletungsten.engine;

import java.util.ArrayList;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.List;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;

import static org.junit.jupiter.api.Assertions.*;

class FormTest {

    private static Team team() {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player("P" + i, new BattingAttributes(50), new BowlingAttributes(50), i == 7));
        }
        return new Team(players.build(), "Team", 3);
    }

    @Test
    void formIsCentredOnZeroAndStaysWithinTheLimit() {
        RandomGenerator random = new SplittableRandom(1);
        int draws = 100_000;
        long total = 0;
        int min = 0;
        int max = 0;
        for (int i = 0; i < draws; i++) {
            int form = Form.draw(random);
            total += form;
            min = Math.min(min, form);
            max = Math.max(max, form);
        }
        assertEquals(0, total / (double) draws, 0.1);
        assertTrue(min >= -Form.LIMIT && max <= Form.LIMIT, "from " + min + " to " + max);
    }

    @Test
    void anExtremeDrawIsHeldAtTheLimit() {
        assertEquals(Form.LIMIT, Form.draw(fixedGaussian(10)));
        assertEquals(-Form.LIMIT, Form.draw(fixedGaussian(-10)));
        assertEquals(6, Form.draw(fixedGaussian(1)));
    }

    @Test
    void drawingFormKeepsTheTeamAndItsOrder() {
        Team team = team();
        Team inForm = Form.drawFor(team, new SplittableRandom(2));
        assertEquals(team, inForm);
        assertEquals(team.name(), inForm.name());
        assertEquals(team.players(), inForm.players());
        assertEquals(team.wicketkeeper(), inForm.wicketkeeper());
        assertTrue(inForm.players().stream().anyMatch(p -> p.form() != 0), "someone is in or out of form");
    }

    @Test
    void drawingFormKeepsTheChosenKeeper() {
        List<Player> players = new ArrayList<>(team().players());
        players.set(10, new Player("Reserve keeper", new BattingAttributes(50), new BowlingAttributes(50), true));
        Team team = new Team(players, "Team", 3, players.get(10));
        assertEquals(players.get(10), Form.drawFor(team, new SplittableRandom(2)).wicketkeeper());
    }

    @Test
    void theSameSeedDrawsTheSameForm() {
        assertEquals(forms(Form.drawFor(team(), new SplittableRandom(3))),
                forms(Form.drawFor(team(), new SplittableRandom(3))));
    }

    private static List<Integer> forms(Team team) {
        return team.players().stream().map(Player::form).toList();
    }

    private static RandomGenerator fixedGaussian(double value) {
        return new RandomGenerator() {
            @Override
            public long nextLong() {
                throw new UnsupportedOperationException();
            }

            @Override
            public double nextGaussian() {
                return value;
            }
        };
    }
}
