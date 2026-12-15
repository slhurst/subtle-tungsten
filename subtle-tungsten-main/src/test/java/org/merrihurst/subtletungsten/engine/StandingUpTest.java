package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.engine.ball.KeeperStance;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StandingUpTest {

    private static Player keeper(int keeping) {
        return Players.named("Keeper").keeper(true).fielding(70, keeping).build();
    }

    private static Player bowler(BowlingStyle style) {
        return Players.named("Bowler").bowling(50, BowlingArm.RIGHT, style).build();
    }

    @Test
    void theKeeperStandsUpToAMediumPacerInLimitedOversCricket() {
        for (MatchType type : new MatchType[]{MatchType.TWENTY_OVER, MatchType.FIFTY_OVER}) {
            assertEquals(KeeperStance.UP, StandingUp.stance(keeper(60), bowler(BowlingStyle.MEDIUM), type));
        }
    }

    @Test
    void onlyAGoodKeeperStandsUpToAMediumPacerInALongMatch() {
        assertEquals(KeeperStance.BACK, StandingUp.stance(keeper(StandingUp.UP_IN_A_LONG_MATCH - 1),
                bowler(BowlingStyle.MEDIUM), MatchType.TEST));
        assertEquals(KeeperStance.UP, StandingUp.stance(keeper(StandingUp.UP_IN_A_LONG_MATCH),
                bowler(BowlingStyle.MEDIUM), MatchType.FOUR_DAY));
    }

    @Test
    void theKeeperStandsBackToAnyoneQuicker() {
        for (BowlingStyle style : new BowlingStyle[]{BowlingStyle.MEDIUM_FAST, BowlingStyle.FAST_MEDIUM,
                BowlingStyle.FAST}) {
            assertEquals(KeeperStance.BACK, StandingUp.stance(keeper(95), bowler(style), MatchType.TWENTY_OVER));
        }
    }

    @Test
    void spinnersHaveTheKeeperWhereTheyUsuallyDo() {
        assertEquals(KeeperStance.USUAL, StandingUp.stance(keeper(40), bowler(BowlingStyle.WRIST_SPIN),
                MatchType.TEST));
    }

    @Test
    void theBallIsBowledWithTheKeeperWhereTheyChoseUnlessAsCalibrated() {
        Player medium = Players.named("Medium").bowling(50, BowlingArm.RIGHT, BowlingStyle.MEDIUM).build();
        Team numbered = Teams.numbered("Bowl", 2, "Bowl", (i, b) -> b.keeper(i == 1));
        List<Player> fielders = new ArrayList<>(numbered.players().subList(0, 10));
        fielders.add(medium);
        Team bowling = new Team(fielders, "Bowl", 2);
        for (boolean calibrated : new boolean[]{false, true}) {
            List<KeeperStance> stances = new ArrayList<>();
            InningsCalculator calculator = new InningsCalculator(new OverCalculator(d -> {
                stances.add(d.keeperStance());
                return new BallResult(0, false, d.batter(), null);
            }));
            if (calibrated) {
                calculator = calculator.asCalibrated();
            }
            Innings innings = new Innings(bowling, Teams.numbered("Bat", 1, "Bat"), _ -> false,
                    MatchType.TWENTY_OVER);

            calculator.calculateNextOver(innings, medium, TestCaptains.COMPUTER, PitchAttributes.MIDWAY,
                    Workload.NONE, Weather.NEUTRAL);

            assertEquals(List.of(calibrated ? KeeperStance.USUAL : KeeperStance.UP), List.copyOf(Set.copyOf(stances)));
        }
    }
}
