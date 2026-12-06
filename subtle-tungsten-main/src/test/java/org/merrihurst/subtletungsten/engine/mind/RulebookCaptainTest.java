package org.merrihurst.subtletungsten.engine.mind;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.BasedOnPreviousSpellBowlerChooser;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.merrihurst.subtletungsten.model.players.BattingAggression.ATTACK;
import static org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures.innings;

class RulebookCaptainTest {

    private final Team batting = team("Bat", 1);
    private final Team bowling = team("Bowl", 2);

    private static Team team(String name, long id) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(40 + i), i == 1));
        }
        return new Team(players.build(), name, id);
    }

    @Test
    void choosesTheBowlerTheAppsChooserWould() {
        Innings innings = innings(batting, bowling, MatchType.FIFTY_OVER).overs(10).inProgress().build();
        Player expected = new BasedOnPreviousSpellBowlerChooser().choose(bowling, innings.getOvers(),
                innings.getMaxOversPerBowler(), MatchStage.NO_MATCH, innings.battersAtTheCrease());

        assertEquals(expected, new RulebookCaptain().chooseBowler(innings, MatchStage.NO_MATCH));
    }

    @Test
    void choosesTheSameBowlerWhenAskedAgain() {
        // InningsView suggests a bowler and the next over then asks for one, so the two must agree
        Innings innings = innings(batting, bowling, MatchType.TEST).overs(25).inProgress().build();
        RulebookCaptain captain = new RulebookCaptain();

        assertEquals(captain.chooseBowler(innings, MatchStage.NO_MATCH), captain.chooseBowler(innings, MatchStage.NO_MATCH));
    }

    @Test
    void asksItsChooserWithTheInningsAsTheCaptainSeesIt() {
        Innings innings = innings(batting, bowling, MatchType.FIFTY_OVER).overs(3).inProgress().build();
        List<Object> asked = new ArrayList<>();
        RulebookCaptain captain = new RulebookCaptain((team, overs, maxOversPerBowler, stage, batters) -> {
            asked.addAll(List.of(team, overs, maxOversPerBowler, stage, batters));
            return team.players().getLast();
        }, _ -> ATTACK);

        assertEquals(bowling.players().getLast(), captain.chooseBowler(innings, MatchStage.NO_MATCH));
        assertEquals(List.of(bowling, innings.getOvers(), innings.getMaxOversPerBowler(), MatchStage.NO_MATCH,
                innings.battersAtTheCrease()), asked);
    }

    @Test
    void tellsEveryBatterOnTheSideHowToPlay() {
        Innings innings = innings(batting, bowling, MatchType.FIFTY_OVER).inProgress().build();

        new RulebookCaptain(new BasedOnPreviousSpellBowlerChooser(), _ -> ATTACK).instructBatters(innings);

        batting.players().forEach(batter -> assertEquals(ATTACK, innings.getAggression(batter), batter.name()));
    }
}
