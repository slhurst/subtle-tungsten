// Who does what on the 3D stage (moments3d.js), and when: each figure posed from its track and the script's cues.

import { STUMPS_Z, CREASE_Z, clamp, smooth, settle, bump, lerp, lerp3, add3, unit3, turn } from "./sums.js";
import { along, eased, moving, moveOf, strideAt, ballAt, betweenTheWickets } from "./script.js";
import { BODY, onBody, strike, seenBy, fromFigure, holdHelmet } from "./figures.js";
import { STAND, pose, mix, mixParts, flow, stepping, swung, keyed, running, walking, sidestepping, READY, CLOSE,
    CROUCHED,
    OFFICIATING, APPEALING, T_SIGN, T_SIGN_WITH_BAT, FINGER_UP, ARMS_CROSSED, reviewing, DESPAIRING, HOLDING_UP,
    THROWN, stooping, BALL_IN_HAND, DRAWN_BACK, STRETCHING, cheering, catching, caughtFrom, STANCE, BACKLIFT, AT_EASE,
    CARRYING, SALUTING, ACKNOWLEDGING, switched, switchedAcross, turningRound, stroke, struck, hurting }
    from "./poses.js";

// ---- Who does what, and when ----

// Stands a figure where its track has it, eased into and out of each change of pace, facing the way it is going, or
// the given way when it's standing. One who turns less than all the way to where they are going (turns) goes there
// sideways or backwards by as much. It gives back how the figure is moving
export function place(figure, track, t, rest, turnsAt, turns) {
    const where = eased(track, t);
    const motion = moving(track, t);
    const going = smooth(turnsAt, turnsAt + 1.6, motion.speed) * (turns === undefined ? 1 : turns);
    figure.heading = going > 0 ? rest + turn(rest, Math.atan2(motion.x, motion.z)) * going : rest;
    figure.root.position.set(where.x, where.y, where.z);
    figure.root.rotation.y = figure.heading;
    figure.root.scale.set(figure.mirror * figure.size, figure.size, figure.size);
    // The way it is going as the figure sees it, to its left and in front of it
    const cos = Math.cos(figure.heading);
    const sin = Math.sin(figure.heading);
    const speed = motion.speed || 1;
    return { where: where, speed: motion.speed, gone: where.gone, strides: where.strides,
        way: [(motion.x * cos - motion.z * sin) * figure.mirror / speed, (motion.x * sin + motion.z * cos) / speed] };
}

// The legs and arms of a figure going as its track has it, at any pace from a walk to a run, by how much of a runner it
// is. Each foot comes down as far in front as a stride at that speed needs, so that it stays near where it lands while
// the body goes over it
export function onTheMove(motion, amount) {
    const reach = (.33 + .155 * (strideAt(motion.speed) - 1.4)) * smooth(0, 1.2, motion.speed);
    return running(motion.strides * 2 * Math.PI, amount, reach);
}

// Where a figure is in movements that everyone makes in their own time, as an angle, from the script's seed
function beatOf(playing, actor) {
    let sum = 0;
    for (let i = 0; i < actor.length; i++) {
        sum = sum * 7 + actor.charCodeAt(i);
    }
    return playing.variety[sum % playing.variety.length] * 2 * Math.PI;
}

// A pose with the breath and the shifting of weight that nobody standing is without. The hands and feet stay where the
// pose has them, so that a ball or a bat is still held where it is
function alive(made, beat, t) {
    const seconds = t / 1000;
    const breath = Math.sin(seconds * 2.4 + beat);
    return Object.assign({}, made, {
        hip: add3(made.hip, [.025 * Math.sin(seconds * 1.3 + beat * 2), -.006 - .006 * breath, 0]),
        lean: made.lean - .018 * breath, look: made.look + .06 * Math.sin(seconds * .9 + beat * 3)
    });
}

// Lifts a figure by its pose's jump, and keeps its shadow on the grass under its hips
export function finish(figure, made) {
    figure.root.position.y += made.lift * figure.size;
    figure.shadow.position.set(made.hip[0], (.02 - figure.root.position.y) / figure.size, made.hip[2]);
    strike(figure, made);
}

// How long the fielders nearest a wicket take to know that it has fallen, when nobody has to ask
const REACTS_MS = 100;

// When the fielding side begins to celebrate a wicket, and where it fell. One that needs no answer from an umpire, a
// catch or a wicket broken that nobody appeals for, is known as it falls, which is before the script has anybody run
// in. Any other is celebrated when the script says, which is once the umpire has answered
function rejoiced(playing) {
    const cues = playing.cues;
    const fell = cues.CATCH || cues.STUMPS;
    if (fell && playing.ball && !cues.APPEAL && !cues.REVIEW && !cues.VERDICT && fell.t < cues.CELEBRATE.t) {
        return { t: fell.t + REACTS_MS, at: along(playing.ball, fell.t) };
    }
    return { t: cues.CELEBRATE.t + 150, at: { x: 0, z: STUMPS_Z } };
}

// How far into celebrating a figure is, which those further from what they are celebrating start a little later, or
// less than nothing before it starts
function celebrating(playing, t, where, fieldingSide) {
    const cue = playing.cues.CELEBRATE;
    if (!cue || playing.wicket !== fieldingSide) {
        return -1;
    }
    if (fieldingSide) {
        const from = rejoiced(playing);
        return t - from.t - Math.hypot(where.x - from.at.x, where.z - from.at.z) * 4;
    }
    return t - cue.t - 150 - Math.hypot(where.x, where.z - STUMPS_Z) * 8;
}

// How much a figure is appealing, which lasts until the answer or a second or two
function appealing(playing, t) {
    const cue = playing.cues.APPEAL;
    if (!cue) {
        return 0;
    }
    const until = playing.cues.FINGER ? playing.cues.FINGER.t + 300 : cue.t + 1600;
    return smooth(cue.t, cue.t + 260, t) * (1 - smooth(until, until + 450, t));
}

// How much everybody has turned from the ball to a batter who has given in to a blow, from not at all to wholly
function tending(playing, t) {
    const cue = playing.cues.HURT;
    return cue ? smooth(cue.t, cue.t + 500, t) : 0;
}

// A pose with what a batter who has been hurt does laid over it, once they give in to it, which whatever they were
// doing gives way to
function hurt(made, playing, t) {
    const cue = playing.cues.HURT;
    const blow = playing.cues.BLOW;
    if (!cue || !blow || t <= cue.t) {
        return made;
    }
    return mix(made, hurting(blow.detail, t - cue.t), smooth(cue.t, cue.t + 700, t));
}

function strideOf(playing) {
    return playing.cast.bowlerPace === "FAST" ? 2.9 : playing.cast.bowlerPace === "SPIN" ? 2 : 2.5;
}

