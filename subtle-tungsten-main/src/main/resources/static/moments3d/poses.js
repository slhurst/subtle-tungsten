// The poses the 3D stage's figures (moments3d.js) are put in, and how one pose blends into the next.

import { clamp, smooth, lerp, lerp3, add3, length3, unit3 } from "./sums.js";
import { along } from "./script.js";
import { BAT, BODY, onBody, seenBy } from "./figures.js";

// ---- Poses ----

// A pose says where the hips are, how the body leans forward, turns to its left and rolls, where the head looks, and
// where the hands and feet are. A batter's also says where the bat is held, which way it points from handle to toe,
// which way its face looks, and how many hands are on it
export const STAND = {
    hip: [0, BODY.hip, 0], lean: 0, twist: 0, roll: 0, look: 0, lift: 0,
    handL: [.25, .86, .04], handR: [-.25, .86, .04], footL: [.11, BODY.ankle, 0], footR: [-.11, BODY.ankle, 0],
    // The way each elbow points, which only a pose that needs its forearms somewhere in particular changes
    elbowL: [.5, -.5, -.7], elbowR: [-.5, -.5, -.7],
    bat: null
};

export function pose(changes) {
    return Object.assign({}, STAND, changes);
}

export function mixBat(a, b, t) {
    if (!a || !b) {
        return a || b;
    }
    return {
        grip: lerp3(a.grip, b.grip, t), dir: unit3(lerp3(a.dir, b.dir, t), b.dir),
        face: unit3(lerp3(a.face, b.face, t), b.face), hands: lerp(a.hands, b.hands, t)
    };
}

// Part of the way from one pose to another
export function mix(a, b, t) {
    if (t <= 0) {
        return a;
    }
    if (t >= 1) {
        return b.bat || !a.bat ? b : Object.assign({}, b, { bat: a.bat });
    }
    return {
        hip: lerp3(a.hip, b.hip, t), lean: lerp(a.lean, b.lean, t), twist: lerp(a.twist, b.twist, t),
        roll: lerp(a.roll, b.roll, t), look: lerp(a.look, b.look, t), lift: lerp(a.lift, b.lift, t),
        handL: lerp3(a.handL, b.handL, t), handR: lerp3(a.handR, b.handR, t), footL: lerp3(a.footL, b.footL, t),
        footR: lerp3(a.footR, b.footR, t), elbowL: lerp3(a.elbowL, b.elbowL, t),
        elbowR: lerp3(a.elbowR, b.elbowR, t), bat: mixBat(a.bat, b.bat, t)
    };
}

// The pose at a time among poses keyed by time, eased from each to the next
export function keyed(keys, t) {
    if (t <= keys[0][0]) {
        return keys[0][1];
    }
    for (let i = 1; i < keys.length; i++) {
        if (t < keys[i][0]) {
            return mix(keys[i - 1][1], keys[i][1], smooth(keys[i - 1][0], keys[i][0], t));
        }
    }
    return keys[keys.length - 1][1];
}

// A stride, at a place in its cycle: legs and arms swing against each other, and more the faster the figure goes
export function running(phase, amount) {
    const sin = Math.sin(phase);
    const cos = Math.cos(phase);
    return pose({
        hip: [0, BODY.hip - .05 * amount + .05 * amount * Math.abs(cos), 0], lean: .22 * amount,
        footL: [.11, BODY.ankle + .3 * amount * Math.max(0, cos), .5 * amount * sin],
        footR: [-.11, BODY.ankle + .3 * amount * Math.max(0, -cos), -.5 * amount * sin],
        handL: [.25, .86 + .24 * amount, .04 + amount * (.12 - .28 * sin)],
        handR: [-.25, .86 + .24 * amount, .04 + amount * (.12 + .28 * sin)]
    });
}

