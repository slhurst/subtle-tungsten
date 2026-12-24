package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldRestrictions;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.List;
import java.util.Optional;

/**
 * What a fielding captain has seen of a batter's {@linkplain ShotKind unorthodox shots}, and where a fielder must go for
 * them. It reads only the last few overs of the scorecard and draws nothing, so it's the same whenever it's asked.
 *
 * @param batter     who has been playing it
 * @param shot       what they've been playing
 * @param zone       where it's been going
 * @param boundaries how many of them went to the rope or over it
 */
public record UnorthodoxThreat(Player batter, ShotKind shot, Zone zone, int boundaries) {

    /** How many overs back a captain remembers. */
    static final int REMEMBERED_OVERS = 8;

    /** How many of a batter's shots to one place, short of a boundary, it takes for a captain to do something. */
    static final int NOTICED = 2;

    /**
     * Whom fielders are brought from, in the order a captain would miss them least: a slip first, as nobody edges the
     * shot this is for, and then whoever is square on the other side or straight, where there are others near.
     */
    private static final List<Position> SPARED = List.of(Position.THIRD_SLIP, Position.SECOND_SLIP, Position.GULLY,
            Position.FIRST_SLIP, Position.EXTRA_COVER, Position.SQUARE_LEG, Position.MIDWICKET, Position.MID_OFF,
            Position.COVER, Position.MID_ON);

    /** Fielders on the rope who can come up to let another go back, with where each comes up to. */
    private static final List<List<Position>> BROUGHT_UP = List.of(
            List.of(Position.LONG_OFF, Position.MID_OFF), List.of(Position.LONG_ON, Position.MID_ON),
            List.of(Position.DEEP_COVER, Position.COVER), List.of(Position.DEEP_POINT, Position.POINT),
            List.of(Position.DEEP_SQUARE_LEG, Position.SQUARE_LEG));

    /**
     * @param current the over about to be bowled or in progress
     * @param batter  a batter at the crease
     * @return the batter's likeliest unorthodox shot to this bowler, if they've played it enough to be noticed: two of
     * them to the same place, or one for a boundary. A ramp only threatens a pace bowler and the others a spinner
     */
    public static Optional<UnorthodoxThreat> of(Innings innings, PartOver current, Player batter) {
        boolean spin = current.bowler().bowlingAttributes().style().isSpin();
        Tally tally = new Tally(batter, spin);
        List<Over> overs = innings.getOvers();
        for (int i = Math.max(0, overs.size() - REMEMBERED_OVERS); i < overs.size(); i++) {
            tally.add(overs.get(i).ballResults());
        }
        tally.add(current.balls());
        return tally.threat();
    }

    private static final class Tally {
        private static final Zone[] ZONES = Zone.values();

        private final Player batter;
        private final boolean spin;
        private final int[] played = new int[ZONES.length];
        private final int[] boundaries = new int[ZONES.length];
        private final ShotKind[] shots = new ShotKind[ZONES.length];

        Tally(Player batter, boolean spin) {
            this.batter = batter;
            this.spin = spin;
        }

        void add(List<BallResult> balls) {
            for (BallResult ball : balls) {
                Shot shot = ball.shot();
                // Behind the keeper's shoulders is in no zone, and is an edge rather than the shot
                if (shot == null || shot.kind() == ShotKind.ORTHODOX || shot.nowhere() || Math.abs(shot.angle()) > 164
                        || (shot.kind() == ShotKind.RAMP) == spin || !batter.equals(ball.batter())) {
                    continue;
                }
                int zone = Zone.at(shot.angle()).ordinal();
                played[zone]++;
                shots[zone] = shot.kind();
                if (ball.batterRuns() >= 4) {
                    boundaries[zone]++;
                }
            }
        }

        Optional<UnorthodoxThreat> threat() {
            int most = -1;
            for (int i = 0; i < ZONES.length; i++) {
                if ((played[i] >= NOTICED || boundaries[i] > 0)
                        && (most < 0 || weight(i) > weight(most))) {
                    most = i;
                }
            }
            return most < 0 ? Optional.empty()
                    : Optional.of(new UnorthodoxThreat(batter, shots[most], ZONES[most], boundaries[most]));
        }

        private int weight(int zone) {
            return played[zone] + 2 * boundaries[zone];
        }
    }

    /**
     * Guards the zone, if it can be done within the restrictions: a fielder is brought into the ring there if nobody
     * covers it, and one in the ring who has been beaten to the rope goes back to it, somebody else coming up if there
     * are as many out as may be.
     *
     * @return the field with whoever was moved, or the same field if the zone is guarded already or can't be
     */
    Field guard(Field field, MatchType type, InningsPhase phase) {
        Position ring = ring(zone);
        Position deep = deep(zone);
        if (ring == null || deep == null || field.count(zone, Depth.DEEP) > 0) {
            return field;
        }
        if (field.count(zone, Depth.RING) == 0) {
            for (Position spared : SPARED) {
                if (field.has(spared)) {
                    Field moved = field.move(spared, ring);
                    if (legal(moved, type, phase)) {
                        return moved;
                    }
                }
            }
            return field;
        }
        if (boundaries == 0 || !field.has(ring)) {
            return field;
        }
        Field back = field.move(ring, deep);
        if (legal(back, type, phase)) {
            return back;
        }
        for (List<Position> up : BROUGHT_UP) {
            if (back.has(up.getFirst()) && !back.has(up.getLast()) && up.getFirst() != deep) {
                Field moved = back.move(up.getFirst(), up.getLast());
                if (legal(moved, type, phase)) {
                    return moved;
                }
            }
        }
        return field;
    }

    private static boolean legal(Field field, MatchType type, InningsPhase phase) {
        return FieldRestrictions.check(field, type, phase).isEmpty();
    }

    /**
     * @return where a fielder saves one there, or {@code null} if it isn't somewhere these shots go
     */
    private static Position ring(Zone zone) {
        return switch (zone) {
            case FINE_LEG -> Position.SHORT_FINE_LEG;
            case THIRD_MAN -> Position.SHORT_THIRD_MAN;
            case POINT -> Position.POINT;
            case COVER -> Position.COVER;
            default -> null;
        };
    }

    private static Position deep(Zone zone) {
        return switch (zone) {
            case FINE_LEG -> Position.LONG_LEG;
            case THIRD_MAN -> Position.DEEP_THIRD_MAN;
            case POINT -> Position.DEEP_POINT;
            case COVER -> Position.DEEP_COVER;
            default -> null;
        };
    }

    /**
     * @return what the batter has been doing, to follow their name
     */
    public String description() {
        return "looking for the " + shot.label(zone == Zone.FINE_LEG)
                + (boundaries > 0 ? " again, having found the rope with it" : "");
    }
}