// The script's catch or drop for an actor, if it has one
function catchOf(playing, actor) {
    const cues = playing.cues;
    return cues.CATCH && cues.CATCH.actor === actor ? cues.CATCH : cues.DROP && cues.DROP.actor === actor ? cues.DROP
            : null;
}

// The pose of an appeal so long after it starts: arms up, bouncing and shaken at the umpire
function askingFor(playing, t, beat) {
    const since = Math.max(0, t - playing.cues.APPEAL.t) / 1000;
    const shake = .07 * Math.sin(since * 11 + beat);
    return Object.assign({}, APPEALING, {
        lean: APPEALING.lean + .1 * Math.sin(since * 5.5 + beat), handL: add3(APPEALING.handL, [0, shake, .1]),
        handR: add3(APPEALING.handR, [0, -shake, .1]), lift: .07 * Math.abs(Math.sin(since * 5.5 + beat))
    });
}

// How long before a catch the hands set off for it at the earliest, how soon after the ball is hit a catcher close in
// can have seen it, how late the hands may be left, and how near to where the ball comes down a catcher who has to run
// there must be before the hands go up, in metres
const REACHES_MS = 800;
const SEES_IT_MS = 140;
const LATEST_MS = 240;
const UNDER_IT_M = 1.3;

// When a catcher's hands set off for the ball: once they have seen it and are under it, and in good time for one they
// have been waiting for, but never too late to get there
function reachesAt(playing, cue) {
    const hit = playing.cues.BAT;
    const track = playing.tracks[cue.actor];
    const taken = along(playing.ball, cue.t);
    const latest = cue.t - LATEST_MS;
    for (let when = Math.max(cue.t - REACHES_MS, hit ? hit.t + SEES_IT_MS : -Infinity); when < latest; when += 40) {
        const here = along(track, when);
        if (Math.hypot(here.x - taken.x, here.z - taken.z) < UNDER_IT_M) {
            return when;
        }
    }
    return latest;
}

// A pose with the going to a catch laid over it, when the time for that has come: the hands first and the body after
// them, and once it's taken, the giving with it
function reaching(figure, playing, cue, made, t, speed) {
    const from = reachesAt(playing, cue);
    // A catch that is dropped is let go of at once
    const held = cue.kind === "DROP" ? 1 - smooth(cue.t + 100, cue.t + 500, t) : 1;
    if (t <= from || held <= 0) {
        return made;
    }
    const taking = catching(figure, playing, cue);
    // How far they have stepped back to make room for a ball that comes down on top of them
    const back = clamp(taking.hip[2], -.4, 0) * (1 - diving(figure, playing, cue));
    if (cue.kind === "CATCH" && t > cue.t) {
        // They hold it where they took it, and one who runs off with the ball runs as anyone does
        const holding = stoodBack(HOLDING, back);
        const run = smooth(1.2, 2.4, speed);
        return given(figure, playing, cue, taking, run > 0 ? mix(holding, made, run) : holding, t - cue.t);
    }
    // The hands go first, unless the body has to get out of their way
    return mix(made, flow(made, taking, from, cue.t - 20, t, back > -.1), held);
}

// A pose stood so far back from where it's made
function stoodBack(made, back) {
    const moved = function (place) {
        return [place[0], place[1], place[2] + back];
    };
    return Object.assign({}, made, { hip: moved(made.hip), handL: moved(made.handL), handR: moved(made.handR),
        footL: moved(made.footL), footR: moved(made.footR) });
}

// How far a catcher's hands give with the ball, in metres, and how long one who has dived takes to get up with it
const GIVES_M = .24;
const GETS_UP_MS = 450;

// How much of a dive a catch is, from none to all of one, by how far from the catcher the ball is taken
function diving(figure, playing, cue) {
    const ball = caughtFrom(figure, playing, cue, cue.t);
    return smooth(.9, 1.8, Math.hypot(ball[0], ball[2]));
}

// A catch so long after it's taken, on its way to how the catcher holds it. Nobody stops a ball dead: the hands go on
// the way it was going, quickly at first, the knees take some of it, and then it's brought in to the chest. One taken
// at full stretch is held where it was caught for a moment before the catcher gets up with it
function given(figure, playing, cue, taking, holding, since) {
    const at = caughtFrom(figure, playing, cue, cue.t);
    const before = caughtFrom(figure, playing, cue, cue.t - 60);
    const way = unit3(add3(at, before, -1), [0, -1, 0]);
    const dive = diving(figure, playing, cue);
    const ride = GIVES_M * (1 - dive) * (1 - Math.exp(-since / 90));
    const hands = add3(at, way, ride);
    const rode = Object.assign({}, taking, {
        handR: hands, handL: add3(hands, [.09, -.02, 0]),
        hip: add3(taking.hip, [way[0] * ride * .4, -.06 * (1 - dive) * bump(0, 140, 420, since), way[2] * ride * .4])
    });
    const late = GETS_UP_MS * dive;
    return flow(rode, holding, 110 + late, 440 + late * 2, since, false);
}

// A ball that has been caught, held in both hands at the chest
const HOLDING = pose({
    hip: [0, .88, 0], lean: .1, nod: -.12, handL: [.07, 1.1, .3], handR: [-.03, 1.12, .3],
    footL: [.17, BODY.ankle, .06], footR: [-.17, BODY.ankle, -.08]
});

// How long a catcher holds on to the ball before they celebrate it
const HOLDS_ON_MS = 120;

// A pose with a fist in the air, punched in time with the run, which is how somebody celebrates who is running: the
// legs and the other arm go on running. Whoever has the ball has it in that hand
function punching(made, since, beat, withBall) {
    const right = withBall || Math.sin(beat * 3) > 0;
    const punch = .12 * Math.sin(since / 1000 * 9 + beat);
    const fist = [right ? -.3 : .3, 1.82 + punch, .12 + punch * .5];
    return Object.assign({}, made, right ? { handR: fist } : { handL: fist }, { lean: made.lean - .06, nod: .15 });
}

// A pose with the celebrating of a wicket laid over it: a leap where they stand, or a fist in the air if they are on
// the run. The catcher keeps hold of the ball, and holds it up
function cheered(figure, playing, made, t, where, cue, speed, beat) {
    const caught = cue && cue.kind === "CATCH";
    const since = celebrating(playing, t, where, true)
            - (caught ? HOLDS_ON_MS + GETS_UP_MS * 2 * diving(figure, playing, cue) : 0);
    if (since <= 0) {
        return made;
    }
    const up = cheering(since, beat);
    if (caught) {
        up.handR = lerp3(up.handR, [-.3, 2 + .05 * Math.sin(since / 1000 * 7), .1], smooth(150, 500, since));
    }
    // Running in to the others, the legs are still running
    const run = smooth(1.2, 2.4, speed);
    return mix(made, run > 0 ? mix(up, punching(made, since, beat, caught), run) : up, smooth(0, 180, since));
}