// A pose with its legs walking, at a place in a stride's cycle, and the free arm swinging a little against them
export function walking(made, phase) {
    const sin = Math.sin(phase);
    const cos = Math.cos(phase);
    return Object.assign({}, made, {
        hip: [0, BODY.hip - .03 + .02 * Math.abs(cos), 0], twist: 0,
        footL: [.1, BODY.ankle + .1 * Math.max(0, cos), .33 * sin],
        footR: [-.1, BODY.ankle + .1 * Math.max(0, -cos), -.33 * sin],
        handR: [-.26, .86, .04 + .13 * sin]
    });
}

export const READY = pose({
    hip: [0, .84, -.04], lean: .32, handL: [.2, .74, .3], handR: [-.2, .74, .3], footL: [.2, BODY.ankle, 0],
    footR: [-.2, BODY.ankle, 0]
});
export const CLOSE = pose({
    hip: [0, .62, -.14], lean: .62, handL: [.08, .42, .36], handR: [-.08, .42, .36], footL: [.28, BODY.ankle, .02],
    footR: [-.28, BODY.ankle, .02]
});
export const CROUCHED = pose({
    hip: [0, .42, -.16], lean: .5, handL: [.07, .2, .34], handR: [-.07, .2, .34], footL: [.22, BODY.ankle, .02],
    footR: [-.22, BODY.ankle, .02]
});
export const OFFICIATING = pose({ handL: [.07, .86, .17], handR: [-.07, .86, .17] });
export const APPEALING = pose({
    hip: [0, .86, 0], lean: -.2, handL: [.42, 1.9, .1], handR: [-.42, 1.9, .1], footL: [.24, BODY.ankle, .05],
    footR: [-.24, BODY.ankle, -.05]
});

// Asking for a review: one forearm upright and the other laid flat across the top of it, in a T
export const T_SIGN = pose({
    handL: [.1, 1.38, .21], handR: [.12, 1.47, .23], elbowL: [0, -1, .3], elbowR: [-.7, .2, .7]
});
// A batter makes it with the bat: held upright by the handle, with the other glove flat on top of it
export const T_SIGN_WITH_BAT = pose({
    handR: [.05, 1.31, .34], elbowR: [-1, .15, .1],
    bat: { grip: [.05, 1.22, .34], dir: [0, -1, 0], face: [0, 0, 1], hands: 1 }
});
export const FINGER_UP = pose({ handL: [.07, .86, .17], handR: [-.2, 1.98, .2] });
// An umpire who changes a decision first crosses their arms to touch each shoulder with the other hand
export const ARMS_CROSSED = pose({
    handL: [-.17, 1.36, .15], handR: [.17, 1.36, .15], elbowL: [.3, -1, .3], elbowR: [-.3, -1, .3]
});

// How much an actor is asking for the review the script gives them, which they do for a second or so
export function reviewing(playing, actor, t) {
    const cue = playing.cues.REVIEW;
    if (!cue || cue.actor !== actor) {
        return 0;
    }
    return smooth(cue.t, cue.t + 300, t) * (1 - smooth(cue.t + 1150, cue.t + 1500, t));
}

// A chance gone down: hands on the head
export const DESPAIRING = pose({
    hip: [0, .88, 0], lean: .22, handL: [.14, 1.6, .1], handR: [-.14, 1.6, .1]
});
// A bowler with five wickets holds the ball up to the crowd
export const HOLDING_UP = pose({ lean: -.08, handL: [.27, .9, .06], handR: [-.3, 2, .1] });
// A throw as the ball goes, and a batter stretching to ground the bat over the crease
export const THROWN = pose({
    hip: [0, .86, .15], lean: .5, twist: .5, handL: [.3, .9, -.2], handR: [-.12, 1.25, .62],
    footL: [.12, BODY.ankle, .5], footR: [-.12, BODY.ankle + .1, -.35]
});
export const STRETCHING = pose({
    hip: [0, .7, 0], lean: .8, handR: [-.3, .8, -.25], footL: [.11, BODY.ankle, .55],
    footR: [-.11, BODY.ankle + .05, -.5],
    bat: { grip: [.2, .4, .6], dir: [0, -.33, .94], face: [0, 1, 0], hands: 1 }
});

