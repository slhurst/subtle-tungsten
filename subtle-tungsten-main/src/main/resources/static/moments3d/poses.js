// The poses the 3D stage's figures (moments3d.js) are put in, and how one pose blends into the next.

import { clamp, smooth, settle, bump, lerp, lerp3, add3, length3, unit3, dot3, square3, turned3, turnBetween }
    from "./sums.js";
import { along, eased } from "./script.js";
import { BAT, BODY, onBody, inBody, illHeld, seenBy, squared } from "./skeleton.js";

// ---- Poses ----

// A pose says where the hips are, how the body leans forward, turns to its left and rolls, where the head looks and how
// far it is tipped back (nod, which is less than nothing for a head that is bowed), and where the hands and feet are.
// A batter's also says where the bat is held, which way it points from handle to toe, which way its face looks, how
// many hands are on it, and whether they have changed places (changed: 1). A bat is one thing, so its face in a pose
// is where turning it there from the stance leaves it, or it would spin in the hands on the way. A stroke's may say
// which way round it is swung there (round, an axis it turns about), and how it turns on from the ball to get there
// (turns, each an axis and an angle)
export const STAND = {
    hip: [0, BODY.hip, 0], lean: 0, twist: 0, roll: 0, look: 0, nod: 0, lift: 0,
    handL: [.25, .86, .04], handR: [-.25, .86, .04], footL: [.11, BODY.ankle, 0], footR: [-.11, BODY.ankle, 0],
    // The way each elbow points, which only a pose that needs its forearms somewhere in particular changes
    elbowL: [.5, -.5, -.7], elbowR: [-.5, -.5, -.7],
    // And each knee
    kneeL: [.15, .2, 1], kneeR: [-.15, .2, 1],
    bat: null
};

export function pose(changes) {
    return Object.assign({}, STAND, changes);
}

// Which way a bat held as one is points and looks once it has been turned about each of some axes in turn, by its
// angle or by a part of it
function turnedBy(bat, turns, part) {
    return turns.reduce(function (made, turn, i) {
        const angle = turn[1] * (part ? part[i] : 1);
        return { dir: turned3(made.dir, turn[0], angle), face: turned3(made.face, turn[0], angle) };
    }, squared(bat));
}

// A bat part of the way from how one is held to how another is. It turns as one thing, about one axis, since a blade
// and a face each moved part of the way are a bat that passes through the hands holding it. That is the short way
// round, unless the bat it is going to says which way it is swung there (round), which may be the long way
export function mixBat(a, b, t) {
    if (!a || !b) {
        return a || b;
    }
    const from = squared(a);
    const to = squared(b);
    const turn = turnBetween(from.dir, from.face, to.dir, to.face);
    const longWay = b.round && dot3(turn.axis, b.round) < 0;
    const axis = longWay ? [-turn.axis[0], -turn.axis[1], -turn.axis[2]] : turn.axis;
    const angle = (longWay ? 2 * Math.PI - turn.angle : turn.angle) * t;
    return {
        grip: lerp3(a.grip, b.grip, t), dir: turned3(from.dir, axis, angle), face: turned3(from.face, axis, angle),
        hands: lerp(a.hands, b.hands, t), changed: lerp(a.changed || 0, b.changed || 0, t)
    };
}

// How long a bat takes to come down to the ball and to go on to where the stroke finishes, in milliseconds, and how far
// the hands carry on the way they were going before they are brought round to the finish, in metres
const DOWNSWING_MS = 240;
const FOLLOW_THROUGH_MS = 380;
const CARRY_M = .22;

// The bat so long before or after it meets the ball, in a stroke that picks it up, meets the ball with it and finishes
// with it somewhere. It is one swing: the hands lead it down and the blade comes after them, quickest as it meets the
// ball, and neither stops there, as a bat played to one place and then to another would. A stroke that says how the bat
// turns after the ball (turns) swings it on about its first axis at once, and brings it round the second as that slows
export function swung(lifted, met, finished, since) {
    if (since <= 0) {
        const part = clamp(1 + since / DOWNSWING_MS);
        return Object.assign(mixBat(lifted, met, Math.pow(part, 2.4)), {
            grip: lerp3(lifted.grip, met.grip, Math.pow(part, 1.4))
        });
    }
    if (finished === met) {
        return met;
    }
    const part = clamp(since / FOLLOW_THROUGH_MS);
    // Quickest as it leaves the ball, and slowing from there
    const gone = 1 - (1 - part) * (1 - part);
    const made = mixBat(met, finished, gone);
    // The hands go on the way they came before they come round to where they finish, which bends their path
    const beyond = add3(met.grip, unit3(add3(met.grip, lifted.grip, -1), [0, 0, 0]),
            Math.min(CARRY_M, length3(add3(finished.grip, met.grip, -1))));
    made.grip = lerp3(lerp3(met.grip, beyond, gone), lerp3(beyond, finished.grip, gone), gone);
    return finished.turns ? Object.assign(made, turnedBy(met, finished.turns, [gone, smooth(.2, 1, part)])) : made;
}

// Part of the way from one pose to another
export function mix(a, b, t) {
    if (t <= 0) {
        return a;
    }
    if (t >= 1) {
        return b.bat || !a.bat ? b : Object.assign({}, b, { bat: a.bat });
    }
    return mixParts(a, b, t, t, t);
}