// A pose with the hands gone to a ball that is within reach, low or high, as a throw is taken at the stumps
function gathering(figure, made, ball) {
    const chest = fromFigure(figure, [0, .9, .2]);
    const reach = 1 - smooth(.9, 1.8, Math.hypot(ball.x - chest.x, ball.y - chest.y, ball.z - chest.z));
    if (reach <= 0) {
        return made;
    }
    const hands = seenBy(figure, ball);
    const low = 1 - smooth(.3, .9, hands[1]);
    return mix(made, Object.assign({}, made, {
        handR: add3(hands, [-.04, 0, 0]), handL: lerp3(made.handL, add3(hands, [.06, 0, 0]), low),
        hip: [made.hip[0], clamp(hands[1] + .3, .5, made.hip[1]), made.hip[2]], lean: made.lean + .5 * low
    }), reach);
}

// How long before a ball is picked up a fielder goes down for it, how long they take to come up with it, how long the
// arm takes to be drawn back for a throw, and how long after one the arm is through and the fielder is themselves again
const GOES_DOWN_MS = 340;
const COMES_UP_MS = 380;
const DRAWS_BACK_MS = 280;
const ARM_THROUGH_MS = 110;
const THROWN_FOR_MS = [350, 800];

// Whether a fielder is the one who picks the ball up, and the script's holding of it if so
function heldBy(playing, actor) {
    return playing.held && playing.held.actor === actor && playing.ball ? playing.held : null;
}

// Which way a fielder who picks the ball up faces, given where they would otherwise: at the ball as they go down to
// it, and once they are up with it, at where they throw it
function facingTheBall(playing, held, here, rest, t) {
    const ball = along(playing.ball, held.from);
    const down = smooth(held.from - GOES_DOWN_MS - 250, held.from - GOES_DOWN_MS, t);
    let facing = rest + turn(rest, towards(here, ball)) * down;
    if (held.to < Infinity) {
        const keys = playing.ball.keys;
        facing += turn(facing, towards(here, keys[keys.length - 1]))
                * smooth(held.from + 60, held.from + COMES_UP_MS, t);
    } else {
        facing += turn(facing, rest) * smooth(held.from + COMES_UP_MS, held.from + COMES_UP_MS + 500, t);
    }
    return facing;
}

// A pose with the fielding of a ball laid over it: down to it as it comes, up with it in the hand, and for one that is
// thrown in, the arm drawn back and then through
function fielding(figure, playing, held, made, t, speed) {
    const down = held.from - GOES_DOWN_MS;
    if (t <= down) {
        return made;
    }
    const stoop = stooping(caughtFrom(figure, playing, { actor: held.actor, t: held.from }, held.from));
    if (t <= held.from) {
        // Somebody who goes down on the run is still running until they get there
        const legs = smooth(.8, 2.5, speed);
        const low = flow(made, stoop, down, held.from, t, false);
        return Object.assign({}, low, { footL: lerp3(low.footL, made.footL, legs),
            footR: lerp3(low.footR, made.footR, legs) });
    }
    const up = held.from + COMES_UP_MS;
    if (held.to === Infinity) {
        // Nothing to throw it in for: they stand up with it, and are as they would be but for the hand it's in
        const kept = mixParts(made, BALL_IN_HAND, .5, 1, 0);
        return flow(stoop, kept, held.from, up + 120, t, false);
    }
    if (t <= held.to) {
        // One thrown as soon as it's picked up goes straight from the grass to behind the shoulder
        const back = held.to - 30;
        const keys = back - DRAWS_BACK_MS > up ? [[held.from, stoop], [up, BALL_IN_HAND],
            [back - DRAWS_BACK_MS, BALL_IN_HAND], [back, DRAWN_BACK]] : [[held.from, stoop], [back, DRAWN_BACK]];
        return keyed(keys, t);
    }
    const through = flow(DRAWN_BACK, THROWN, held.to - 30, held.to + ARM_THROUGH_MS, t, true);
    return mix(through, made, smooth(held.to + THROWN_FOR_MS[0], held.to + THROWN_FOR_MS[1], t));
}

// The umpire the script's appeal is made to: the one who answers it, or the one at the bowler's end
function appealedTo(playing, t) {
    const actor = playing.cues.FINGER && playing.cues.FINGER.actor || "umpire";
    return playing.tracks[actor] ? along(playing.tracks[actor], t) : { x: 0, z: -STUMPS_Z - 2 };
}

// How much a batter is stretching to ground the bat: coming up to a popping crease at a run
function stretching(track, t) {
    const here = along(track, t);
    const before = along(track, t - 200);
    // Pulling up for the crease they're slower than they were on the way to it, but still faster than anybody walks
    const z = (here.z - before.z) * 5;
    const short = CREASE_Z - Math.abs(here.z);
    // Only towards the crease they're nearest, and not once they're past it
    return z * here.z > 0 ? smooth(1.5, 2.6, Math.abs(z)) * (1 - smooth(.3, 1.9, short)) * smooth(-1.2, -.5, short) : 0;
}

// How far a head turns from the shoulders to watch a ball, in radians, before the feet have to turn as well
const HEAD_TURN = 1.2;

// A pose with the head turned to the ball once it's hit, or gone past the bat, which is how batters and umpires watch
// it. When it goes further round than a head turns, the feet bring the whole figure round after it, unless it's
// running: then the head only looks over a shoulder. chest: the way the shoulders are left facing, which says which
// way round is the short way to a ball that ends up behind the figure. amount: how much it is watching
function watching(figure, playing, made, t, amount, speed, chest) {
    const hit = playing.cues.BAT;
    const ball = ballAt(playing, t);
    if (!hit || !ball || t <= hit.t || amount <= 0) {
        return made;
    }
    const place = seenBy(figure, ball);
    // A ball at the figure's feet, or in the pads, gives it nowhere to look
    const eyes = amount * smooth(hit.t, hit.t + 400, t) * smooth(.6, 2.5, Math.hypot(place[0], place[2]));
    const keys = playing.ball.keys;
    const ends = seenBy(figure, keys[keys.length - 1]);
    // Taken from where the ball ends up, so that the head doesn't swing right round as it goes by behind
    const settled = chest + turn(chest, Math.atan2(ends[0], ends[2]));
    const way = settled + turn(settled, Math.atan2(place[0], place[2])) - made.twist;
    const head = clamp(way, -HEAD_TURN, HEAD_TURN);
    const standing = 1 - smooth(.8, 2, speed);
    const feet = (way - head) * eyes * standing * smooth(hit.t + 100, hit.t + 1000, t);
    figure.heading += feet * figure.mirror;
    figure.root.rotation.y = figure.heading;
    // Somebody running with the ball right behind them looks where they're going
    const over = standing + (1 - standing) * (1 - smooth(1.6, 2.6, Math.abs(turn(0, way))));
    return Object.assign({}, made, { look: lerp(made.look, head, eyes * over) });
}

