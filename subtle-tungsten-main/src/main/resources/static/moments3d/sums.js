// The 3D stage's sums (moments3d.js): the pitch's measures, in metres, and the arithmetic every part of the stage
// shares.

export const STUMPS_Z = 10.06;
export const CREASE_Z = STUMPS_Z - 1.22;
export const BALL_RADIUS = .036;
export const GRAVITY = 9.8;

// ---- Sums ----

export function clamp(x, low, high) {
    return Math.max(low === undefined ? 0 : low, Math.min(high === undefined ? 1 : high, x));
}

// Eases from 0 at a to 1 at b
export function smooth(a, b, x) {
    const t = clamp((x - a) / (b - a));
    return t * t * (3 - 2 * t);
}

// Eases from 0 at a to 1 at b as smooth does, but gets there in half the time, carries on past by so much of the way
// (over) and comes back to rest, which is how an arm that is thrown up, or a body that lands, comes to be still
export function settle(a, b, x, over) {
    const t = clamp((x - a) / (b - a));
    const past = over === undefined ? .1 : over;
    return t < .5 ? (1 + past) * smooth(0, .5, t) : 1 + past * (1 - smooth(.5, 1, t));
}

// Rises from 0 at a to 1 at its peak and falls back to 0 at b, easing at each, for what comes and goes: a crouch
// before a jump, a nod
export function bump(a, peak, b, x) {
    return x < peak ? smooth(a, peak, x) : 1 - smooth(peak, b, x);
}

export function lerp(a, b, t) {
    return a + (b - a) * t;
}

export function lerp3(a, b, t) {
    return [lerp(a[0], b[0], t), lerp(a[1], b[1], t), lerp(a[2], b[2], t)];
}

export function add3(a, b, scale) {
    const k = scale === undefined ? 1 : scale;
    return [a[0] + b[0] * k, a[1] + b[1] * k, a[2] + b[2] * k];
}

export function length3(a) {
    return Math.hypot(a[0], a[1], a[2]);
}

export function unit3(a, otherwise) {
    const length = length3(a);
    return length < 1e-6 ? otherwise : [a[0] / length, a[1] / length, a[2] / length];
}

export function dot3(a, b) {
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
}

export function cross3(a, b) {
    return [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
}

// The direction nearest to one that is at right angles to another, which has a length of one
export function square3(a, to, otherwise) {
    return unit3(add3(a, to, -dot3(a, to)), otherwise);
}

// A vector turned by an angle about an axis, which has a length of one
export function turned3(a, axis, angle) {
    const cos = Math.cos(angle);
    const sin = Math.sin(angle);
    const round = cross3(axis, a);
    const alongIt = dot3(axis, a) * (1 - cos);
    return [a[0] * cos + round[0] * sin + axis[0] * alongIt, a[1] * cos + round[1] * sin + axis[1] * alongIt,
        a[2] * cos + round[2] * sin + axis[2] * alongIt];
}

// The one turn that takes a pair of directions at right angles to each other to another such pair: the axis it is
// about and its angle, the short way round. Something turned part of that angle about that axis is part of the way
// from the one to the other without changing shape, as two directions each moved part of the way are not
export function turnBetween(from, fromSide, to, toSide) {
    const fromThird = cross3(from, fromSide);
    const toThird = cross3(to, toSide);
    // What the two frames give of the turn: twice its axis by the sine of its angle, and the angle's cosine
    const twice = add3(add3(cross3(from, to), cross3(fromSide, toSide)), cross3(fromThird, toThird));
    const cos = (dot3(from, to) + dot3(fromSide, toSide) + dot3(fromThird, toThird) - 1) / 2;
    const sin = length3(twice) / 2;
    if (sin > 1e-5) {
        return { axis: [twice[0] / 2 / sin, twice[1] / 2 / sin, twice[2] / 2 / sin], angle: Math.atan2(sin, cos) };
    }
    if (cos > 0) {
        return { axis: [0, 1, 0], angle: 0 };
    }
    // Half a turn, whose axis is half way between any direction and where it takes it, unless that is straight back
    const halves = [add3(from, to), add3(fromSide, toSide), add3(fromThird, toThird)].sort(function (a, b) {
        return length3(b) - length3(a);
    });
    return { axis: unit3(halves[0], [0, 1, 0]), angle: Math.PI };
}

// The angle between two headings, the short way round
export function turn(from, to) {
    let by = (to - from) % (2 * Math.PI);
    if (by > Math.PI) {
        by -= 2 * Math.PI;
    } else if (by < -Math.PI) {
        by += 2 * Math.PI;
    }
    return by;
}

// How near a hand may come to the spine, to the side of it and in front of or behind it, and how near to the middle of
// the head, in metres: the chest or a helmet and the hand's own size. And how far forwards of the middle of either a
// hand that is deep inside is taken to be, so that it comes out at the front
const TRUNK_CLEAR_M = [.2, .17];
const HEAD_CLEAR_M = .19;
const OUT_AT_THE_FRONT_M = .1;

// Where a hand goes that is sent to a place, measured from the hips in the body's own frame (left, up the spine, and
// the way the chest faces): there, unless that is inside the figure's own trunk or head, and then the nearest place
// outside. A pose on its way from one to another can ask for that, as when the hands set off for a ball before the
// body has made room for them. A place just inside is moved straight out, so a hand that brushes the body doesn't
// jump, and one deep inside comes out in front of the body and not behind it
export function outOfBody(hand, headAt) {
    let x = hand[0];
    let y = hand[1];
    let z = hand[2];
    // The trunk is as wide as this from the hips to the shoulders, and narrows to nothing below and above them
    const girth = smooth(-.14, .02, y) * (1 - smooth(headAt - .22, headAt - .1, y));
    if (girth > 0) {
        const wide = TRUNK_CLEAR_M[0] * girth;
        const deep = TRUNK_CLEAR_M[1] * girth;
        const inside = Math.hypot(x / wide, z / deep);
        if (inside < 1) {
            const front = z + OUT_AT_THE_FRONT_M * girth * (1 - inside);
            const far = Math.hypot(x / wide, front / deep);
            x = far < 1e-6 ? 0 : x / far;
            z = far < 1e-6 ? deep : front / far;
        }
    }
    const inside = Math.hypot(x, y - headAt, z) / HEAD_CLEAR_M;
    if (inside < 1) {
        const front = z + OUT_AT_THE_FRONT_M * (1 - inside);
        const far = Math.hypot(x, y - headAt, front) / HEAD_CLEAR_M;
        if (far < 1e-6) {
            return [0, headAt, HEAD_CLEAR_M];
        }
        return [x / far, headAt + (y - headAt) / far, front / far];
    }
    return [x, y, z];
}

// A seed from what something is, so that it's drawn alike wherever it's the same
export function seedOf(text) {
    let seed = 7;
    for (let i = 0; i < text.length; i++) {
        seed = Math.imul(seed, 31) + text.charCodeAt(i) | 0;
    }
    return seed;
}

// The same numbers every time for a seed, so a moment looks the same whenever it's replayed
export function seeded(seed) {
    return function () {
        seed = seed + 0x6D2B79F5 | 0;
        let t = Math.imul(seed ^ seed >>> 15, 1 | seed);
        t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t;
        return ((t ^ t >>> 14) >>> 0) / 4294967296;
    };
}
