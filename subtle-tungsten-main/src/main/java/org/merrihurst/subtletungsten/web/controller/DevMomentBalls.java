package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CueKind;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript;
import org.merrihurst.subtletungsten.engine.FieldPlacement;
import org.merrihurst.subtletungsten.engine.moment.Moment;
import org.merrihurst.subtletungsten.engine.moment.MomentBall;
import org.merrihurst.subtletungsten.engine.moment.MomentDirector;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.RetiredHurt;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.IntStream;

/**
 * The made-up balls of the development page, one of each kind worth looking at. The real director scripts them, so what
 * the page shows is what a match would send.
 */
final class DevMomentBalls {

    private static final Field FIELD = Field.of(Position.FIRST_SLIP, Position.SECOND_SLIP, Position.GULLY,
            Position.POINT, Position.COVER, Position.MID_OFF, Position.MID_ON, Position.MIDWICKET, Position.LONG_LEG);

    /** The fields with somebody under the ball in the deep, for the kinds that need one. */
    private static final Map<String, Field> FIELDS = Map.of("caughtDeep", withoutLongLeg(Position.DEEP_MIDWICKET),
            "six", withoutLongLeg(Position.LONG_ON));

    private static final int RATING = 60;
    private static final int BOUNDARY_M = 64;

    /** How many balls are tried to find one whose numbers make a run out a direct hit, or not one. */
    private static final int TRIES = 12;

    /**
     * Who is in a made-up ball.
     */
    private record Setup(Player striker, Player bowler, Team side, Field field) {

        Player keeper() {
            return side.wicketkeeper();
        }

        Player at(Position position) {
            return placement().players().get(position);
        }

        FieldPlacement placement() {
            return FieldPlacement.of(field, side, bowler);
        }

        /** A good-length ball outside off stump that moves a little. */
        Trajectory channel() {
            PitchSpot landed = PitchSpot.forBatter(bowler.bowlingAttributes().style().isSpin() ? 4 : 7, 20,
                    striker.battingAttributes().hand());
            return new Trajectory(Angle.OVER_THE_WICKET, landed, landed, 6, -3, Bounce.TRUE);
        }

        /**
         * A ball that comes back in off the pitch.
         *
         * @param fromStumpsM how far short of the stumps it lands
         * @param offsideCm how far outside the middle stump it lands, towards the off side
         * @param inCm      how far it then moves towards the leg side
         * @param bounce    whether it does what its length promised
         */
        Trajectory in(double fromStumpsM, double offsideCm, double inCm, Bounce bounce) {
            BattingHand hand = striker.battingAttributes().hand();
            PitchSpot landed = PitchSpot.forBatter(fromStumpsM, offsideCm, hand);
            return new Trajectory(Angle.OVER_THE_WICKET, landed, landed, 0, hand == BattingHand.LEFT ? -inCm : inCm,
                    bounce);
        }

        /** An appeal for LBW that was reviewed. */
        Made lbwReview(boolean givenOut, boolean out, int doubt, Trajectory trajectory) {
            return review(new Appeal(WicketType.LBW, null, givenOut, out, doubt, reviewed(givenOut, out)), trajectory);
        }

        Made review(Appeal appeal, Trajectory trajectory) {
            return new Made(new BallResult(0, false, striker, null).withTrajectory(trajectory).withShot(NOWHERE)
                    .withAppeal(appeal));
        }

        BallResult ball(int runs, WicketType wicket, Player fielder, Shot shot) {
            return new BallResult(runs, wicket != null, striker, wicket, fielder, null).withTrajectory(channel())
                    .withShot(shot);
        }

        BallResult runOut(int completed, boolean nonStrikerOut, Player fielder) {
            return BallResult.runOut(completed, striker, nonStrikerOut).withFielder(fielder)
                    .withTrajectory(channel()).withShot(new Shot(-55, 38, false, Position.MIDWICKET));
        }

        BallResult missed(WicketType type, Player fielder, Shot shot) {
            return BallResult.missedChance(striker, new MissedChance(type, fielder)).withTrajectory(channel())
                    .withShot(shot);
        }
    }

    /**
     * @param result      what happened off the ball
     * @param celebration what it's the occasion for
     * @param directHit   for a run out, whether the throw hits; {@code null} when it doesn't matter
     */
    private record Made(BallResult result, Moment.Celebration celebration, Boolean directHit) {

        Made(BallResult result) {
            this(result, Moment.Celebration.NONE, null);
        }
    }

    private static final Shot PUSHED = new Shot(-55, 38, false, Position.MIDWICKET);
    private static final Shot NOWHERE = Shot.NOWHERE;

    private static final Map<String, Function<Setup, Made>> KINDS = kinds();

    private DevMomentBalls() {
    }

