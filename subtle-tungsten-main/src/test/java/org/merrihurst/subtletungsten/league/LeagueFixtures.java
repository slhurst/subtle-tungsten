package org.merrihurst.subtletungsten.league;

import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Two made-up county sides and fixtures between them.
 */
public final class LeagueFixtures {
    public static final int KENT = 1;
    public static final int ESSEX = 2;

    private static final int[] BATTING = {85, 80, 90, 85, 75, 70, 70, 50, 35, 20, 10};
    private static final int[] BOWLING = {10, 10, 15, 30, 40, 70, 5, 75, 80, 85, 85};
    private static final BowlingStyle[] STYLES = {BowlingStyle.MEDIUM, BowlingStyle.FINGER_SPIN, BowlingStyle.MEDIUM,
            BowlingStyle.WRIST_SPIN, BowlingStyle.MEDIUM, BowlingStyle.FAST_MEDIUM, BowlingStyle.MEDIUM,
            BowlingStyle.FINGER_SPIN, BowlingStyle.FAST_MEDIUM, BowlingStyle.FAST, BowlingStyle.FAST};

    private LeagueFixtures() {
    }

    /**
     * The side's players have the club's id times 100, plus their place in the order, as their ids. The seventh keeps
     * wicket.
     */
    public static FixtureSide side(int clubId, String name) {
        List<LeaguePlayer> xi = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            Player player = new Player(name + " " + (i + 1), new BattingAttributes(BATTING[i], BattingHand.RIGHT),
                    new BowlingAttributes(BOWLING[i], BowlingArm.RIGHT, STYLES[i]), i == 6);
            xi.add(new LeaguePlayer(clubId * 100 + i, player, 25, "English", false, 90));
        }
        return new FixtureSide(clubId, name, xi, null);
    }

    public static FixtureSetup setup(long id, CompetitionFormat format, PitchType pitch, int cupRound) {
        Fixture fixture = new Fixture(id, 2000, 1, format, cupRound == 0 ? Division.ONE : null, cupRound, KENT, ESSEX,
                false);
        return FixtureSetup.of(fixture, side(KENT, "Kent"), side(ESSEX, "Essex"), pitch,
                FixtureSimulator.seedFor(42, id));
    }
}