// A pose with the head left looking the way it does in another, whatever each does with the shoulders
function looking(pose, as) {
    return Object.assign({}, pose, { look: clamp(as.look + as.twist, -HEAD_TURN, HEAD_TURN) - pose.twist });
}

// How long a bowler with a fifth wicket celebrates it as any other before holding the ball up
const BOUNCES_FIRST_MS = 750;

// The bowler runs in as the track has it, and bowls so that the hand comes over as the script lets the ball go
export function poseBowler(figure, playing, t) {
    const track = playing.tracks.bowler;
    figure.mirror = playing.cast.bowlerLeftArm ? -1 : 1;
    const appeal = appealing(playing, t);
    const asking = reviewing(playing, "bowler", t);
    const umpire = appealedTo(playing, t);
    const here = along(track, t);
    // An appeal is made to the umpire, who is behind the bowler unless it's the other one's to answer, and so is a
    // review asked for
    let rest = turn(0, Math.atan2(umpire.x - here.x, umpire.z - here.z)) * Math.max(appeal, asking);
    const thrown = playing.cues.THROW;
    const throwBall = thrown ? ballAt(playing, t) : null;
    if (throwBall && appeal <= 0) {
        // Back at the stumps for a throw, the bowler watches it in
        rest = turn(0, towards(here, throwBall)) * smooth(thrown.t - 1500, thrown.t - 900, t);
    }
    const tends = tending(playing, t);
    if (tends > 0 && playing.tracks.striker) {
        rest = turn(0, towards(here, along(playing.tracks.striker, t))) * tends;
    }
    const glad = celebrating(playing, t, here, true);
    if (glad > 0 && playing.cues.CATCH && playing.cues.CATCH.actor !== "bowler" && appeal <= 0) {
        // A catch is celebrated towards whoever took it
        rest = turn(0, towards(here, along(playing.ball, playing.cues.CATCH.t))) * smooth(0, 700, glad);
    }
    const motion = place(figure, track, t, rest, .8);
    const run = smooth(.5, 4.5, motion.speed);
    // The run-up has the strides of the bowler's pace, and what they do after it those of anybody
    const stride = t < playing.released + 300 ? running(motion.gone / strideOf(playing) * 2 * Math.PI, run)
            : onTheMove(motion, run);
    let made = mix(STAND, stride, t < playing.released + 300 ? smooth(0, .3, run) : smooth(.2, 1.1, motion.speed));

    const pace = playing.cast.bowlerPace;
    // How this bowler's action looks, which a script made up by hand may not say: then it's the plain one of the pace
    const look = playing.cast.bowlerAction || {
        style: pace, armDeg: 0, openness: pace === "SPIN" ? .3 : 0, leap: pace === "FAST" ? .24 : pace === "SPIN"
            ? .03 : .13, frontArm: 1.95, flourish: .5, stoop: .3
    };
    const wrist = look.style === "WRIST_SPIN";
    const round = look.armDeg * Math.PI / 180;
    // Some run in bent forward and some upright
    if (run > 0) {
        made = Object.assign({}, made, { lean: made.lean + (look.stoop - .3) * .5 * run });
    }
    const slow = pace === "SPIN" ? 1.15 : 1;
    const since = (t - playing.released) / slow;
    const acting = smooth(-600, -400, since) * (1 - smooth(260, 620, since));
    if (acting > 0) {
        const leap = look.leap;
        // Side-on, the back is turned to the batter at the gather, and the leading arm reaches up past the head;
        // chest-on, the chest is to them, and it reaches out towards them
        const sideOn = -1.35 + 1.15 * look.openness;
        const gather = pose({
            hip: [0, .9, 0], lean: -.15 - .15 * look.flourish, twist: sideOn,
            handL: [.15 - .1 * look.openness, look.frontArm, .25 + .35 * look.openness],
            footR: [-.1, BODY.ankle, -.15], footL: [.1, .32 + 1.2 * leap, .45]
        });
        // Tall at the crease as the ball goes, braced on the front leg. An arm well round from upright has the
        // body falling away to the other side
        const landed = pose({
            hip: [0, .92, .25], lean: .08 + .15 * look.stoop, twist: .1, roll: -.15 - .5 * Math.sin(round),
            handL: [.27, .95 + .2 * look.openness, -.05], footL: [.1, BODY.ankle, .7], footR: [-.1, .2, -.45]
        });
        // The follow-through: a quick bowler's carries them down and across, and some make more of it than others.
        // A wrist spinner's spins them round further than a finger spinner's
        const through = pose({
            hip: [0, .84 - .1 * look.flourish, .2], lean: (pace === "SPIN" ? .2 : .45) + .6 * look.flourish,
            twist: .5 + .8 * look.flourish + (wrist ? .6 : 0), roll: -.4 * Math.sin(round),
            handL: [.3, .9, -.3], footL: [.1, BODY.ankle, -.2], footR: [-.1, .25 + .2 * look.flourish, .5]
        });
        const action = keyed([[-320, gather], [0, landed], [280, through]], since);
        // The bowling arm comes over from down behind the bowler to as high as the action has it as the ball goes,
        // which for some is upright and for others a good way round
        const angle = keyedNumber([[-320, -3.05], [-160, -1.66], [0, .14], [160, 2.1], [340, 3.05]], since);
        const shoulder = onBody(action, -BODY.halfShoulders, BODY.shoulder);
        const length = BODY.upperArm + BODY.forearm;
        const up = Math.cos(angle) * length;
        let hand = add3(shoulder, [-.05 - Math.sin(round) * Math.abs(up), Math.cos(round) * up,
            Math.sin(angle) * length]);
        const first = playing.ball ? playing.ball.keys[0] : null;
        if (first) {
            // At the moment it's let go, the hand is where the script's ball starts
            hand = lerp3(hand, seenBy(figure, first), 1 - clamp(Math.abs(since) / 110));
        }
        action.handR = hand;
        action.lift = leap * Math.sin(Math.PI * clamp((since + 580) / 260));
        made = mix(made, action, acting);
    }
    // A bowler can catch one off their own bowling
    const cue = playing.ball ? catchOf(playing, "bowler") : null;
    if (cue) {
        made = reaching(figure, playing, cue, made, t, motion.speed);
        if (cue.kind === "DROP") {
            made = mix(made, DESPAIRING, smooth(cue.t + 600, cue.t + 1000, t));
        }
    } else if (throwBall && playing.cues.STUMPS && playing.cues.STUMPS.actor === "bowler" && t > thrown.t) {
        made = gathering(figure, made, throwBall);
    }
    const beat = beatOf(playing, "bowler");
    if (appeal > 0) {
        made = mix(made, askingFor(playing, t, beat), appeal);
    }
    made = cheered(figure, playing, mix(made, T_SIGN, asking), t, motion.where, cue, motion.speed, beat);
    if (playing.party === "MILESTONE") {
        // Five wickets: once the bowler has come down, the ball is held up while the others come in
        const since = glad - BOUNCES_FIRST_MS;
        const held = Object.assign({}, HOLDING_UP, {
            handR: add3(HOLDING_UP.handR, [0, .06 * Math.sin(since / 1000 * 7), 0]),
            lift: .1 * Math.abs(Math.sin(since / 1000 * 3.5)),
            twist: .35 * Math.sin(since / 1000 * 1.6)
        });
        made = since > 0 ? mix(made, held, smooth(0, 400, since)) : made;
    }
    finish(figure, alive(made, beat, t));
}