    private static Map<String, Function<Setup, Made>> kinds() {
        Map<String, Function<Setup, Made>> kinds = new LinkedHashMap<>();
        kinds.put("bowled", s -> new Made(s.ball(0, WicketType.BOWLED, null, NOWHERE)
                .withTrajectory(s.in(5.5, 22, 16, Bounce.TRUE))));
        kinds.put("lbw", s -> new Made(s.ball(0, WicketType.LBW, null, NOWHERE)
                .withTrajectory(s.in(4.5, 15, 12, Bounce.TRUE))));
        kinds.put("caughtSlip", s -> new Made(s.ball(0, WicketType.CAUGHT, s.at(Position.SECOND_SLIP),
                new Shot(Position.SECOND_SLIP.angle(), 27, true, Position.SECOND_SLIP))));
        kinds.put("caughtDeep", s -> new Made(s.ball(0, WicketType.CAUGHT, s.at(Position.DEEP_MIDWICKET),
                new Shot(-50, 88, true, Position.DEEP_MIDWICKET))));
        kinds.put("caughtBehind", s -> new Made(s.ball(0, WicketType.CAUGHT, s.keeper(),
                new Shot(174, 20, true, null))));
        kinds.put("four", s -> new Made(s.ball(4, null, null, new Shot(76, 100, false, null))));
        kinds.put("six", s -> new Made(s.ball(6, null, null, new Shot(-18, 118, true, null))));
        // The ball-tracking tells whatever story gives the verdict, so each ball is one that leaves it only this one
        kinds.put("reviewOut", s -> s.lbwReview(true, true, 30, s.in(4.5, 25, 20, Bounce.TRUE)));
        kinds.put("reviewOverturned", s -> s.lbwReview(false, true, 80, s.in(4.5, 2, 0, Bounce.TRUE)));
        kinds.put("reviewLeg", s -> s.lbwReview(true, false, 80, s.in(4.5, -20, -15, Bounce.TRUE)));
        kinds.put("reviewOff", s -> s.lbwReview(true, false, 80, s.in(4.5, 60, 40, Bounce.TRUE)));
        kinds.put("reviewMissing", s -> s.lbwReview(true, false, 80, s.in(7.5, 3, 1, Bounce.STEEP)));
        kinds.put("reviewCall", s -> s.lbwReview(false, false, 80, s.in(4.5, 5, 2, Bounce.TRUE)));
        kinds.put("reviewCatch", s -> s.review(new Appeal(WicketType.CAUGHT, s.keeper(), false, true, 80,
                reviewed(false, true)), s.channel()));
        kinds.put("stumped", s -> new Made(s.ball(0, WicketType.STUMPED, s.keeper(), NOWHERE)));
        kinds.put("missedStumping", s -> new Made(s.missed(WicketType.STUMPED, s.keeper(), NOWHERE)));
        kinds.put("runOut", s -> new Made(s.runOut(0, false, s.at(Position.MIDWICKET)),
                Moment.Celebration.NONE, false));
        kinds.put("runOutDirect", s -> new Made(s.runOut(0, true, s.at(Position.MIDWICKET)),
                Moment.Celebration.NONE, true));
        kinds.put("runOutSecond", s -> new Made(s.runOut(1, false, s.keeper())));
        // Out by the long field's throw, going for a third
        kinds.put("runOutThird", s -> new Made(BallResult.runOut(2, s.striker(), false).withFielder(s.keeper())
                .withTrajectory(s.channel()).withShot(new Shot(60, 75, false, null))));
        kinds.put("dropped", s -> new Made(s.missed(WicketType.CAUGHT, s.at(Position.COVER),
                new Shot(Position.COVER.angle() + 1, 38, true, Position.COVER))));
        kinds.put("droppedSlip", s -> new Made(s.missed(WicketType.CAUGHT, s.at(Position.SECOND_SLIP),
                new Shot(Position.SECOND_SLIP.angle(), 27, true, Position.SECOND_SLIP))));
        kinds.put("hitWicket", s -> new Made(s.ball(0, WicketType.HIT_WICKET, null, NOWHERE)));
        kinds.put("fifty", s -> new Made(s.ball(1, null, null, PUSHED), Moment.Celebration.BATTING_MILESTONE, null));
        kinds.put("hundred", s -> new Made(s.ball(4, null, null, new Shot(70, 100, false, null)),
                Moment.Celebration.BATTING_MILESTONE, null));
        kinds.put("fiveFor", s -> new Made(s.ball(0, WicketType.BOWLED, null, NOWHERE),
                Moment.Celebration.BOWLING_MILESTONE, null));
        kinds.put("winningRuns", s -> new Made(s.ball(2, null, null, new Shot(60, 70, false, null)),
                Moment.Celebration.BATTING_WIN, null));
        kinds.put("finalWicket", s -> new Made(s.ball(0, WicketType.CAUGHT, s.at(Position.COVER),
                new Shot(Position.COVER.angle() + 1, 38, true, Position.COVER)), Moment.Celebration.FIELDING_WIN,
                null));
        kinds.put("ramp", s -> new Made(s.ball(4, null, null, new Shot(140, 100, true, null, ShotKind.RAMP))));
        kinds.put("reverseSweep", s -> new Made(s.ball(4, null, null,
                new Shot(118, 100, false, null, ShotKind.REVERSE_SWEEP))));
        kinds.put("switchHit", s -> new Made(s.ball(6, null, null,
                new Shot(72, 118, true, null, ShotKind.SWITCH_HIT))));
        kinds.put("noBall", s -> new Made(BallResult.extra(Extra.NO_BALL, 5, s.striker())
                .withTrajectory(s.channel()).withShot(new Shot(70, 100, false, null))));
        // A ball that hurts the batter: in the ribs, on the helmet for a concussion, and on the gloves of one who
        // hit it, with the run still to be run
        kinds.put("hitOnBody", s -> new Made(s.ball(0, null, null, NOWHERE)
                .withTrajectory(s.in(9, 5, 10, Bounce.STEEP)).withRetired(new RetiredHurt(RetiredHurt.Injury.KNOCK))));
        kinds.put("hitOnHead", s -> new Made(s.ball(0, null, null, NOWHERE)
                .withTrajectory(s.in(10, 5, 8, Bounce.STEEP))
                .withRetired(new RetiredHurt(RetiredHurt.Injury.CONCUSSION))));
        kinds.put("hitOnGlove", s -> new Made(s.ball(1, null, null, PUSHED)
                .withRetired(new RetiredHurt(RetiredHurt.Injury.SERIOUS))));
        return kinds;
    }

