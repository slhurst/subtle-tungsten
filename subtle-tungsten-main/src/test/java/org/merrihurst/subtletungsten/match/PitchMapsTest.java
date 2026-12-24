package org.merrihurst.subtletungsten.match;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.api.dto.toclient.PitchMap;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PitchMapsTest {

    private final Team you = team("You", 1);
    private final Team them = team("Them", 2);
    private final PitchSpot spot = new PitchSpot(6, -20);
    private final PitchSurface surface = new PitchSurface(PitchType.BALANCED, List.of(
            new PitchFeature.Crack(End.A, new PitchArea(spot, 1, 10)),
            new PitchFeature.LowPatch(End.B, new PitchArea(spot, 1, 20))));

    private static Team team(String name, long id) {
        return Teams.numbered(name, id, name, (i, b) -> b.keeper(i == 2));
    }

    private Match match(Innings innings) {
        return new Match(1, ImmutableList.of(innings), you, them, MatchType.TEST, null, MatchWeather.NEUTRAL, surface);
    }

    private Innings bowled(int overs) {
        return bowled(overs, Bounce.TRUE);
    }

    private Innings bowled(int overs, Bounce bounce) {
        Innings innings = new Innings(them, you, _ -> false, MatchType.TEST);
        BallResult ball = new BallResult(0, false, you.players().get(0), null)
                .withNonStriker(you.players().get(1))
                .withTrajectory(new Trajectory(Angle.OVER_THE_WICKET, spot, spot, 0, 0, bounce));
        for (int i = 0; i < overs; i++) {
            innings.addOver(new Over(them.players().get(2), ImmutableList.copyOf(Collections.nCopies(6, ball)),
                    you.players().get(1), you.players().get(0)));
        }
        return innings;
    }

    @Test
    void anUnusedPitchShowsNothingAsItsCracksAreClosed() {
        assertEquals(new PitchMap(End.B, List.of()), PitchMaps.of(match(bowled(0))));
    }

    @Test
    void aWornPitchShowsItsCracksAndRoughButNotItsLowPatches() {
        PitchMap map = PitchMaps.of(match(bowled(150)));

        // The 150th over was bowled from end B
        assertEquals(End.A, map.facing());
        assertEquals(List.of(PitchMap.Kind.CRACK, PitchMap.Kind.ROUGH, PitchMap.Kind.ROUGH),
                map.marks().stream().map(PitchMap.Mark::kind).toList());
    }

    @Test
    void aLowPatchShowsOnceBallsHaveKeptLowOnIt() {
        PitchMap map = PitchMaps.of(match(bowled(2, Bounce.KEPT_LOW)));

        assertEquals(List.of(PitchMap.Kind.LOW_PATCH), map.marks().stream().map(PitchMap.Mark::kind).toList());
    }

    @Test
    void everyLengthHasItsOwnWords() {
        List<String> words = java.util.Arrays.stream(org.merrihurst.subtletungsten.model.pitch.Length.values())
                .map(InningsView::lengthInWords).toList();
        assertEquals(List.of("full toss", "yorker", "full", "good length", "back of a length", "short"), words,
                "the words pitchMap.js lists, in the same order");
    }

    @Test
    void eachBallSaysWhereItLandedAndAtWhichEnd() {
        MatchState.Landing landing = InningsView.replayBalls(match(bowled(2))).getFirst().landing();

        assertEquals(new MatchState.Landing(End.A, 6, -20, Bounce.TRUE, landing.length(), null), landing);
        assertTrue(List.of("full", "good length", "back of a length").contains(landing.length()), landing.length());
    }

    @Test
    void aBallThatWasntTheStockBallSaysWhatItWas() {
        Innings innings = new Innings(them, you, _ -> false, MatchType.TEST);
        BallResult ball = new BallResult(0, false, you.players().get(0), null).withNonStriker(you.players().get(1))
                .withTrajectory(new Trajectory(Angle.OVER_THE_WICKET, spot, spot, 0, 0, Bounce.TRUE,
                        new Variation(Variation.Kind.SLOWER_BALL, true)));
        innings.addOver(new Over(them.players().get(2), ImmutableList.copyOf(Collections.nCopies(6, ball)),
                you.players().get(1), you.players().get(0)));

        assertEquals("slower ball", InningsView.replayBalls(match(innings)).getFirst().landing().variation());
    }
}