// A pose with its trunk and legs, its arms and its head each their own part of the way from one pose to another, since
// a body doesn't move all at once. A part may be more than the whole way, for an arm that carries past where it is
// going; a bat, which turns as one thing, goes no further than all the way
export function mixParts(a, b, body, arms, head) {
    const made = {
        hip: lerp3(a.hip, b.hip, body), lean: lerp(a.lean, b.lean, body), twist: lerp(a.twist, b.twist, body),
        roll: lerp(a.roll, b.roll, body), look: lerp(a.look, b.look, head), nod: lerp(a.nod, b.nod, head),
        lift: lerp(a.lift, b.lift, body), handL: lerp3(a.handL, b.handL, arms), handR: lerp3(a.handR, b.handR, arms),
        footL: lerp3(a.footL, b.footL, body), footR: lerp3(a.footR, b.footR, body),
        elbowL: lerp3(a.elbowL, b.elbowL, arms), elbowR: lerp3(a.elbowR, b.elbowR, arms),
        kneeL: lerp3(a.kneeL, b.kneeL, body), kneeR: lerp3(a.kneeR, b.kneeR, body),
        bat: mixBat(a.bat, b.bat, clamp(arms))
    };
    if (a.bat && b.bat && Math.max(a.bat.hands, b.bat.hands) > 1) {
        made.bat.grip = fromChest(made, lerp3(beforeChest(a), beforeChest(b), clamp(arms)));
    }
    return made;
}

// Where a pose has its bat in the body's own frame, and where a place in that is for a pose. Two hands on a bat go
// with the chest as it leans and turns, and a place part of the way from one to another is that as the chest sees it:
// the same part of the way over the ground is often inside the body, or behind it, with the arms bent through it
function beforeChest(made) {
    return inBody(made, made.bat.grip);
}

function fromChest(made, place) {
    return onBody(made, place[0], place[1], place[2]);
}

// How much of a move the part of the body that follows waits before it sets off
const FOLLOWS = .3;

// How high a foot is picked up to be put down somewhere else, in metres
const STEP_M = .1;

// A pose on its way from one to another as flow has it, with the feet stepping to where they are going instead of
// sliding there: each is picked up by as much as it has far to go
export function stepping(a, b, from, to, t) {
    const made = flow(a, b, from, to, t, false);
    if (t <= from || t >= to) {
        return made;
    }
    const gone = smooth(from, to - (to - from) * FOLLOWS, t);
    const up = STEP_M * 4 * gone * (1 - gone);
    const stepped = function (was, will, foot) {
        return [foot[0], foot[1] + up * smooth(.05, .3, Math.hypot(will[0] - was[0], will[2] - was[2])), foot[2]];
    };
    return Object.assign(made, { footL: stepped(a.footL, b.footL, made.footL),
        footR: stepped(a.footR, b.footR, made.footR) });
}