    private static Field withoutLongLeg(Position instead) {
        return Field.of(Position.FIRST_SLIP, Position.SECOND_SLIP, Position.GULLY, Position.POINT, Position.COVER,
                Position.MID_OFF, Position.MID_ON, Position.MIDWICKET, instead);
    }

    private static Appeal.Status reviewed(boolean givenOut, boolean out) {
        return givenOut == out ? Appeal.Status.UPHELD : Appeal.Status.OVERTURNED;
    }

    /**
     * @return the kinds of ball there are, by the names the page asks for them by
     */
    static List<String> names() {
        return List.copyOf(KINDS.keySet());
    }

    /**
     * @return the director's script of a made-up ball of that kind, or empty if there's no such kind
     */
    static Optional<MomentScript> script(String kind, BattingHand hand, BowlingArm arm, BowlingStyle style) {
        return script(kind, hand, arm, style, Category.MEN);
    }

    /**
     * As {@link #script(String, BattingHand, BowlingArm, BowlingStyle)}, in the category's game: a woman bowls at a
     * woman's speed, inside the rope brought in for her.
     */
    static Optional<MomentScript> script(String kind, BattingHand hand, BowlingArm arm, BowlingStyle style,
                                         Category category) {
        return script(kind, hand, arm, style, category, "Bowler");
    }

    /**
     * As {@link #script(String, BattingHand, BowlingArm, BowlingStyle, Category)}, bowled by someone of that name,
     * whose action is their own.
     */
    static Optional<MomentScript> script(String kind, BattingHand hand, BowlingArm arm, BowlingStyle style,
                                         Category category, String name) {
        Function<Setup, Made> maker = KINDS.get(kind);
        if (maker == null) {
            return Optional.empty();
        }
        boolean women = category == Category.WOMEN;
        BowlingAttributes bowling = new BowlingAttributes(RATING, arm, style);
        Player bowler = new Player(name, new BattingAttributes(RATING),
                women ? bowling.atWomensSpeed() : bowling);
        Boundary rope = women ? Boundary.round(BOUNDARY_M).forWomen() : Boundary.round(BOUNDARY_M);
        List<Player> fielders = new ArrayList<>(IntStream.rangeClosed(1, 10)
                .mapToObj(i -> new Player("Fielder " + i, new BattingAttributes(RATING), new BowlingAttributes(RATING),
                        i == 1)).toList());
        fielders.add(bowler);
        Setup setup = new Setup(new Player("Striker", new BattingAttributes(RATING, hand),
                new BowlingAttributes(RATING)), bowler, new Team(fielders, "Fielders", 1, fielders.getFirst()),
                FIELDS.getOrDefault(kind, FIELD));
        Made made = maker.apply(setup);
        Optional<MomentScript> script = Optional.empty();
        // What the engine doesn't model is made up from the ball's numbers, so another ball is another throw
        for (int delivery = 1; delivery <= TRIES; delivery++) {
            script = MomentDirector.script(new MomentBall(made.result(), bowler, setup.keeper(),
                    setup.placement(), End.A, rope, 1, 1, 1, delivery, made.celebration(),
                    category));
            boolean hit = script.orElseThrow().cues().stream()
                    .anyMatch(cue -> cue.kind() == CueKind.STUMPS && cue.actor() == null);
            if (made.directHit() == null || made.directHit() == hit) {
                break;
            }
        }
        return script;
    }
}
