// The bones of the 3D stage's figures (moments3d.js), without anything drawn: how big a body and a bat are, where a
// pose has the shoulders, and where the arms that reach for its hands or its bat have their elbows. It needs no
// three.js, so that the tests can measure a figure as it moves.

import { clamp, smooth, lerp3, add3, length3, unit3, dot3, cross3, square3, turned3, outOfBody } from "./sums.js";

export const BAT = { handle: .29, blade: .565, halfWidth: .054, grip: .07, hands: .12, middle: .6 };

export const BODY = {
    hip: .925, shoulder: .5, halfShoulders: .2, halfHips: .1, head: .72, upperArm: .29, forearm: .27, thigh: .43,
    shin: .43, ankle: .07
};

// ---- The body ----

// A direction in the body's own frame (left, up the spine, and the way the chest faces) as the figure has it, whose
// body rolls, leans forward and turns to its left, in that order
function outward(pose, way) {
    return turned3(turned3(turned3(way, [0, 0, 1], pose.roll), [1, 0, 0], pose.lean), [0, 1, 0], pose.twist);
}

// Where a part of the body is, given the pose's hips and how the body leans from them
export function onBody(pose, x, y, z) {
    return add3(pose.hip, outward(pose, [x, y, z || 0]));
}

// Where a place is from the hips in the body's own frame, which is onBody the other way round
export function inBody(pose, place) {
    return turned3(turned3(turned3(add3(place, pose.hip, -1), [0, 1, 0], -pose.twist), [1, 0, 0], -pose.lean),
            [0, 0, 1], -pose.roll);
}

// Where a pose's free hand goes: where the pose has it, unless that is inside the figure's own trunk or head, which it
// is kept out of
function clearOfBody(pose, hand) {
    const own = inBody(pose, hand);
    const clear = outOfBody(own, BODY.head);
    return length3(add3(clear, own, -1)) < 1e-9 ? hand : onBody(pose, clear[0], clear[1], clear[2]);
}

// ---- A limb ----

// How an arm or a leg bends from its joint to reach for a place, with its elbow or knee towards the pole: where that
// is, and where the hand or foot ends up, which is short of the place when that is out of reach
export function bent(joint, target, upper, lower, pole) {
    const away = add3(target, joint, -1);
    const to = unit3(away, [0, -1, 0]);
    const reach = clamp(length3(away), Math.abs(upper - lower) + .01, (upper + lower) * .999);
    const alongIt = (upper * upper + reach * reach - lower * lower) / (2 * reach);
    const out = Math.sqrt(Math.max(0, upper * upper - alongIt * alongIt));
    const side = square3(pole, to, square3([0, 0, 1], to, [1, 0, 0]));
    return { joint: joint, middle: add3(add3(joint, to, alongIt), side, out), end: add3(joint, to, reach) };
}

function arm(shoulder, hand, pole) {
    return bent(shoulder, hand, BODY.upperArm, BODY.forearm, pole);
}

// ---- Holding a bat ----

// Which way a bat's blade points and its face looks, at right angles to each other
export function squared(bat) {
    const dir = unit3(bat.dir, [0, -1, 0]);
    return { dir: dir, face: square3(bat.face, dir, square3([0, 0, 1], dir, [1, 0, 0])) };
}

// How far down the handle from the grip the left hand and the right one are. The left is at the top of it, unless the
// batter has changed hands
function heldAt(bat) {
    const changed = bat.changed || 0;
    return [BAT.hands * changed, BAT.hands * (1 - changed)];
}

// How far from a shoulder a hand can hold a bat, with the arm not quite straight, and how far a batter lets either hand
// get from its shoulder in playing a stroke, which leaves both elbows bent
const HOLDS_WITHIN = BODY.upperArm + BODY.forearm - .015;
const PLAYS_WITHIN = BODY.upperArm + BODY.forearm - .06;

// How far a bat has to be moved for each hand that is on it to be within a distance of its shoulder, as a vector
function tooFar(pose, shoulders, grip, dir, holds, both, within) {
    let moved = [0, 0, 0];
    for (let i = 0; i < 4; i++) {
        (both ? [1, -1] : [1]).forEach(function (side, hand) {
            const shoulder = onBody(pose, side * shoulders, BODY.shoulder);
            const at = add3(add3(grip, dir, holds[hand]), moved, 1);
            const from = add3(shoulder, at, -1);
            const over = length3(from) - within;
            if (over > 0) {
                moved = add3(moved, unit3(from, [0, 1, 0]), over);
            }
        });
    }
    return moved;
}

// How near to its own shoulder a hand can hold a bat, with the elbow bent as far as an elbow goes
const FOLDS_TO = .25;
// How far in front of the spine two hands on a bat are at the nearest, and how much further one is that is as high as the
// face, whose forearm is in front of that as well. Over its own shoulder a hand can go further back
const IN_FRONT = .18;
const PAST_THE_FACE = .08;

// How far a bat has to be moved for two hands to hold it in front of the batter's chest and clear of their head, and
// neither nearer to its own shoulder than an arm folds, as a vector
function tooNear(pose, shoulders, grip, dir, holds) {
    let moved = [0, 0, 0];
    for (let i = 0; i < 4; i++) {
        holds.forEach(function (down, hand) {
            const side = hand === 0 ? 1 : -1;
            const at = inBody(pose, add3(add3(grip, dir, down), moved));
            const high = smooth(BODY.shoulder, BODY.shoulder + .15, at[1]);
            const beside = smooth(.05, .25, side * at[0]);
            const behind = Math.max(0, (IN_FRONT + PAST_THE_FACE * high) * (1 - high * beside) - at[2]);
            const clear = outOfBody([at[0], at[1], at[2] + behind], BODY.head);
            const from = add3(clear, [side * shoulders, BODY.shoulder, 0], -1);
            const short = Math.max(0, FOLDS_TO - length3(from));
            const placed = add3(clear, unit3(add3(from, [-.4 * side, 0, .9], short), [0, 0, 1]), short);
            moved = add3(moved, outward(pose, add3(placed, at, -1)));
        });
    }
    return moved;
}

