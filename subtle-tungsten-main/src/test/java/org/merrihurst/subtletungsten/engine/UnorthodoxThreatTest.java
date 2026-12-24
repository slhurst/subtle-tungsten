package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldRestrictions;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures.innings;

class UnorthodoxThreatTest {

    private static final int OLD_BALL = 50;

    private final Team batting = Teams.numbered("Bat", 1, "Bat", (i, b) -> b.bowling(40 + i).keeper(i == 1));
    private final Team bowling = Teams.numbered("Bowl", 2, "Bowl", (i, b) -> b.bowling(40 + i).keeper(i == 1));
    private final Player seamer = bowler(BowlingStyle.FAST);
    private final Player spinner = bowler(BowlingStyle.FINGER_SPIN);
    private final Player striker = Players.named("Ramper").batting(80).bowling(20).build();

    private static Player bowler(BowlingStyle style) {
        return Players.named(style.name()).batting(20).bowling(60, BowlingArm.RIGHT, style).build();
    }

    private Innings after(MatchType type, int overs) {
        return innings(batting, bowling, type).overs(overs).inProgress().build();
    }

    private BallResult played(int runs, ShotKind kind, int angle) {
        return new BallResult(runs, false, striker, null).withShot(new Shot(angle, 60, true, null, kind));
    }

    private PartOver over(Innings innings, Player bowler, BallResult... balls) {
        return new PartOver(bowler, ImmutableList.copyOf(balls), striker, innings.nextNonStriker());
    }

    private Optional<UnorthodoxThreat> threat(Player bowler, BallResult... balls) {
        Innings innings = after(MatchType.TWENTY_OVER, 10);
        return UnorthodoxThreat.of(innings, over(innings, bowler, balls), striker);
    }

    @Test
    void oneForFourOrTwoToTheSamePlaceIsNoticed() {
        assertEquals(Optional.of(new UnorthodoxThreat(striker, ShotKind.RAMP, Zone.FINE_LEG, 1)),
                threat(seamer, played(4, ShotKind.RAMP, -140)));
        assertEquals(Optional.empty(), threat(seamer, played(1, ShotKind.RAMP, -140)));
        assertEquals(Optional.empty(), threat(seamer, played(1, ShotKind.RAMP, -140), played(1, ShotKind.RAMP, 140)));
        assertEquals(Optional.of(new UnorthodoxThreat(striker, ShotKind.RAMP, Zone.THIRD_MAN, 0)),
                threat(seamer, played(1, ShotKind.RAMP, 140), played(1, ShotKind.RAMP, 150)));
    }

    @Test
    void aSpinnerIsNotRampedNorASeamerSwept() {
        assertEquals(Optional.empty(), threat(spinner, played(4, ShotKind.RAMP, -140)));
        assertEquals(Optional.empty(), threat(seamer, played(4, ShotKind.REVERSE_SWEEP, 140)));
        assertTrue(threat(spinner, played(4, ShotKind.REVERSE_SWEEP, 140)).isPresent());
    }

    @Test
    void orthodoxShotsMissesAndEdgesAreNoThreat() {
        assertEquals(Optional.empty(), threat(seamer, played(4, ShotKind.ORTHODOX, -140),
                played(4, ShotKind.RAMP, 175),
                new BallResult(0, false, striker, null).withShot(Shot.NOWHERE.with(ShotKind.RAMP)),
                new BallResult(4, false, striker, null)));
    }

    @Test
    void anotherBattersShotsAreNotTheirs() {
        Innings innings = after(MatchType.TWENTY_OVER, 10);
        assertEquals(Optional.empty(), UnorthodoxThreat.of(innings, over(innings, seamer,
                played(4, ShotKind.RAMP, -140)), innings.nextNonStriker()));
    }

    @Test
    void aFielderIsBroughtInWhereNobodyStandsAndSentBackOnceBeaten() {
        UnorthodoxThreat ramp = new UnorthodoxThreat(striker, ShotKind.RAMP, Zone.THIRD_MAN, 0);
        Field open = Field.of(Position.FIRST_SLIP, Position.POINT, Position.COVER, Position.MID_OFF, Position.MID_ON,
                Position.MIDWICKET, Position.LONG_LEG, Position.LONG_ON, Position.DEEP_COVER);
        Field guarded = ramp.guard(open, MatchType.TWENTY_OVER, InningsPhase.MIDDLE_OVERS);
        assertEquals(open.move(Position.FIRST_SLIP, Position.SHORT_THIRD_MAN), guarded);
        assertEquals(guarded, ramp.guard(guarded, MatchType.TWENTY_OVER, InningsPhase.MIDDLE_OVERS),
                "two that went for singles don't send the fielder back");

        UnorthodoxThreat beaten = new UnorthodoxThreat(striker, ShotKind.RAMP, Zone.THIRD_MAN, 1);
        Field back = beaten.guard(guarded, MatchType.TWENTY_OVER, InningsPhase.MIDDLE_OVERS);
        assertTrue(back.has(Position.DEEP_THIRD_MAN));
        assertEquals(back, beaten.guard(back, MatchType.TWENTY_OVER, InningsPhase.MIDDLE_OVERS));
    }