// Arms up and a jump or two, so long after it starts, and then fists pumped, each figure's at its own place in the beat
export function cheering(since, beat) {
    const seconds = since / 1000;
    const pump = .1 * smooth(0, .5, seconds);
    const left = pump * Math.sin(seconds * 8 + beat);
    const right = pump * Math.sin(seconds * 8 + beat + .9);
    return pose({
        lean: -.1 + .04 * Math.sin(seconds * 4 + beat), twist: .25 * Math.sin(seconds * 2.2 + beat),
        handL: [.34, 1.87 + left, .05 + left * .6], handR: [-.34, 1.87 + right, .05 + right * .6],
        lift: .28 * Math.abs(Math.sin(seconds * 6)) * Math.exp(-seconds * .8)
    });
}

// Going to a catch: the hands go to where the ball will be, the body after them, and all of it at full stretch along
// the ground when that is too far to reach standing
export function catching(figure, playing, cue) {
    const ball = seenBy(figure, along(playing.ball, cue.t));
    const away = Math.hypot(ball[0], ball[2]);
    const way = away < 1e-6 ? [0, 1] : [ball[0] / away, ball[2] / away];
    const hands = { handR: ball, handL: add3(ball, [.09, -.02, 0]) };
    const near = Math.min(away, .35);
    // The body goes towards the ball but stays behind it, so that the hands are out in front
    const behind = Math.min(way[1] * near, ball[2] - .34);
    const low = clamp((1 - ball[1]) * .7, 0, .6);
    const standing = pose(Object.assign({
        hip: [way[0] * near * .6, clamp(ball[1] - .1, .48, BODY.hip), behind],
        lean: clamp(ball[2] * .6, -.3, .8) + low, roll: -clamp(ball[0] * .5, -.6, .6),
        lift: clamp(ball[1] - 2.05, 0, .5), footL: [.2 + way[0] * near * .5, BODY.ankle, way[1] * near * .3],
        footR: [-.2 + way[0] * near * .5, BODY.ankle, way[1] * near * .3]
    }, hands));
    const dive = smooth(.9, 1.8, away);
    if (dive <= 0) {
        return standing;
    }
    const hip = [ball[0] - way[0] * 1.05, Math.max(.3, ball[1] - .1), ball[2] - way[1] * 1.05];
    const feet = [hip[0] - way[0] * .8, hip[1] + .05, hip[2] - way[1] * .8];
    return mix(standing, pose(Object.assign({
        hip: hip, lean: 1.4 * way[1], roll: -1.4 * way[0], footL: add3(feet, [.1, 0, 0]),
        footR: add3(feet, [-.1, 0, 0])
    }, hands)), dive);
}

// A right-hander's poses, in which the bowler is to the figure's left (+x) and the off side in front of it (+z).
// The bat's face is towards the bowler in the stance
const TOWARDS_BOWLER = 1.25;
export const STANCE = pose({
    hip: [0, .78, -.1], lean: .45, twist: .15, look: TOWARDS_BOWLER, footL: [.24, BODY.ankle, 0],
    footR: [-.24, BODY.ankle, 0],
    bat: { grip: [.04, .76, .24], dir: [-.33, -.94, .04], face: [1, 0, 0], hands: 2 }
});
export const BACKLIFT = pose({
    hip: [0, .8, -.1], lean: .45, twist: .1, look: TOWARDS_BOWLER, footL: [.24, BODY.ankle, 0],
    footR: [-.24, BODY.ankle, 0],
    bat: { grip: [-.16, .98, .2], dir: [-.6, .75, .28], face: [.75, .6, .1], hands: 2 }
});
// The bat carried at the non-striker's end, and raised to the crowd
export const CARRYING = pose({
    handL: [.28, .8, .1], bat: { grip: [.28, .8, .1], dir: [.04, -.99, .12], face: [0, 0, 1], hands: 1 }
});
export const SALUTING = pose({
    lean: -.06, bat: { grip: [.36, 1.72, .12], dir: [.12, .99, 0], face: [0, 0, 1], hands: 1 }
});
// A milestone: the bat up in one hand and the helmet, taken off, in the other
export const ACKNOWLEDGING = pose({
    lean: -.08, handR: [-.36, 1.66, .14],
    bat: { grip: [.36, 1.72, .12], dir: [.12, .99, 0], face: [0, 0, 1], hands: 1 }
});