// A pose on its way from one to another between two times, in the order a body moves in: what leads sets off at once
// and is there early, and what follows sets off after it. The arms lead when they are thrown somewhere (armsLead), and
// otherwise the trunk and legs do, with the arms brought along after them; either way the arms carry a little past and
// settle, and the head comes round last. It is all there by the end
export function flow(a, b, from, to, t, armsLead) {
    if (t <= from) {
        return a;
    }
    if (t >= to) {
        return mix(a, b, 1);
    }
    const lag = (to - from) * FOLLOWS;
    const leads = smooth(from, to - lag, t);
    const follows = smooth(from + lag, to, t);
    return mixParts(a, b, armsLead ? follows : leads,
            armsLead ? settle(from, to, t, .08) : settle(from + lag, to, t, .08), smooth(from + lag * .5, to, t));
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

// A pose with the feet stepping the way the figure is going (way, to its left and in front of it) without the body
// turning to it, at a place in the pair of steps: each foot in turn is picked up and put down ahead while the other
// stays where it is on the grass, and the rest of the pose is left as it is
export function sidestepping(made, phase, way, amount) {
    const sin = Math.sin(phase);
    const cos = Math.cos(phase);
    const foot = function (place, side) {
        const ahead = .2 * amount * side * sin;
        return [place[0] + way[0] * ahead, place[1] + STEP_M * amount * Math.max(0, side * cos),
            place[2] + way[1] * ahead];
    };
    return Object.assign({}, made, { footL: foot(made.footL, 1), footR: foot(made.footR, -1) });
}

// Which way a runner's elbows point: behind them, where a standing figure's are out to the side
const RUNNING_ELBOW = [.25, -.4, -.9];

// A stride, at a place in its cycle: legs and arms swing against each other, and more the faster the figure goes.
// reach: how far in front of the hips a foot comes down, in metres, which is as far as the stride needs
export function running(phase, amount, reach) {
    const ahead = reach === undefined ? .5 * amount : reach;
    const sin = Math.sin(phase);
    const cos = Math.cos(phase);
    // An arm is bent and pumped: the hand comes up to the chest and in as it goes forward, and down past the hip as it
    // goes back
    const hand = function (side, forward) {
        return [side * (.25 - .08 * amount * Math.max(0, forward)), .86 + amount * (.255 + .135 * forward),
            .04 + amount * (.1 + .28 * forward)];
    };
    const elbow = function (side) {
        return lerp3(side > 0 ? STAND.elbowL : STAND.elbowR,
                [side * RUNNING_ELBOW[0], RUNNING_ELBOW[1], RUNNING_ELBOW[2]], amount);
    };
    return pose({
        hip: [0, BODY.hip - .05 * amount + .05 * amount * Math.abs(cos), 0], lean: .22 * amount,
        footL: [.11, BODY.ankle + .3 * amount * Math.max(0, cos), ahead * sin],
        footR: [-.11, BODY.ankle + .3 * amount * Math.max(0, -cos), -ahead * sin],
        handL: hand(1, -sin), handR: hand(-1, sin), elbowL: elbow(1), elbowR: elbow(-1)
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
// Down to a ball on the grass in front of them, a place in the figure's own space: on their haunches behind it with
// the knees apart, the back flat, and both hands to it between them, the throwing hand under it
export function stooping(ball) {
    const x = ball[0];
    const z = ball[2];
    return pose({
        hip: [x * .6, .4, z - .56], lean: 1.1, nod: -.1, handR: [x - .02, ball[1] + .03, z],
        handL: [x + .09, ball[1] + .06, z + .02], footL: [x * .6 + .24, BODY.ankle, z - .3],
        footR: [x * .6 - .24, BODY.ankle, z - .46], kneeL: [.5, .2, 1], kneeR: [-.5, .2, 1]
    });
}
// Up with the ball in the throwing hand, at the hip, with the eyes on where it's to go
export const BALL_IN_HAND = pose({
    hip: [0, .89, 0], lean: .1, handL: [.24, .93, .16], handR: [-.26, .97, .2], footL: [.16, BODY.ankle, .12],
    footR: [-.16, BODY.ankle, -.12]
});
// Side on with the arm drawn back to throw, the other pointing where it's to go and the weight on the back foot
export const DRAWN_BACK = pose({
    hip: [0, .85, -.08], lean: -.08, twist: -.8, look: .7, handL: [.14, 1.28, .52], handR: [-.36, 1.42, -.42],
    footL: [.1, BODY.ankle, .36], footR: [-.14, BODY.ankle, -.3], elbowR: [-.6, -.5, -.6]
});
export const THROWN = pose({
    hip: [0, .86, .15], lean: .5, twist: .5, handL: [.3, .9, -.2], handR: [-.12, 1.25, .62],
    footL: [.12, BODY.ankle, .5], footR: [-.12, BODY.ankle + .1, -.35]
});
export const STRETCHING = pose({
    hip: [0, .7, 0], lean: .8, handR: [-.3, .8, -.25], footL: [.11, BODY.ankle, .55],
    footR: [-.11, BODY.ankle + .05, -.5],
    bat: { grip: [.2, .4, .6], dir: [0, -.33, .94], face: [0, 1, 0], hands: 1 }
});

// How long somebody who leaps for joy crouches first, how long they are in the air and how high they go, how long
// after they start it is before they are bouncing on the spot in their own time, and how long before the arms come down
const LEAP_AT_MS = 110;
const LEAP_MS = 460;
const LEAP_M = .3;
const BOUNCING_AT_MS = 900;
const ARMS_DOWN_AT_MS = 1150;

// Leaping for joy, so long after it starts: a crouch with the arms swung back, a leap with them thrown up and the heels
// kicked up behind, a landing that the knees take, and then a bounce on the spot that dies away with the fists pumped
// in front, each figure's at its own place in the beat. Nobody stands with both arms up for long, though some keep one
// there
export function cheering(since, beat) {
    const seconds = since / 1000;
    const crouch = bump(0, LEAP_AT_MS, LEAP_AT_MS + 140, since);
    const air = clamp((since - LEAP_AT_MS) / LEAP_MS);
    const landed = since - LEAP_AT_MS - LEAP_MS;
    const squash = landed > 0 ? bump(0, 70, 380, landed) : 0;
    // On the spot afterwards: up off the toes, and down into the knees between
    const bouncing = smooth(BOUNCING_AT_MS, BOUNCING_AT_MS + 250, since) * (.35 + .65 * Math.exp(-seconds * .45));
    const hop = Math.sin(seconds * 6.4 + beat);
    // The arms go back as the knees bend and up as the feet leave the ground, a little past where they stay
    const up = settle(LEAP_AT_MS - 40, LEAP_AT_MS + 420, since, .07);
    const lowered = smooth(ARMS_DOWN_AT_MS, ARMS_DOWN_AT_MS + 450, since);
    const keeps = Math.sin(beat * 5) > .1 ? Math.sign(Math.sin(beat * 3)) : 0;
    const pump = .1 * smooth(.7, 1.1, seconds);
    const hand = function (side) {
        // The fists go one after the other once they are down in front
        const pumped = pump * Math.sin(seconds * 8 + beat + (side > 0 ? 0 : .9 + 2.2 * lowered));
        const thrown = lerp3([side * .3, .72, -.22], [side * .34, 1.87 + pumped, .05 + pumped * .6], up);
        return lerp3(thrown, [side * .26, 1.36 + pumped * 1.5, .3 + pumped], keeps === side ? 0 : lowered);
    };
    const kick = .16 * Math.sin(Math.PI * air);
    return pose({
        hip: [0, BODY.hip - .1 * crouch - .09 * squash - .04 * bouncing * Math.max(0, -hop), 0],
        lean: .18 * crouch - .1 * up + .04 * Math.sin(seconds * 4 + beat),
        nod: .25 * up * (1 - .7 * lowered) - .2 * crouch,
        twist: .25 * Math.sin(seconds * 2.2 + beat) * smooth(.5, 1.2, seconds),
        handL: hand(1), handR: hand(-1),
        footL: [.13, BODY.ankle + kick, -.5 * kick], footR: [-.13, BODY.ankle + kick * .7, -.35 * kick],
        lift: LEAP_M * 4 * air * (1 - air) + .1 * bouncing * Math.max(0, hop)
    });
}

// Where the ball of a catch is at a time, as the catcher will see it from where they take it, or put it down. A
// catcher still on the way there is going to where they will stand, so it's from there that the hands go to the ball,
// and not from wherever they have got to
export function caughtFrom(figure, playing, cue, when) {
    const ball = along(playing.ball, when);
    const stood = eased(playing.tracks[cue.actor], cue.t);
    const here = figure.root.position;
    return seenBy(figure, { x: here.x + ball.x - stood.x, y: ball.y, z: here.z + ball.z - stood.z });
}

// Going to a catch: the hands go to where the ball will be, the body after them, and all of it at full stretch along
// the ground when that is too far to reach standing
export function catching(figure, playing, cue) {
    const ball = caughtFrom(figure, playing, cue, cue.t);
    const away = Math.hypot(ball[0], ball[2]);
    const way = away < 1e-6 ? [0, 1] : [ball[0] / away, ball[2] / away];
    const hands = { handR: ball, handL: add3(ball, [.09, -.02, 0]) };
    const near = Math.min(away, .35);
    // The body goes towards the ball but stays behind it, so that the hands are out in front
    const behind = Math.min(way[1] * near, ball[2] - .34);
    const low = clamp((1 - ball[1]) * .7, 0, .6);
    // For one that comes down on top of them they step back, a foot behind the other, and don't lean away from it
    const back = Math.min(0, behind);
    const standing = pose(Object.assign({
        hip: [way[0] * near * .6, clamp(ball[1] - .1, .48, BODY.hip), behind],
        // The eyes are on the ball, which for one above the head means looking up
        nod: clamp((ball[1] - 1.5) * .6, -.2, .5),
        lean: clamp(ball[2] * .6, -.3, .8) + low, roll: -clamp(ball[0] * .5, -.6, .6),
        lift: clamp(ball[1] - 2.05, 0, .5),
        footL: [.2 + way[0] * near * .5, BODY.ankle, way[1] * near * .3 + back * .6],
        footR: [-.2 + way[0] * near * .5, BODY.ankle, way[1] * near * .3 + back * 1.3]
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
    // The face is where picking the bat up from the stance leaves it: open, and looking down at the off side
    bat: { grip: [-.2, .92, .18], dir: [-.6, .75, .28], face: [-.56, -.64, .53], hands: 2 }
});
// Standing easy once a stroke is played, with the bat in both hands in front and its toe near the ground
export const AT_EASE = pose({
    hip: [0, .9, -.03], lean: .1, twist: .12, look: TOWARDS_BOWLER - .2, footL: [.2, BODY.ankle, 0],
    footR: [-.2, BODY.ankle, 0],
    bat: { grip: [.06, .9, .22], dir: [-.28, -.95, .08], face: [1, 0, 0], hands: 2 }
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

// How far in from the ball the middle of a helmet is that it hits, and of the ribs, on the side the bowler is
const HELMET_M = .11;
const RIBS_M = .17;
// How high up the body from the hips the ribs are
const RIBS_UP = .3;

// A batter hit by a ball they got no bat on: as it hits them, and as they have recoiled from it a third of a second on,
// which is how a stroke's two ends are given. The body is stood so that the ball, in the batter's own space, finds the
// helmet of one ducking into it (where: HEAD) or the ribs of one who has jumped back from it (BODY), with the bat
// nowhere near
export function struck(where, ball) {
    const standing = function (body, up, across, bat, tucked) {
        const from = onBody(Object.assign({}, body, { hip: [0, 0, 0] }), across, up);
        const hip = [ball[0] - from[0] - (across ? 0 : HELMET_M), clamp(ball[1] - from[1], .56, BODY.hip - .04),
            ball[2] - from[2]];
        return grounded(pose(Object.assign({}, body, {
            hip: hip, footL: [hip[0] + .22, BODY.ankle, hip[2] + .04], footR: [hip[0] - .22, BODY.ankle, hip[2] + .04],
            handR: add3(hip, tucked),
            bat: { grip: add3(hip, bat.grip), dir: bat.dir, face: bat.face, hands: bat.hands }
        })));
    };
    if (where === "HEAD") {
        // The lower the ball, the further they have ducked, with the head turned away and the bat dropped in front
        const lean = clamp(.55 - (ball[1] - 1.42) * 1.5, .15, .7);
        const low = { grip: [.1, -.02, .34], dir: [-.25, -.9, .2], face: [.95, -.3, 0], hands: 2 };
        return [standing({ lean: lean, twist: -.35, roll: .12, look: .15 }, BODY.head, 0, low, [0, 0, .3]),
            // Knocked back off the ball, with the bottom hand come off the bat
            standing({ lean: lean - .3, twist: -.5, roll: .32, look: -.2 }, BODY.head + .1, 0,
                    { grip: [.16, -.12, .3], dir: [-.1, -.98, .15], face: [.95, -.3, 0], hands: 1 }, [-.2, .3, .3])];
    }
    // Up on the toes and arched away from it, with the bat held up inside the line it took
    const high = { grip: [.1, .5, .4], dir: [-.1, -.97, .2], face: [.97, -.1, 0], hands: 2 };
    return [Object.assign(standing({ lean: .08, twist: .25, roll: .14, look: TOWARDS_BOWLER - .5 }, RIBS_UP, RIBS_M,
            high, [0, .4, .3]), { lift: .05 }),
        // Folded over it, with the bottom hand gone to the ribs
        standing({ lean: .5, twist: .15, roll: .1, look: .2 }, RIBS_UP + .04, RIBS_M + .1,
                { grip: [.26, .06, .4], dir: [.05, -.99, .1], face: [.97, -.1, 0], hands: 1 }, [.16, .17, .32])];
}

// A batter who has given in to a blow, so long after: down on one knee with a hand to the helmet (where: HEAD), doubled
// up with a hand to the ribs (BODY), or bent over the hand that was hit, shaking it (HAND). The bat stays in the top
// hand, with its toe on the grass
export function hurting(where, since) {
    const seconds = since / 1000;
    const sway = Math.sin(seconds * 2.2);
    const leaning = function (grip) {
        return { grip: grip, dir: [.04, -.99, .06], face: [0, 0, 1], hands: 1 };
    };
    if (where === "HEAD") {
        return pose({
            hip: [0, .47, 0], lean: .5 + .04 * sway, look: .1, footL: [.3, BODY.ankle, .12],
            footR: [-.34, BODY.ankle, -.1], kneeR: [-.1, -.7, .7], handR: [-.15, 1.13, .42],
            elbowR: [-.8, -.3, .3], bat: leaning([.36, .78, .34])
        });
    }
    if (where === "BODY") {
        return pose({
            hip: [0, .8, -.06], lean: .72 + .04 * sway, look: .2, footL: [.2, BODY.ankle, 0],
            footR: [-.2, BODY.ankle, 0], handR: [.16, .91, .3], bat: leaning([.32, .76, .4])
        });
    }
    return pose({
        hip: [0, .86, -.03], lean: .38 + .03 * sway, look: -.15, footL: [.18, BODY.ankle, 0],
        footR: [-.18, BODY.ankle, 0], handR: [-.12, 1 + .035 * Math.sin(seconds * 15), .44],
        bat: leaning([.3, .78, .32])
    });
}

// Where the hands must be for the middle of the bat to be at a place
function gripFor(place, dir) {
    return add3(place, unit3(dir, [0, -1, 0]), -BAT.middle + BAT.grip + .05);
}

// How far a batter's body goes after the ball to get both hands to where the bat has to be, over their planted feet,
// and how far down to it. One who is standing up keeps their hips this far behind the front foot, or the back foot
// would have to come up beside it
const LEANS_OUT_M = .4;
const GETS_DOWN_M = .15;
const STAYS_BEHIND_M = .12;

// A pose with the hips moved as far as that so that the arms reach its bat. A batter who is standing up (upright, from
// not at all to as tall as they can) goes after the ball rather than down to it, so what is out of reach below them is
// made up along the ground, which takes a few goes, and they come down only for what is still out of reach then
function reachingOut(made, upright) {
    const moved = function (out, down) {
        return Object.assign({}, made, { hip: [made.hip[0] + out[0], made.hip[1] - down, made.hip[2] + out[1]] });
    };
    const furthest = Math.max(0, made.footL[0] - STAYS_BEHIND_M - made.hip[0]);
    let out = [0, 0];
    let down = 0;
    for (let i = 0; i < 6; i++) {
        const short = illHeld(moved(out, down));
        const far = Math.hypot(short[0], short[2]);
        const below = Math.max(0, short[1]);
        const more = far < 1e-6 ? 1 : 1 + upright * below / far;
        out = [out[0] - short[0] * more, out[1] - short[2] * more];
        const gone = Math.hypot(out[0], out[1]);
        if (gone > LEANS_OUT_M) {
            out = [out[0] * LEANS_OUT_M / gone, out[1] * LEANS_OUT_M / gone];
        }
        if (upright > 0) {
            out[0] = Math.min(out[0], furthest);
        }
        down = Math.min(GETS_DOWN_M, down + below * (1 - upright));
    }
    if (upright > 0) {
        down = Math.min(GETS_DOWN_M, down + Math.max(0, illHeld(moved(out, down))[1]));
    }
    return moved(out, down);
}

// How far below the shoulders a batter has the top hand on a straight bat, and how much less than that has them stand
// as tall as they can. A ball that keeps low has the hands well below, and one that gets up has them at the chest
const HANDS_BELOW_M = .3;
const STANDS_UP_OVER_M = .18;
// How far a batter's hips rise as they stand up, how high they get at most, how much of the lean over the ball's
// line goes, and how much more they lean in towards the bowler, which keeps the bat within reach from up there
const STANDS_UP_M = .13;
const TALLEST_HIP = .9;
const UNLEANS = .45;
const LEANS_IN = .75;

// How much a batter stands up out of the way they would play a stroke to have a bat where it must be, from not at all
// to as tall as they can. Only a straight bat has them do it, as a cross one is swung at the height of the hands
function standsUp(body, bat) {
    const shoulders = body.hip[1] + BODY.shoulder * Math.cos(body.lean);
    return clamp((bat.grip[1] + HANDS_BELOW_M - shoulders) / STANDS_UP_OVER_M)
            * smooth(.5, .9, -unit3(bat.dir, [0, -1, 0])[1]);
}

// How much of its length a leg is stretched to before the body gives, and how far a batter drags the back foot after
// them before they come down instead
const LEG_STRETCH = .99;
const DRAGS_M = .2;

// A pose with its feet where its legs can have them. The front foot is planted where the stroke put it and the back
// foot is dragged after the hips only so far, as a batter's is who goes a long way forward or stands up tall, so the
// hips come down until both legs reach
function grounded(made) {
    const legs = (BODY.thigh + BODY.shin) * LEG_STRETCH;
    const away = function (joint, foot) {
        return Math.hypot(foot[0] - joint[0], foot[2] - joint[2]);
    };
    // How high a hip can be over a foot that is so far from under it
    const over = function (foot, far) {
        return foot[1] + Math.sqrt(Math.max(0, legs * legs - far * far));
    };
    const front = onBody(made, BODY.halfHips, 0);
    const back = onBody(made, -BODY.halfHips, 0);
    const behind = away(back, made.footR);
    const down = Math.max(0, front[1] - over(made.footL, away(front, made.footL)),
            back[1] - over(made.footR, Math.max(0, behind - DRAGS_M)));
    const span = Math.sqrt(Math.max(0, legs * legs - Math.pow(back[1] - down - made.footR[1], 2)));
    const kept = behind > span ? span / behind : 1;
    return Object.assign({}, made, {
        hip: [made.hip[0], made.hip[1] - down, made.hip[2]],
        footR: [back[0] + (made.footR[0] - back[0]) * kept, made.footR[1], back[2] + (made.footR[2] - back[2]) * kept]
    });
}

// A right-hander's pose as a batter's who has turned round to bat left-handed, that far further to the off side, in the
// right-hander's own space: what was in front is behind, and left and right have changed over, with the hands on the bat
export function switched(made, across) {
    const flip = function (place) {
        return [place[0], place[1], across - place[2]];
    };
    const turned = function (way) {
        return [way[0], way[1], -way[2]];
    };
    // An axis that something turns about is seen in a mirror as one it turns the other way about
    const about = function (axis) {
        return [-axis[0], -axis[1], axis[2]];
    };
    const bat = made.bat && Object.assign({}, made.bat, {
        grip: flip(made.bat.grip), dir: turned(made.bat.dir), face: turned(made.bat.face), changed: 1
    });
    if (bat && bat.round) {
        bat.round = about(bat.round);
    }
    if (bat && bat.turns) {
        bat.turns = bat.turns.map(function (turn) {
            return [about(turn[0]), turn[1]];
        });
    }
    return Object.assign({}, made, {
        hip: flip(made.hip), twist: Math.PI - made.twist, roll: -made.roll, look: -made.look,
        handL: flip(made.handR), handR: flip(made.handL), footL: flip(made.footR), footR: flip(made.footL),
        elbowL: turned(made.elbowR), elbowR: turned(made.elbowL), kneeL: turned(made.kneeR),
        kneeR: turned(made.kneeL), bat: bat
    });
}

// How far to the off side a batter who is to meet a ball there moves as they turn round, to have it in front of them still
export function switchedAcross(ball) {
    return clamp(ball[2] + .4, .2, .8);
}

// Half way through turning round, square to the bowler and off the ground, with both hands together on the bat
export function turningRound(across) {
    return pose({
        hip: [0, .84, across / 2], lean: .3, twist: Math.PI / 2, look: 0, lift: .06,
        footL: [.05, BODY.ankle + .04, across / 2 - .16], footR: [-.05, BODY.ankle + .04, across / 2 + .16],
        kneeL: [1, .2, -.15], kneeR: [1, .2, .15],
        bat: { grip: [.3, .86, across / 2], dir: [.1, -.98, 0], face: [1, 0, 0], hands: 2, changed: .5 }
    });
}

// How far in front of a batter's planted foot the ball is as it hits the pad
const PAD_FRONT = .13;

// How far in front of where a batter stands, towards the bowler, and how far to the off side a ball has to be for them
// to swing a cross bat at it with their arms in front of them, by the stroke. To one nearer they go back and to leg first,
// to give themselves the room
const NEEDS_ROOM_M = { CUT: [-.25, .45], PULL: [0, .4], SWEEP: [.3, .25] };

// A pose as it is, somewhere else on the ground
function movedOver(made, by) {
    return Object.assign({}, made, { hip: add3(made.hip, by), handL: add3(made.handL, by), handR: add3(made.handR, by),
        footL: add3(made.footL, by), footR: add3(made.footR, by),
        bat: Object.assign({}, made.bat, { grip: add3(made.bat.grip, by) }) });
}

// The two ends of a stroke: the bat meeting the ball, and where it finishes. The ball's place is where the script
// has it when the bat is played, as the batter sees it. inside: whether a ball that is missed beats the inside edge,
// as one that goes on to bowl the batter does
export function stroke(kind, ball, inside, gloved) {
    const room = NEEDS_ROOM_M[kind];
    const giving = room ? [Math.min(0, ball[0] - room[0]), 0, Math.min(0, ball[2] - room[1])] : [0, 0, 0];
    if (giving[0] < 0 || giving[2] < 0) {
        // The room is made exactly, so that it isn't asked for again
        const clear = [Math.max(ball[0], room[0]), ball[1], Math.max(ball[2], room[1])];
        return stroke(kind, clear, inside, gloved).map(function (end) {
            return movedOver(end, giving);
        });
    }
    const stride = clamp(ball[0] - .15, .3, .85);
    const across = clamp(ball[2] - .15, -.1, .35);
    // The longer the stride, the further the head and the front shoulder go towards the ball with it
    const forward = {
        hip: [stride * .5, .76, across * .4 - .06], lean: .52, twist: .4, roll: -.05 - .3 * stride,
        look: TOWARDS_BOWLER - .2,
        footL: [stride, BODY.ankle, across], footR: [-.24, BODY.ankle, 0]
    };
    const back = {
        hip: [-.2, .86, -.02], lean: .3, twist: .6, look: TOWARDS_BOWLER, footL: [.06, BODY.ankle, .02],
        footR: [-.42, BODY.ankle, .05]
    };
    const played = function (body, dir, face, at) {
        // A ball that raps the gloves finds the hands where it would have found the middle of the bat
        const grip = gloved ? add3(at || ball, unit3(dir, [0, -1, 0]), -BAT.hands * .5) : gripFor(at || ball, dir);
        const bat = { grip: grip, dir: dir, face: face, hands: 2 };
        const upright = standsUp(body, bat);
        return grounded(reachingOut(pose(Object.assign({}, body, {
            hip: [body.hip[0], Math.min(body.hip[1] + STANDS_UP_M * upright, Math.max(body.hip[1], TALLEST_HIP)),
                body.hip[2]],
            lean: body.lean * (1 - UNLEANS * upright), roll: (body.roll || 0) * (1 + LEANS_IN * upright), bat: bat
        })), upright));
    };
    // A cross-batted stroke is played with the bat flat only to a ball at the chest, about 1.3m up. To one lower the
    // toe comes down to it, about a metre for each metre lower and no further than some 40 degrees, as no batter
    // crouches under a flat bat, or the bat would pass over the ball
    const drop = clamp(1.3 - ball[1], 0, .9);
    // A batter down on one knee or crouched for the ball stays up by so much for one that bounces, or it would be at
    // their face
    const rise = clamp((ball[1] - .55) * .8, 0, .3);
    const finished = function (body, grip, dir, face, round) {
        return pose(Object.assign({}, body, { bat: { grip: grip, dir: dir, face: face, hands: 2, round: round } }));
    };
    // A stroke that finishes with the bat swung on from the ball about one axis, and then brought round another
    const followed = function (body, grip, from, turns) {
        const axes = turns.map(function (turn) {
            return [unit3(turn[0], [0, 1, 0]), turn[1]];
        });
        const end = turnedBy(from.bat, axes);
        return grounded(pose(Object.assign({}, body, {
            bat: { grip: grip, dir: end.dir, face: end.face, hands: 2, turns: axes }
        })));
    };
    // The body a stroke off the front foot finishes with, which is as tall as it met the ball
    const through = function (from, changes) {
        return Object.assign({}, forward, {
            hip: [forward.hip[0], Math.max(forward.hip[1], from.hip[1]), forward.hip[2]]
        }, changes);
    };
    let met;
    switch (kind) {
        case "LEAVE":
            // The bat is taken up and out of the ball's way
            met = finished({
                hip: [stride * .35, .84, -.04], lean: .25, twist: .1, look: TOWARDS_BOWLER,
                footL: [stride * .7, BODY.ankle, 0], footR: [-.24, BODY.ankle, 0]
            }, [-.05, 1.3, .1], [-.3, .94, .12], [-.73, -.31, .61]);
            return [met, met];
        case "BACK":
            met = played(back, [-.12, -.99, 0], [.99, -.12, 0]);
            return [met, met];
        case "DRIVE": {
            met = played(forward, [-.15, -.99, 0], [.99, -.15, 0]);
            // The bat goes on up towards the bowler, and round over the front shoulder as the chest opens
            const body = through(met, { lean: Math.min(.3, met.lean), twist: 1 });
            return [met, followed(body, [stride * .5 + .37, body.hip[1] + .54, across * .4 - .1], met,
                    [[[.3, 0, .95], 2.6], [[0, 1, 0], 1.9]])];
        }
        case "LOFT": {
            met = played(Object.assign({}, forward, { lean: .35 }), [.22, -.97, 0], [.97, .22, 0]);
            const body = through(met, { lean: .05, twist: 1.2 });
            return [met, followed(body, [stride * .5 + .3, body.hip[1] + .64, across * .4 - .14], met,
                    [[[.3, 0, .95], 2.4], [[-.3, 1, 0], 1.8]])];
        }
        case "CUT":
            met = played(Object.assign({}, back, { lean: .45, twist: -.15 }), unit3([.2, -.12 - drop, .97]),
                    [.95, -.25, -.2]);
            return [met, finished(Object.assign({}, back, { lean: .4, twist: .5 }), [.1, 1.12, .32],
                    [.9, .2, .4], [.4, -.2, -.9])];
        case "PULL":
            met = played(Object.assign({}, back, { twist: 1.1, lean: .15, footL: [.16, BODY.ankle, -.22] }),
                    unit3([.55, .05 - drop, .83]), [.83, 0, -.55]);
            return [met, finished(Object.assign({}, back, { twist: 1.9, lean: .1, footL: [.16, BODY.ankle, -.22] }),
                    [-.02, 1.38, -.28], [-.6, .45, -.65], [-.6, 0, .75], [0, 1, 0])];
        case "SWEEP": {
            const kneeling = {
                hip: [.26, .5 + rise, 0], lean: .6, twist: .7, look: TOWARDS_BOWLER - .7,
                footL: [.62, BODY.ankle, .05], footR: [-.32, BODY.ankle, 0]
            };
            met = played(kneeling, [.75, -.3, .58], [.6, .2, -.75]);
            return [met, finished(Object.assign({}, kneeling, { twist: 1.4 }), [.14, .92 + rise, -.3], [-.3, .35, -.9],
                    [-.8, 0, .5])];
        }
        case "RAMP": {
            // Crouched low with the bat laid out towards the bowler, its face to the sky, and flicked up under the ball
            const crouched = {
                hip: [stride * .45, .6 + rise, across * .4 - .1], lean: .6, twist: .45, look: TOWARDS_BOWLER - .3,
                footL: [stride, BODY.ankle, across - .1], footR: [-.3, BODY.ankle, -.05]
            };
            met = played(crouched, [.93, -.32, .18], [.32, .94, 0]);
            // It comes down and under to get there, not over the top
            met.bat.round = [0, 0, 1];
            return [met, finished(Object.assign({}, crouched, { lean: .25, twist: .6 }),
                    [stride * .45 + .3, 1.2 + rise, .1], [.45, .88, .1], [-.88, .45, 0])];
        }
        case "REVERSE_SWEEP": {
            // Down on one knee as for a sweep, with the hands changed over on the bat
            // and it swung the other way, from leg to off
            const kneeling = {
                hip: [.26, .5 + rise, 0], lean: .6, twist: .35, look: TOWARDS_BOWLER - .5,
                footL: [.62, BODY.ankle, .05], footR: [-.32, BODY.ankle, 0]
            };
            met = played(kneeling, [.86, -.3, -.42], [.42, .15, .86]);
            // It comes down as it does to any ball before it is swept across, not over the top
            met.bat.round = [0, 0, 1];
            const ends = [met, finished(Object.assign({}, kneeling, { twist: -.35, look: TOWARDS_BOWLER - 1 }),
                    [.2, .95 + rise, .4], [-.2, .35, .9], [-.9, .1, -.2])];
            return ends.map(function (end) {
                return Object.assign({}, end, { bat: Object.assign({}, end.bat, { changed: 1 }) });
            });
        }
        case "SWITCH_HIT": {
            // They have turned round, and pull it as a left-hander does
            const across = switchedAcross(ball);
            return stroke("PULL", [ball[0], ball[1], across - ball[2]], inside).map(function (end) {
                return switched(end, across);
            });
        }
        case "PADDED": {
            // The front pad is where the ball is, and the bat is late: still coming down behind the pad and outside it as
            // the ball hits, and stopping there, so that there's no doubt which the ball hit
            const pad = [ball[0] - PAD_FRONT, BODY.ankle, ball[2] - .02];
            const planted = {
                hip: [pad[0] - .34, .76, pad[2] - .12], lean: .5, twist: .35, look: TOWARDS_BOWLER, footL: pad,
                footR: [Math.min(-.24, pad[0] - .62), BODY.ankle, 0], kneeL: [1, .3, .1]
            };
            const late = function (grip, dir) {
                return finished(planted, add3(pad, grip, 1), dir, [-dir[1], dir[0], 0]);
            };
            return [late([-.3, .86, .24], [-.78, -.6, .16]), late([-.2, .84, .27], [-.3, -.95, .08])];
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

// How long a stroke is held once the ball is met, and how long the batter takes to stand up out of it
const STROKE_HELD_MS = 720;
const STANDS_UP_MS = 800;

// How a batter stands and holds the bat at a time: in the stance, with the bat picked up as the ball is let go
// (released), and through a stroke if they play one: when the bat meets the ball (t), its kind, where the ball is then
// as the batter sees it, whether a ball that is missed beats the inside edge, and where the ball hits them, if it does
// (blow). It gives the pose, and how far the chest has turned by the end of the stroke
export function batting(released, played, t) {
    let made = mix(STANCE, BACKLIFT, smooth(released - 150, released + 260, t));
    if (!played) {
        return { pose: made, chest: 0 };
    }
    const met = played.ball;
    if (played.kind === "SWITCH_HIT") {
        // They jump round as the bowler lets it go, and pick the bat up as a left-hander
        const across = switchedAcross(met);
        made = keyed([[released - 260, STANCE], [released - 90, turningRound(across)],
            [released + 80, switched(STANCE, across)], [released + 260, switched(BACKLIFT, across)]], t);
    } else if (played.kind === "REVERSE_SWEEP") {
        // The hands change places as the bat is picked up
        const changed = smooth(released - 100, released + 260, t);
        made = Object.assign({}, made, { bat: Object.assign({}, made.bat, { changed: changed }) });
    }
    // A ball that hits the batter finds them, not the bat, unless it's the gloves it hits, on the bat they play
    const ends = played.blow && played.blow !== "HAND" ? struck(played.blow, met)
            : stroke(played.kind, met, played.inside, !!played.blow);
    // The feet and the body are where the stroke has them before the bat comes down, which is one swing of its own that
    // the hands make in front of the chest wherever that is
    const body = mix(mix(made, ends[0], smooth(played.t - 400, played.t - 60, t)), ends[1],
            smooth(played.t, played.t + 340, t));
    const seen = function (end) {
        return Object.assign({}, end.bat, { grip: beforeChest(end) });
    };
    const meets = seen(ends[0]);
    const bat = swung(seen(made), meets, ends[1] === ends[0] ? meets : seen(ends[1]), t - played.t);
    made = Object.assign({}, body, { bat: Object.assign({}, bat, { grip: fromChest(body, bat.grip) }) });
    // Nobody holds a stroke for long: they stand up out of it to see what has come of it
    return { pose: stepping(made, AT_EASE, played.t + STROKE_HELD_MS, played.t + STROKE_HELD_MS + STANDS_UP_MS, t),
        chest: ends[1].twist };
}