function keyedNumber(keys, t) {
    if (t <= keys[0][0]) {
        return keys[0][1];
    }
    for (let i = 1; i < keys.length; i++) {
        if (t < keys[i][0]) {
            return lerp(keys[i - 1][1], keys[i][1], (t - keys[i - 1][0]) / (keys[i][0] - keys[i - 1][0]));
        }
    }
    return keys[keys.length - 1][1];
}

// A bat carried while running: in the top hand, pointing ahead
function carried(made) {
    return Object.assign({}, made, {
        bat: { grip: made.handL, dir: [0, -.45, .9], face: [0, 1, 0], hands: 1 }
    });
}

// Whether a ball that is missed beats the inside edge. One that bowls the batter does, and so does one that hits the
// pad: the bat is played outside its line, as a bat behind the pad would have to have gone round the leg. Only a ball
// the keeper takes to stump the batter, or misses the chance to, has gone past the outside edge
function beatsInsideEdge(playing) {
    const cues = playing.cues;
    return !(cues.STUMPS && cues.STUMPS.actor === "keeper" && !cues.THROW)
            && !(cues.DROP && cues.DROP.actor === "keeper");
}

// When the striker knows they are out, or null if the script doesn't say: a ball that breaks the wicket or is caught
// tells them at once, and an appeal for LBW tells them when the finger goes up. A run out or a review tells nothing here, as
// either batter may be the one out and a verdict can go either way
function dismissedAt(playing) {
    const cues = playing.cues;
    if (cues.THROW || cues.REVIEW || cues.VERDICT) {
        return null;
    }
    if (cues.FINGER && !cues.STUMPS) {
        return cues.FINGER.t + 250;
    }
    if (cues.CATCH) {
        return cues.CATCH.t + 200;
    }
    return cues.STUMPS ? cues.STUMPS.t + 130 : null;
}

// When a batter sets off for the pavilion, or null if the script doesn't have them go. The last leg of their track is
// the walk
function leavingAt(playing, actor) {
    const cue = playing.cues.WALK_OFF;
    return cue && cue.actor === actor ? cue.t : null;
}

// How far a walking stride, one step with each foot, takes a figure, in metres
const WALKING_STRIDE = 1.4;

// The way a batter faces who faced the given way, once they have turned to walk off
function leavingTowards(track, leaves, t, rest) {
    if (leaves === null || t <= leaves - 250) {
        return rest;
    }
    const keys = track.keys;
    return rest + turn(rest, towards(keys[keys.length - 2], keys[keys.length - 1]))
            * smooth(leaves - 250, leaves + 450, t);
}

// How much a batter still has an eye on the ball, rather than on their way off
function staying(leaves, t) {
    return leaves === null ? 1 : 1 - smooth(leaves - 250, leaves + 300, t);
}

// A pose with the legs walking off laid over it
function walkingOff(track, leaves, made, t) {
    if (leaves === null || t <= leaves) {
        return made;
    }
    const gone = eased(track, t).gone - track.gone[track.gone.length - 2];
    return mix(made, walking(made, gone / WALKING_STRIDE * 2 * Math.PI), smooth(leaves, leaves + 300, t));
}

// A pose with what a batter does on getting out laid over it, as nobody holds the stroke they were out to. They
// stand up out of it with their head down and the bat hanging from the top hand. One whose wicket was broken behind
// them looks round at it first, as nobody believes it until they've seen it
function beaten(made, playing, t) {
    const at = dismissedAt(playing);
    if (at === null || t <= at) {
        return made;
    }
    // One who is stumped looks round as the bails go, before the umpire has said anything
    const stumped = playing.cues.FINGER && playing.cues.STUMPS;
    const since = t - at;
    const down = Object.assign({}, CARRYING, { hip: [made.hip[0] * .3, BODY.hip, made.hip[2] * .5], lean: .2,
        look: -.3 });
    if (!stumped && (playing.cues.FINGER || playing.cues.CATCH)) {
        return mix(made, down, smooth(0, 750, since));
    }
    const chest = [made.hip[0] * .4, 1.02, made.hip[2] + .2];
    const round = Object.assign({}, made, {
        hip: [made.hip[0] * .6, .84, made.hip[2]], lean: .3, twist: -.5, look: -1.45,
        bat: { grip: chest, dir: [.2, -.97, .1], face: [.97, .2, 0], hands: 2 }
    });
    const told = stumped ? playing.cues.FINGER.t + 250 - at : 920;
    return mix(mix(made, round, smooth(0, 350, since)), down, smooth(told, told + 650, since));
}

// A raised bat waved a little, so long after it goes up
function waved(bat, since) {
    const wave = Math.sin(since / 1000 * 4.5);
    return Object.assign({}, bat, { grip: add3(bat.grip, [.02 * wave, .04 * Math.abs(wave), 0]),
        dir: add3(bat.dir, [.2 * wave, 0, .08 * wave]) });
}

// A batter's salute so long after it starts: the bat waved, whatever is in the other hand lifted, and the shoulders
// turned to one part of the crowd and then another
function saluting(milestone, since) {
    const made = milestone ? ACKNOWLEDGING : SALUTING;
    const seconds = since / 1000;
    return Object.assign({}, made, { twist: .45 * Math.sin(seconds * 1.5), bat: waved(made.bat, since),
        handR: add3(made.handR, [0, milestone ? .05 * Math.sin(seconds * 3.5) : 0, 0]) });
}

// How long it takes a batter's hand to get to their helmet to take it off
const TO_HELMET_MS = 400;

// A pose with a milestone's salute laid over it, so long after it starts. The bat goes up in one hand as the other goes
// to the helmet, with the head bowed to it, and then the helmet comes off and is held up too, with the head lifted to
// the crowd
function acknowledged(made, since) {
    const up = saluting(true, since);
    const head = onBody(made, 0, BODY.head);
    const atHelmet = [head[0] - .13, head[1] + .04, head[2] + .04];
    const away = settle(TO_HELMET_MS + 40, TO_HELMET_MS + 600, since, .08);
    const reached = smooth(0, TO_HELMET_MS, since);
    return Object.assign({}, flow(made, up, 100, 800, since, true), {
        handR: since < TO_HELMET_MS + 40 ? lerp3(made.handR, atHelmet, reached) : lerp3(atHelmet, up.handR, away),
        // The elbow goes out to the side to get the hand up there
        elbowR: lerp3(made.elbowR, [-1, .1, -.1], reached * (1 - .7 * clamp(away))),
        nod: -.24 * bump(60, TO_HELMET_MS, TO_HELMET_MS + 420, since)
                + .12 * smooth(TO_HELMET_MS + 250, TO_HELMET_MS + 750, since)
    });
}