    @Test
    void someoneComesUpWhenAsManyAreOutAsMayBe() {
        UnorthodoxThreat beaten = new UnorthodoxThreat(striker, ShotKind.RAMP, Zone.THIRD_MAN, 1);
        Field full = Field.of(Position.SHORT_THIRD_MAN, Position.POINT, Position.COVER, Position.MIDWICKET,
                Position.LONG_LEG, Position.LONG_ON, Position.LONG_OFF, Position.DEEP_COVER, Position.DEEP_MIDWICKET);
        Field moved = beaten.guard(full, MatchType.TWENTY_OVER, InningsPhase.DEATH_OVERS);
        assertEquals(full.move(Position.SHORT_THIRD_MAN, Position.DEEP_THIRD_MAN)
                .move(Position.LONG_OFF, Position.MID_OFF), moved);
    }

    @Test
    void everyGuardedFieldIsAllowedAndNoLessGuarded() {
        MatchType type = MatchType.TWENTY_OVER;
        for (InningsPhase phase : List.of(InningsPhase.POWERPLAY, InningsPhase.MIDDLE_OVERS, InningsPhase.DEATH_OVERS)) {
            for (FieldPreset preset : FieldPreset.values()) {
                for (BowlingStyle style : BowlingStyle.values()) {
                    if (!preset.suits(type, phase, style)) {
                        continue;
                    }
                    Field field = preset.field(phase, style);
                    for (Zone zone : Zone.values()) {
                        for (int boundaries : new int[]{0, 2}) {
                            Field guarded = new UnorthodoxThreat(striker, ShotKind.RAMP, zone, boundaries)
                                    .guard(field, type, phase);
                            assertTrue(FieldRestrictions.check(guarded, type, phase).isEmpty(), preset + " " + zone);
                            assertTrue(guarded.count(zone, Depth.RING) + guarded.count(zone, Depth.DEEP)
                                    >= Math.min(1, field.count(zone, Depth.RING) + field.count(zone, Depth.DEEP)));
                        }
                    }
                }
            }
        }
    }

    @Test
    void theCaptainGuardsAgainstItOnlyInALimitedOversMatchAndOnlyIfTheySeeIt() {
        BallResult[] swept = {played(4, ShotKind.REVERSE_SWEEP, 145),
                played(4, ShotKind.REVERSE_SWEEP, 145)};
        Innings t20 = after(MatchType.TWENTY_OVER, 10);
        PartOver sweeping = over(t20, spinner, swept);
        PartOver not = over(t20, spinner, played(4, ShotKind.ORTHODOX, 145), played(4, ShotKind.ORTHODOX, 145));
        Field guarded = FieldChooser.choose(t20, sweeping, MatchStage.NO_MATCH, OLD_BALL).field();
        Field unguarded = FieldChooser.choose(t20, not, MatchStage.NO_MATCH, OLD_BALL).field();
        assertNotEquals(unguarded, guarded);
        assertTrue(Stream.of(Depth.RING, Depth.DEEP).anyMatch(depth ->
                guarded.count(Zone.THIRD_MAN, depth) > unguarded.count(Zone.THIRD_MAN, depth)));
        assertEquals(FieldChooser.standard(t20, not, MatchStage.NO_MATCH),
                FieldChooser.standard(t20, sweeping, MatchStage.NO_MATCH));

        Innings test = after(MatchType.TEST, 40);
        assertEquals(FieldChooser.choose(test, over(test, seamer, played(4, ShotKind.ORTHODOX, 145)),
                        MatchStage.NO_MATCH, OLD_BALL),
                FieldChooser.choose(test, over(test, seamer, played(4, ShotKind.RAMP, 145)), MatchStage.NO_MATCH,
                        OLD_BALL));
    }

    @Test
    void itSaysWhatTheBatterHasBeenDoing() {
        assertEquals("looking for the scoop",
                new UnorthodoxThreat(striker, ShotKind.RAMP, Zone.FINE_LEG, 0).description());
        assertEquals("looking for the reverse sweep again, having found the rope with it",
                new UnorthodoxThreat(striker, ShotKind.REVERSE_SWEEP, Zone.POINT, 2).description());
    }
}