// Where the hands must be for the middle of the bat to be at a place, as near as the arms can get them
function gripFor(place, dir, chest) {
    const unit = unit3(dir, [0, -1, 0]);
    const grip = add3(place, unit, -BAT.middle + BAT.grip + .05);
    const from = [grip[0] - chest[0], grip[1] - chest[1], grip[2] - chest[2]];
    const far = length3(from);
    return far > .58 ? add3(chest, from, .58 / far) : grip;
}

// The two ends of a stroke: the bat meeting the ball, and where it finishes. The ball's place is where the script
// has it when the bat is played, as the batter sees it. inside: whether a ball that is missed beats the inside edge,
// as one that goes on to bowl the batter does
export function stroke(kind, ball, inside) {
    const stride = clamp(ball[0] - .15, .3, .85);
    const across = clamp(ball[2] - .15, -.1, .35);
    const forward = {
        hip: [stride * .5, .76, across * .4 - .06], lean: .52, twist: .2, look: TOWARDS_BOWLER,
        footL: [stride, BODY.ankle, across], footR: [-.24, BODY.ankle, 0]
    };
    const back = {
        hip: [-.2, .86, -.02], lean: .3, twist: .2, look: TOWARDS_BOWLER, footL: [.06, BODY.ankle, .02],
        footR: [-.42, BODY.ankle, .05]
    };
    const played = function (body, dir, face, at) {
        const made = pose(body);
        made.bat = { grip: gripFor(at || ball, dir, onBody(made, 0, BODY.shoulder - .1)), dir: dir, face: face,
            hands: 2 };
        return made;
    };
    // A cross-batted stroke is played with the bat flat only to a ball at the chest, about 1.3m up. To one lower the
    // toe comes down to it, about a metre for each metre lower and no further than some 40 degrees, as no batter
    // crouches under a flat bat, or the bat would pass over the ball
    const drop = clamp(1.3 - ball[1], 0, .9);
    const finished = function (body, grip, dir, face) {
        return pose(Object.assign({}, body, { bat: { grip: grip, dir: dir, face: face, hands: 2 } }));
    };
    let met;
    switch (kind) {
        case "LEAVE":
            // The bat is taken up and out of the ball's way
            met = finished({
                hip: [stride * .35, .84, -.04], lean: .25, twist: .1, look: TOWARDS_BOWLER,
                footL: [stride * .7, BODY.ankle, 0], footR: [-.24, BODY.ankle, 0]
            }, [-.05, 1.3, .1], [-.3, .94, .12], [.9, .3, 0]);
            return [met, met];
        case "BACK":
            met = played(back, [-.12, -.99, 0], [.99, -.12, 0]);
            return [met, met];
        case "DRIVE":
            met = played(forward, [-.15, -.99, 0], [.99, -.15, 0]);
            return [met, finished(Object.assign({}, forward, { lean: .3, twist: .7 }),
                    [stride * .5 + .3, 1.45, across + .15], [.35, .85, -.4], [.5, -.5, -.7])];
        case "LOFT":
            met = played(Object.assign({}, forward, { lean: .35 }), [.22, -.97, 0], [.97, .22, 0]);
            return [met, finished(Object.assign({}, forward, { lean: .05, twist: 1 }),
                    [stride * .5 + .12, 1.6, across], [-.55, .6, -.55], [.6, .2, -.75])];
        case "CUT":
            met = played(Object.assign({}, back, { lean: .45, twist: -.15 }), unit3([.2, -.12 - drop, .97]),
                    [.95, -.25, -.2]);
            return [met, finished(Object.assign({}, back, { lean: .4, twist: .5 }), [.1, 1.12, .32],
                    [.9, .2, .4], [.4, -.2, -.9])];
        case "PULL":
            met = played(Object.assign({}, back, { twist: 1.1, lean: .15, footL: [.16, BODY.ankle, -.22] }),
                    unit3([.55, .05 - drop, .83]), [.83, 0, -.55]);
            return [met, finished(Object.assign({}, back, { twist: 1.9, lean: .1, footL: [.16, BODY.ankle, -.22] }),
                    [-.02, 1.38, -.28], [-.6, .45, -.65], [-.6, 0, .75])];
        case "SWEEP": {
            const kneeling = {
                hip: [.26, .5, 0], lean: .6, twist: .7, look: TOWARDS_BOWLER - .7,
                footL: [.62, BODY.ankle, .05], footR: [-.32, BODY.ankle, 0]
            };
            met = played(kneeling, [.75, -.3, .58], [.6, .2, -.75]);
            return [met, finished(Object.assign({}, kneeling, { twist: 1.4 }), [.14, .92, -.3], [-.3, .35, -.9],
                    [-.8, 0, .5])];
        }
        case "RAMP": {
            // Crouched low with the bat laid out towards the bowler, its face to the sky, and flicked up under the ball
            const crouched = {
                hip: [stride * .45, .6, across * .4 - .1], lean: .6, twist: .45, look: TOWARDS_BOWLER - .3,
                footL: [stride, BODY.ankle, across - .1], footR: [-.3, BODY.ankle, -.05]
            };
            met = played(crouched, [.93, -.32, .18], [.32, .94, 0]);
            return [met, finished(Object.assign({}, crouched, { lean: .25, twist: .6 }),
                    [stride * .45 + .3, 1.2, .1], [.45, .88, .1], [-.88, .45, 0])];
        }
        case "REVERSE_SWEEP": {
            // Down on one knee as for a sweep, with the bat turned over and swung the other way, from leg to off
            const kneeling = {
                hip: [.26, .5, 0], lean: .6, twist: .35, look: TOWARDS_BOWLER - .5,
                footL: [.62, BODY.ankle, .05], footR: [-.32, BODY.ankle, 0]
            };
            met = played(kneeling, [.86, -.3, -.42], [.42, .15, .86]);
            return [met, finished(Object.assign({}, kneeling, { twist: -.35, look: TOWARDS_BOWLER - 1 }),
                    [.2, .95, .4], [-.2, .35, .9], [-.9, .1, -.2])];
        }
        case "SWITCH_HIT": {
            // The front foot has gone to leg to open the batter up to the off side, which they slog to as a left-hander
            // would to leg. The lower the ball, the lower they get to it
            const turned = {
                hip: [.14, .8 - drop * .25, .02], lean: .4 + drop * .25, twist: .2, look: TOWARDS_BOWLER,
                footL: [.5, BODY.ankle, -.22], footR: [-.32, BODY.ankle, .1]
            };
            met = played(turned, unit3([.7, -.1 - drop, -.15]), [.5, .1, .8]);
            return [met, finished(Object.assign({}, turned, { twist: -.6, lean: .1 }), [.1, 1.42, .32],
                    [-.55, .45, .7], [-.7, 0, -.55])];
        }
        case "MISS": {
            // Outside the line of a ball that goes on to bowl the batter, and inside one that goes past the edge
            const beside = add3(ball, [0, 0, inside ? .16 : -.16]);
            met = played(forward, [-.28, -.96, 0], [.96, -.28, 0], beside);
            // The bat goes on a little through the line it was played down, as a bat that has met nothing does
            return [met, played(Object.assign({}, forward, { lean: .56 }), [.1, -.99, 0], [.99, .1, 0],
                    add3(beside, [.16, .06, 0]))];
        }
        default:
            met = played(forward, [-.28, -.96, 0], [.96, -.28, 0]);
            return [met, met];
    }
}