// How long a stroke is held once the ball is met, and how long the batter takes to stand up out of it
const STROKE_HELD_MS = 720;
const STANDS_UP_MS = 800;

// A pose with the head turned to the umpire who is being asked, which is where a batter looks who is standing there
// with an appeal going up
function awaiting(figure, playing, made, t, speed) {
    const cue = playing.cues.APPEAL;
    const asked = cue ? appealing(playing, t) * smooth(cue.t + 150, cue.t + 550, t) * (1 - smooth(.8, 2, speed)) : 0;
    if (asked <= 0) {
        return made;
    }
    const umpire = appealedTo(playing, t);
    const place = seenBy(figure, { x: umpire.x, y: 1.6, z: umpire.z });
    const way = clamp(turn(0, Math.atan2(place[0], place[2]) - made.twist), -HEAD_TURN, HEAD_TURN);
    return Object.assign({}, made, { look: lerp(made.look, way, asked) });
}

// The pose of a batter who has won the match, so long after they know it: the bat up and a fist in the air. Their legs
// go on running until they have got to their partner, and only there do they leap about with them
function triumphant(made, track, t, cheer, beat) {
    const last = track.keys[track.keys.length - 1].t;
    const there = Math.max(t - cheer, last - 60);
    const bat = waved(SALUTING.bat, cheer);
    const up = Object.assign(punching(made, cheer, beat, true), { bat: bat });
    const leaping = t > there ? mix(up, Object.assign(cheering(t - there, beat), { bat: bat }),
            smooth(there, there + 200, t)) : up;
    return mix(made, leaping, smooth(0, 450, cheer));
}

// The way a batter faces who would otherwise face the given way: as they run between the wickets and turn, and then
// towards a partner they have run to, by how much they have
function facingPartner(playing, track, partner, rest, t, amount) {
    const other = playing.tracks[partner];
    return amount > 0 && other ? rest + turn(rest, towards(along(track, t), along(other, t))) * amount : rest;
}

// The striker stands in the stance, picks the bat up as the ball is let go, and plays the stroke the script names
// so that the bat is where the script's ball is when it gets there
export function poseStriker(figure, playing, t) {
    const left = !!playing.cast.strikerLeftHanded;
    figure.mirror = left ? -1 : 1;
    const asking = reviewing(playing, "striker", t);
    const side = left ? -Math.PI / 2 : Math.PI / 2;
    const track = playing.tracks.striker;
    // A batter who asks for a review turns to the umpire at the bowler's end to do it
    const leaves = leavingAt(playing, "striker");
    const between = betweenTheWickets(playing, track, t, side);
    const won = playing.party === "WIN" ? smooth(0, 300, celebrating(playing, t, along(track, t), false)) : 0;
    const facing = facingPartner(playing, track, "nonStriker", between.facing, t, won);
    const motion = place(figure, track, t,
            leavingTowards(track, leaves, t, facing + (Math.PI - side) * asking * figure.mirror), 2);
    // The step a script has the striker take to the ball, forward or back, is the stroke's own stride, which the
    // pose makes with the legs. So the figure isn't slid along by it as well, which would stride twice. Further
    // than a stride is running, and follows the track, as does every step of a striker who goes further at any time:
    // one who runs comes back past where they stood, and one stumped is only just out of their ground
    if (track.furthest === undefined) {
        track.furthest = Math.max.apply(null, track.keys.filter(function (key) {
            // Walking off is no part of the stroke
            return leaves === null || key.t <= leaves;
        }).map(function (key) {
            return Math.hypot(key.x - track.keys[0].x, key.z - track.keys[0].z);
        }));
    }
    const stepped = Math.hypot(motion.where.x - track.keys[0].x, motion.where.z - track.keys[0].z);
    const striding = track.furthest > .7 || leaves !== null && t >= leaves ? 0 : 1 - smooth(.7, 1.4, stepped);
    figure.root.position.x = lerp(motion.where.x, track.keys[0].x, striding);
    figure.root.position.z = lerp(motion.where.z, track.keys[0].z, striding);
    let made = mix(STANCE, BACKLIFT, smooth(playing.released - 150, playing.released + 260, t));
    const cue = playing.cues.BAT;
    let chest = 0;
    if (cue && playing.ball) {
        const met = seenBy(figure, along(playing.ball, cue.t));
        if (cue.detail === "SWITCH_HIT") {
            // They jump round as the bowler lets it go, and pick the bat up as a left-hander
            const across = switchedAcross(met);
            made = keyed([[playing.released - 260, STANCE], [playing.released - 90, turningRound(across)],
                [playing.released + 80, switched(STANCE, across)],
                [playing.released + 260, switched(BACKLIFT, across)]], t);
        } else if (cue.detail === "REVERSE_SWEEP") {
            // The hands change places as the bat is picked up
            const changed = smooth(playing.released - 100, playing.released + 260, t);
            made = Object.assign({}, made, { bat: Object.assign({}, made.bat, { changed: changed }) });
        }
        // A ball that hits the batter finds them, not the bat, unless it's the gloves it hits, on the bat they play
        const blow = playing.cues.BLOW;
        const ends = blow && blow.detail !== "HAND" ? struck(blow.detail, met)
                : stroke(cue.detail, met, beatsInsideEdge(playing), !!blow);
        // The feet and the body are where the stroke has them before the bat comes down, which is one swing of its own
        const body = mix(mix(made, ends[0], smooth(cue.t - 400, cue.t - 60, t)), ends[1],
                smooth(cue.t, cue.t + 340, t));
        made = Object.assign({}, body, { bat: swung(made.bat, ends[0].bat, ends[1].bat, t - cue.t) });
        chest = ends[1].twist;
        // Nobody holds a stroke for long: they stand up out of it to see what has come of it
        made = stepping(made, AT_EASE, cue.t + STROKE_HELD_MS, cue.t + STROKE_HELD_MS + STANDS_UP_MS, t);
    }
    const beat = beatOf(playing, "striker");
    // One whose own wicket is broken looks round at that instead of at the ball
    const cheer = celebrating(playing, t, motion.where, false);
    const watches = playing.cues.STUMPS && dismissedAt(playing) !== null ? 0
            : staying(leaves, t) * (1 - asking) * (1 - smooth(0, 450, cheer)) * (1 - tending(playing, t))
                    * (1 - between.turning);
    made = awaiting(figure, playing, watching(figure, playing, made, t, watches, motion.speed, chest), t,
            motion.speed);
    made = beaten(made, playing, t);
    // Once the striker has run, the stroke is over and the bat is carried
    made = mix(made, looking(CARRYING, made), smooth(3, 5, motion.gone));
    made = walkingOff(track, leaves, made, t);
    // The step to the ball is the stroke's, but once they have run any movement is a stride, however slow
    const run = lerp(smooth(2, 4.5, motion.speed), smooth(.3, 1.4, motion.speed),
            leaves !== null && t > leaves ? 0 : smooth(3, 5, motion.gone));
    if (run > 0) {
        made = mix(made, looking(carried(onTheMove(motion, smooth(.6, 4.5, motion.speed))), made), run);
    }
    made = mix(made, T_SIGN_WITH_BAT, asking);
    made = mix(made, STRETCHING, stretching(playing.tracks.striker, t));
    const milestone = playing.party === "MILESTONE";
    if (cheer > 0) {
        made = playing.party === "WIN" ? triumphant(made, track, t, cheer, beat)
                : milestone ? acknowledged(made, cheer) : flow(made, saluting(false, cheer), 0, 560, cheer, true);
    }
    finish(figure, alive(hurt(made, playing, t), beat, t));
    // For a milestone the helmet comes off, and is held up in the other hand
    holdHelmet(figure, milestone ? smooth(TO_HELMET_MS + 40, TO_HELMET_MS + 420, cheer) : 0);
}

