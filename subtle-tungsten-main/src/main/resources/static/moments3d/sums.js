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