// How far a bat has to be moved for both arms of a pose that isn't a figure's yet to hold it as a batter does in
// playing a stroke, as a vector
export function illHeld(pose) {
    const dir = unit3(pose.bat.dir, [0, -1, 0]);
    const holds = heldAt(pose.bat);
    const near = tooNear(pose, BODY.halfShoulders, pose.bat.grip, dir, holds);
    return add3(near, tooFar(pose, BODY.halfShoulders, add3(pose.bat.grip, near), dir, holds, true, PLAYS_WITHIN));
}

// Which way the top hand's elbow points on a bat, in the body's own frame for a left arm: out from the shoulder, up and
// in front of the chest. Nowhere that two hands can hold a bat is an arm in line with this, or its elbow would swing
// round as the arm came past it
const TOP_ELBOW = unit3([.7, .4, .55]);

// Which way the bottom hand's elbow points on a bat, for a left arm and a chest that faces +z: it's tucked in below and
// behind it
const BOTTOM_ELBOW = [.35, -.85, -.35];

// How far back from the middle of the handle a gloved wrist is
const WRIST_M = .05;

// A figure's two arms in a pose, as bent has them (left and right), with its shoulders so far from the spine. A pose
// with a bat has how that is held as well: the top of its handle and the way it points and looks (bat), and where each
// glove goes round it and which way its back looks (left.fist, right.fist), or none for a hand that isn't holding it
export function armsOf(pose, shoulders) {
    const shoulderL = onBody(pose, shoulders, BODY.shoulder);
    const shoulderR = onBody(pose, -shoulders, BODY.shoulder);
    if (!pose.bat) {
        return { left: arm(shoulderL, clearOfBody(pose, pose.handL), pose.elbowL),
            right: arm(shoulderR, clearOfBody(pose, pose.handR), pose.elbowR) };
    }
    const turned = squared(pose.bat);
    const dir = turned.dir;
    const face = turned.face;
    const both = clamp(pose.bat.hands - 1);
    const changed = pose.bat.changed || 0;
    const holds = heldAt(pose.bat);
    // A bat further off than the arms are long is brought in to them, so that a hand never lets go of it
    const held = add3(pose.bat.grip, tooNear(pose, shoulders, pose.bat.grip, dir, holds), both);
    const grip = add3(held, tooFar(pose, shoulders, held, dir, holds, both > .5, HOLDS_WITHIN));
    // As coaches have it, the back of the top hand looks to mid-off, half way between where the bat's face does and the
    // off side, and the palms face each other, so the back of the bottom one looks the other way. For a batter who
    // has changed hands the off side is the other one
    const back = add3(cross3(dir, face), face, 1 - 2 * changed);
    // The top hand's elbow is out in front of its own shoulder and up, in the frame of the body, so that it goes with
    // the chest as that leans and opens and can't be bent behind it. The bottom hand's hangs down by the ribs
    const elbow = function (own, side, top) {
        const tucked = turned3([side * BOTTOM_ELBOW[0], BOTTOM_ELBOW[1], BOTTOM_ELBOW[2]], [0, 1, 0], pose.twist);
        const leading = outward(pose, [side * TOP_ELBOW[0], TOP_ELBOW[1], TOP_ELBOW[2]]);
        return lerp3(own, lerp3(tucked, leading, top), both);
    };
    const hold = function (shoulder, place, pole, side, holding) {
        const reached = arm(shoulder, place, pole);
        if (holding <= .9) {
            return reached;
        }
        // Where the forearm comes from is known only once the arm has been bent to the handle, and bending it again to the
        // wrist hardly changes that
        const wrist = unit3(add3(reached.middle, reached.end, -1), [0, 1, 0]);
        return Object.assign(arm(shoulder, add3(place, wrist, WRIST_M), pole),
                { fist: { at: place, back: unit3([side * back[0], side * back[1], side * back[2]], [0, 0, 1]) } });
    };
    // The top hand is the one nearer the bowler in the stance, and the other lets go for a bat carried or raised
    return {
        bat: { top: add3(grip, dir, -BAT.grip), dir: dir, face: face },
        left: hold(shoulderL, add3(grip, dir, holds[0]), elbow(pose.elbowL, 1, 1 - changed), 1, 1),
        right: hold(shoulderR, lerp3(clearOfBody(pose, pose.handR), add3(grip, dir, holds[1]), both),
                elbow(pose.elbowR, -1, changed), -1, both)
    };
}

// ---- Places ----

// A place on the ground, seen from where a figure stands and the way it faces, and measured by its size, so that a
// smaller figure reaches further in its own terms for the same place
export function seenBy(figure, place) {
    const x = place.x - figure.root.position.x;
    const z = place.z - figure.root.position.z;
    const cos = Math.cos(figure.heading);
    const sin = Math.sin(figure.heading);
    const size = figure.size;
    return [(x * cos - z * sin) * figure.mirror / size, (place.y - figure.root.position.y) / size,
        (x * sin + z * cos) / size];
}