export function poseNonStriker(figure, playing, t) {
    const beat = beatOf(playing, "nonStriker");
    const track = playing.tracks.nonStriker;
    const leaves = leavingAt(playing, "nonStriker");
    // A partner who is hurt is who they look at, wherever the ball has gone
    const tends = tending(playing, t);
    // So is one who has something to celebrate, whom they run over to
    const joins = playing.party === "WIN" || playing.party === "MILESTONE"
            ? smooth(0, 300, celebrating(playing, t, along(track, t), false)) : 0;
    const between = betweenTheWickets(playing, track, t, 0);
    const partner = facingPartner(playing, track, "striker", between.facing, t, Math.max(tends, joins));
    const motion = place(figure, track, t, leavingTowards(track, leaves, t, partner), leaves === null ? 1.2 : 2);
    const run = smooth(leaves !== null && t > leaves ? 2 : .6, 4.5, motion.speed);
    let made = mix(CARRYING, carried(onTheMove(motion, run)),
            leaves !== null && t > leaves ? smooth(0, .3, run) : smooth(.2, 1.1, motion.speed));
    const cheer = celebrating(playing, t, motion.where, false);
    made = watching(figure, playing, made, t, staying(leaves, t) * (1 - smooth(0, 450, cheer)) * (1 - tends)
            * (1 - between.turning), motion.speed, 0);
    made = mix(made, STRETCHING, stretching(track, t));
    made = walkingOff(track, leaves, made, t);
    if (cheer > 0 && playing.party === "WIN") {
        made = triumphant(made, track, t, cheer, beat);
    }
    finish(figure, alive(made, beat, t));
}

// The way from one place to another, as a heading
function towards(from, to) {
    return Math.atan2(to.x - from.x, to.z - from.z);
}

// How far a keeper turns, in radians, to watch a ball: feet, shoulders and head in turn
// How far a fielder goes without turning to face the way they are going at all, and how far before they turn all the
// way, in metres
const SIDESTEPS_M = [1.5, 3.5];
// How far a fielder who is stepping across goes for each pair of steps, in metres
const SIDESTEP_M = .8;
const KEEPER_FEET_TURN = .3;
const KEEPER_SHOULDERS_TURN = .5;
const KEEPER_HEAD_TURN = 1.2;

// A fielder watches the striker until the ball is hit and the ball after that, waits low when close to the bat,
// runs as its track has it, and goes to a catch the script gives it. The keeper is one who starts crouched
export function poseFielder(figure, playing, actor, t, ball) {
    const track = playing.tracks[actor];
    const keeper = actor === "keeper";
    const here = along(track, t);
    const striker = playing.tracks.striker ? along(playing.tracks.striker, t) : { x: 0, z: CREASE_Z };
    let rest = towards(here, striker);
    const hit = playing.cues.BAT;
    const glad = celebrating(playing, t, here, true);
    let watched = 0;
    let up = 0;
    if (ball && hit) {
        // Not a ball that is on top of the fielder, which has no way to look
        // Nor one that has hurt the striker, who is who everybody looks at then
        // Nor one that has taken a wicket, which nobody watches any more
        const watching = smooth(hit.t, hit.t + 400, t) * smooth(.6, 2.5, Math.hypot(ball.x - here.x, ball.z - here.z))
                * (1 - tending(playing, t)) * (1 - smooth(0, 400, glad));
        watched = turn(rest, towards(here, ball)) * watching;
        // A ball in the air is looked up at
        up = Math.atan2(ball.y - 1.6, Math.hypot(ball.x - here.x, ball.z - here.z)) * watching;
    }
    // A keeper stays square to the stumps in their crouch, and watches a ball go past to the slips over their
    // shoulder: the feet turn a little, the shoulders more and the head the rest
    const feet = keeper ? clamp(watched, -KEEPER_FEET_TURN, KEEPER_FEET_TURN) : watched;
    const shoulders = clamp(watched - feet, -KEEPER_SHOULDERS_TURN, KEEPER_SHOULDERS_TURN);
    const head = clamp(watched - feet - shoulders, -KEEPER_HEAD_TURN, KEEPER_HEAD_TURN);
    rest += feet;
    if (glad > 0 && playing.tracks.bowler) {
        // A wicket is celebrated towards the bowler, whom the script has everybody run in to
        rest += turn(rest, towards(here, along(playing.tracks.bowler, t))) * smooth(0, 600, glad);
    }
    const appeal = appealing(playing, t);
    const near = 1 - smooth(11, 16, Math.hypot(here.x - striker.x, here.z - striker.z));
    if (appeal > 0) {
        // The keeper and the close catchers appeal to the umpire whose answer it is
        rest += turn(rest, towards(here, appealedTo(playing, t))) * appeal * (keeper ? 1 : near);
    }
    const held = heldBy(playing, actor);
    if (held) {
        rest = facingTheBall(playing, held, here, rest, t);
    }
    // A step or two is taken without turning away from the ball, as a keeper goes across to an edge: only for a run
    // does a fielder turn to where they are going
    const runs = smooth(SIDESTEPS_M[0], SIDESTEPS_M[1], moveOf(track, t));
    const motion = place(figure, track, t, rest, .8, runs);
    let made = mix(READY, CLOSE, near);
    if (keeper) {
        const rises = playing.cues.PITCH ? playing.cues.PITCH.t : playing.released + 200;
        made = mix(CROUCHED, CLOSE, smooth(rises - 100, rises + 250, t));
    }
    if (shoulders || head || up) {
        made = Object.assign({}, made, { twist: made.twist + shoulders, look: made.look + head,
            nod: made.nod + clamp(up, -.3, 1) });
    }
    // And it's taken as they stand, with the feet stepping across, where a run has a runner's stride
    const run = smooth(.6, 5, motion.speed) * runs;
    made = mix(made, onTheMove(motion, run), smooth(.2, 1.1, motion.speed) * runs);
    if (runs < 1 && t >= playing.released) {
        made = sidestepping(made, motion.gone / SIDESTEP_M * 2 * Math.PI, motion.way,
                smooth(.3, 1.2, motion.speed) * (1 - runs));
    }

    if (t < playing.released) {
        // Walking in with the bowler, both hands kept ready where a walk would swing one
        const strolling = smooth(.2, 1, motion.speed);
        made = mix(made, Object.assign(walking(made, motion.gone / 1.4 * 2 * Math.PI), {
            lean: made.lean * .6, handR: made.handR
        }), strolling);
    }

    const cue = playing.ball ? catchOf(playing, actor) : null;
    if (cue) {
        made = reaching(figure, playing, cue, made, t, motion.speed);
        if (cue.kind === "DROP") {
            made = mix(made, DESPAIRING, smooth(cue.t + 600, cue.t + 1000, t));
        }
    } else if (held) {
        made = fielding(figure, playing, held, made, t, motion.speed);
    } else if (keeper && ball) {
        // The keeper's gloves go to a ball that comes within reach
        const chest = fromFigure(figure, [0, 1, .2]);
        const reach = 1 - smooth(.8, 1.7, Math.hypot(ball.x - chest.x, ball.y - chest.y, ball.z - chest.z));
        if (reach > 0) {
            const gloves = seenBy(figure, ball);
            made = mix(made, Object.assign({}, made, {
                handL: add3(gloves, [.06, 0, 0]), handR: add3(gloves, [-.06, 0, 0]),
                hip: [made.hip[0], clamp(gloves[1] + .1, .45, made.hip[1]), made.hip[2]]
            }), reach);
        }
    }
    const beat = beatOf(playing, actor);
    if (appeal > 0) {
        made = mix(made, askingFor(playing, t, beat), appeal * (keeper ? 1 : near));
    }
    finish(figure, alive(cheered(figure, playing, made, t, motion.where, cue, motion.speed, beat), beat, t));
}

