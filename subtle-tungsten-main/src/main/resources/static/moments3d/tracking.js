// The 3D stage's ball-tracking (moments3d.js): the tubes it draws of the ball's path, and the colours and words of
// what it judged.

import * as THREE from "three";
import { BALL_RADIUS } from "./sums.js";
import { along } from "./script.js";

// ---- Ball-tracking ----

export const TRACKED = { real: 0xe2382d, projected: 0x52b6ff, out: "#d93a2f", notOut: "#2e9e55", call: "#e89b1c" };
export const JUDGED = {
    IN_LINE: "In line", OUTSIDE_OFF: "Outside off", OUTSIDE_LEG: "Outside leg", HITTING: "Hitting",
    MISSING: "Missing", UMPIRES_CALL: "Umpire\u2019s call"
};

// The colour of one of ball-tracking's three judgements, as television has them: red for one that leaves the
// batter out, green for one that saves them, and amber where the umpire's decision stands. Pitching outside off
// saves nobody, but being struck there does
export function judgedColour(judgement, struck) {
    return judgement === "UMPIRES_CALL" ? TRACKED.call
            : judgement === "OUTSIDE_LEG" || judgement === "MISSING" || struck && judgement === "OUTSIDE_OFF"
                    ? TRACKED.notOut : TRACKED.out;
}

// A stretch of the ball's path as a tube as wide as the ball, which can be shown up to any time along it
export function buildTube(keys, colour) {
    const lengths = [0];
    for (let i = 1; i < keys.length; i++) {
        lengths.push(lengths[i - 1] + Math.hypot(keys[i].x - keys[i - 1].x, keys[i].y - keys[i - 1].y,
                keys[i].z - keys[i - 1].z));
    }
    const curve = new THREE.CatmullRomCurve3(keys.map(function (key) {
        return new THREE.Vector3(key.x, Math.max(key.y, BALL_RADIUS), key.z);
    }));
    const segments = Math.max(8, keys.length * 3);
    const tube = new THREE.Mesh(new THREE.TubeGeometry(curve, segments, BALL_RADIUS, 10, false),
            new THREE.MeshBasicMaterial({ color: colour, transparent: true, opacity: .9 }));
    tube.frustumCulled = false;
    return { mesh: tube, track: { keys: keys, gone: lengths }, segments: segments };
}

// Shows a tube as far as the ball has got at a time
export function revealTube(tube, t) {
    const lengths = tube.track.gone;
    const share = along(tube.track, t).gone / (lengths[lengths.length - 1] || 1);
    tube.mesh.geometry.setDrawRange(0, Math.round(share * tube.segments) * 60);
    tube.mesh.visible = t > tube.track.keys[0].t;
}