// An umpire's signal at so long after it starts, or null for one that has no pose of its own: six with both arms up,
// four with one waved across the chest and back
function signalling(detail, since) {
    if (detail === "SIX") {
        return pose({ handL: [.22, 1.98, .06], handR: [-.22, 1.98, .06] });
    }
    if (detail === "FOUR") {
        return pose({ handL: OFFICIATING.handL, handR: [-.26 + .34 * Math.sin(since / 130), 1.28, .42],
            elbowR: [-1, .1, 0] });
    }
    return null;
}

// How long an umpire's finger takes to go up, and where the hand goes by on its way: out in front, as the forearm
// comes up before the arm straightens
const FINGER_MS = 520;
const FINGER_BY = [-.24, 1.4, .56];

// A pose with an umpire's giving a batter out laid over it, so long after the finger starts up, which it's less than
// nothing before. They bow their head a moment as they make their mind up, the hand comes up in front of them and on up
// over the shoulder, and the head comes up with it
function givingOut(made, since) {
    const up = smooth(0, FINGER_MS, since);
    const from = made.handR;
    const to = FINGER_UP.handR;
    const hand = [0, 1, 2].map(function (i) {
        return (1 - up) * (1 - up) * from[i] + 2 * up * (1 - up) * FINGER_BY[i] + up * up * to[i];
    });
    return Object.assign({}, mixParts(made, FINGER_UP, up, up, up), { handR: hand,
        nod: made.nod - .16 * bump(-320, -40, 300, since) + .07 * smooth(200, FINGER_MS + 100, since),
        lean: made.lean + .05 * bump(-200, 120, FINGER_MS + 200, since) });
}

// How long an umpire holds an arm out for a no-ball
const NO_BALL_HELD_MS = 900;

// An umpire stands and watches, gives the batter out when the script has it, and otherwise signals what it says: a
// no-ball as it's bowled, a boundary, or an appeal turned down
export function poseUmpire(figure, playing, actor, t) {
    const track = playing.tracks[actor];
    const here = along(track, t);
    const striker = playing.tracks.striker ? along(playing.tracks.striker, t) : { x: 0, z: CREASE_Z };
    const motion = place(figure, track, t, actor === "umpire" ? 0 : towards(here, striker), .8);
    const finger = playing.cues.FINGER;
    const signal = playing.cues.SIGNAL;
    // An umpire with something to say turns back to the middle to say it
    const says = [finger, playing.cues.VERDICT, signal];
    const watches = says.reduce(function (least, cue) {
        return cue && (cue.actor || actor) === actor ? Math.min(least, 1 - smooth(cue.t - 100, cue.t + 500, t)) : least;
    }, 1);
    let made = watching(figure, playing, OFFICIATING, t, watches, motion.speed, 0);
    if (finger && (finger.actor || "umpire") === actor) {
        // The finger comes down when the decision is sent to be looked at again
        const review = playing.cues.REVIEW;
        made = mix(made, givingOut(made, t - finger.t), review ? 1 - smooth(review.t, review.t + 400, t) : 1);
    }
    const verdict = playing.cues.VERDICT;
    if (verdict && (verdict.actor || "umpire") === actor) {
        const since = t - verdict.t;
        if (verdict.detail === "OUT") {
            made = givingOut(made, since);
        } else if (finger) {
            // Out on the field and not out now: the decision is taken back
            made = mix(made, ARMS_CROSSED, smooth(0, 350, since));
        } else if (since > 0) {
            // Still not out: both hands swept apart, low in front, twice
            const apart = .12 + .3 * Math.abs(Math.sin(Math.min(since, 1250) / 1250 * 2 * Math.PI));
            made = mix(made, pose({ handL: [apart, .95, .32], handR: [-apart, .95, .32] }), smooth(0, 250, since)
                    * (1 - smooth(1250, 1600, since)));
        }
    }
    if (signal && signal.actor === actor && t > signal.t) {
        const since = t - signal.t;
        if (signal.detail === "NOT_OUT") {
            // A shake of the head, and nothing else moves
            made = Object.assign({}, made, { look: made.look + .5 * Math.sin(since / 125) * smooth(0, 120, since)
                    * (1 - smooth(900, 1200, since)) });
        } else {
            made = mix(made, signalling(signal.detail, since) || made, smooth(0, 300, since));
        }
    }
    const called = playing.cues.NO_BALL;
    if (called && called.actor === actor) {
        const since = t - called.t;
        made = mix(made, Object.assign({}, made, { handR: [-.78, 1.42, .06] }), smooth(0, 200, since)
                * (1 - smooth(NO_BALL_HELD_MS, NO_BALL_HELD_MS + 350, since)));
    }
    finish(figure, alive(made, beatOf(playing, actor), t));
}
