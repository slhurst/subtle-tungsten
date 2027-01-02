// A season's moment on the 3D stage (moments3d.js): the trophy, the confetti and the club's squad.

import * as THREE from "three";
import { smooth, bump, unit3, seeded } from "./sums.js";
import { along } from "./script.js";
import { BODY } from "./skeleton.js";
import { STAND, pose, mix, running } from "./poses.js";
import { place, finish } from "./actions.js";

// ---- A season's moment ----

// A trophy to be held up in both hands, its middle at the origin and its front towards +z: a shield on a wooden
// back for a league title, and a two-handled cup for the cup. `grip` is how far apart the hands hold it
export function buildTrophy(kind) {
    const trophy = new THREE.Group();
    const gold = new THREE.MeshLambertMaterial({ color: 0xffd040, emissive: 0x7a5200 });
    const silver = new THREE.MeshLambertMaterial({ color: 0xe8ecf0, emissive: 0x30343a });
    const wood = new THREE.MeshLambertMaterial({ color: 0x5b3418 });
    if (kind === "LEAGUE") {
        // A shield is flat across the top and comes round to a point
        const outline = function (width, height) {
            const shape = new THREE.Shape();
            shape.moveTo(-width / 2, height / 2);
            shape.lineTo(width / 2, height / 2);
            shape.lineTo(width / 2, height * .05);
            shape.quadraticCurveTo(width / 2, -height * .3, 0, -height / 2);
            shape.quadraticCurveTo(-width / 2, -height * .3, -width / 2, height * .05);
            shape.closePath();
            return shape;
        };
        const back = new THREE.Mesh(new THREE.ExtrudeGeometry(outline(.52, .62), { depth: .03, bevelEnabled: false }),
                wood);
        back.position.z = -.03;
        trophy.add(back);
        const face = new THREE.Mesh(new THREE.ExtrudeGeometry(outline(.4, .48), { depth: .02, bevelEnabled: false }),
                silver);
        face.position.y = .01;
        trophy.add(face);
        const boss = new THREE.Mesh(new THREE.CylinderGeometry(.085, .085, .02, 20), gold);
        boss.rotation.x = Math.PI / 2;
        boss.position.set(0, .05, .03);
        trophy.add(boss);
        trophy.userData.grip = .5;
    } else {
        // Turned from its foot up: a plinth, a stem, and a bowl that opens out to its lip
        const profile = [[0, -.3], [.1, -.3], [.1, -.22], [.07, -.2], [.025, -.17], [.022, -.08], [.05, -.04],
            [.105, .06], [.135, .2], [.15, .3], [.135, .3], [.1, .1], [0, .02]].map(function (point) {
            return new THREE.Vector2(point[0], point[1]);
        });
        const cup = new THREE.Mesh(new THREE.LatheGeometry(profile, 20), gold);
        cup.material.side = THREE.DoubleSide;
        trophy.add(cup);
        const plinth = new THREE.Mesh(new THREE.CylinderGeometry(.11, .12, .08, 20), wood);
        plinth.position.y = -.3;
        trophy.add(plinth);
        [-1, 1].forEach(function (side) {
            const handle = new THREE.Mesh(new THREE.TorusGeometry(.085, .014, 6, 14, Math.PI), gold);
            handle.rotation.z = -side * Math.PI / 2;
            handle.position.set(side * .125, .14, 0);
            trophy.add(handle);
        });
        trophy.userData.grip = .34;
    }
    // It is held by its lower half, so that held up it is clear of the captain's head
    trophy.children.forEach(function (part) {
        part.position.y += .1;
    });
    trophy.visible = false;
    return trophy;
}

export const CONFETTI = 420;

// Paper in the club's colours, fired up from either side of whoever is celebrating
export function buildConfetti() {
    const confetti = new THREE.InstancedMesh(new THREE.PlaneGeometry(.11, .065),
            new THREE.MeshBasicMaterial({ color: 0xffffff, side: THREE.DoubleSide }), CONFETTI);
    confetti.frustumCulled = false;
    confetti.visible = false;
    return confetti;
}

const paper = new THREE.Object3D();

// Where every piece of paper is so many seconds after it went up. Each piece's flight is made from the script's
// seed, so it is the same paper every time, at any speed and in any order of frames
export function flyConfetti(confetti, playing, about, seconds) {
    confetti.visible = seconds > 0;
    if (seconds <= 0) {
        return;
    }
    const random = seeded((playing.script.seed | 0) + 77);
    const out = unit3([about.x, 0, about.z], [1, 0, 0]);
    for (let i = 0; i < CONFETTI; i++) {
        const side = i % 2 ? 1 : -1;
        // A cannon each side, six metres along the line of the side
        const fromX = about.x - out[2] * side * 6;
        const fromZ = about.z + out[0] * side * 6;
        const round = random() * Math.PI * 2;
        const flat = 1 + random() * 4.5;
        const up = 9 + random() * 8;
        const since = seconds - random() * .5;
        const flutter = random() * 6.28;
        const spin = 3 + random() * 6;
        if (since <= 0) {
            paper.position.set(0, -5, 0);
        } else {
            // Paper is stopped by the air almost at once, and comes down slowly from where that leaves it
            const carried = .55 * (1 - Math.exp(-since / .55));
            const y = Math.max(.03, 1 + up * carried - 1.5 * since);
            const landed = y <= .03;
            // Each cannon fires in over the side, and its paper spreads as it goes
            const inwards = 4.3 * carried * side;
            const spread = 1.8 * flat * carried;
            paper.position.set(fromX + out[2] * inwards + Math.cos(round) * spread
                    + (landed ? 0 : .25 * Math.sin(since * 2.3 + flutter)), y,
                    fromZ - out[0] * inwards + Math.sin(round) * spread);
            paper.rotation.set(landed ? Math.PI / 2 : since * spin + flutter, flutter, landed ? 0 : since * spin * .7);
        }
        paper.updateMatrix();
        confetti.setMatrixAt(i, paper.matrix);
    }
    confetti.instanceMatrix.needsUpdate = true;
}

// One of the club's side in a season's moment: they jog as their tracks have them, and stand facing the middle of
// the ground for the trophy, where the cameras are, or out to the crowd when there's none. The captain carries the
// trophy and lifts it at its cue; the rest have their arms up from the celebration on, and until then clap over
// their heads as they go on a lap of honour
export function poseSquad(figure, playing, actor, number, t) {
    const track = playing.tracks[actor];
    const here = along(track, t);
    const out = Math.atan2(here.x, here.z);
    const lifted = playing.cues.TROPHY;
    figure.mirror = 1;
    const motion = place(figure, track, t, lifted ? out + Math.PI : out, .5);
    const run = smooth(.6, 4.5, motion.speed);
    let made = mix(STAND, running(motion.gone / 2.3 * 2 * Math.PI, run), smooth(0, .35, run));
    const party = playing.cues.CELEBRATE;
    const since = party ? (t - party.t - number * 45) / 1000 : -1;
    // Everyone jumps in their own time, and goes on jumping: half of each jump in the air, and the other half on the
    // grass with the knees taking the landing and bending for the next
    const beat = since * (5.2 + (number % 3) * .5) + number * 1.7;
    const hop = since > 0 ? Math.sin(beat * 1.6) * smooth(0, .3, since) : 0;
    const jump = .2 * Math.max(0, hop);
    const hip = [0, BODY.hip - .07 * Math.max(0, -hop), 0];
    if (lifted && lifted.actor === actor) {
        const grip = (playing.trophyGrip || .4) / 2;
        const pump = t > lifted.t ? .06 * Math.sin((t - lifted.t) / 1000 * 7) : 0;
        const aloft = pose({ hip: hip, lean: -.1, nod: .2, handL: [grip, 2.02 + pump, .12],
            handR: [-grip, 2.02 + pump, .12], lift: jump * .3 });
        // The knees bend, and the trophy goes down with them, before it goes up
        const dip = .09 * bump(lifted.t - 480, lifted.t - 160, lifted.t + 120, t);
        made = mix(Object.assign({}, made, { handL: [grip, 1.12 - dip, .3], handR: [-grip, 1.12 - dip, .3],
            hip: [made.hip[0], made.hip[1] - dip, made.hip[2]] }), aloft,
                smooth(lifted.t - 160, lifted.t + 400, t));
    } else if (since > 0) {
        const reach = .08 * Math.sin(beat * .5);
        made = mix(made, pose({
            hip: hip, lean: -.1 + .1 * Math.max(0, -hop), nod: .18, handL: [.34, 1.95 + reach, .05],
            handR: [-.34, 1.95 - reach, .05], lift: jump
        }), smooth(0, .3, since));
    } else if (!lifted) {
        const clap = .05 + .16 * Math.abs(Math.sin(t / 1000 * 6 + number));
        made = Object.assign({}, made, { handL: [clap, 1.9, .16], handR: [-clap, 1.9, .16] });
    }
    finish(figure, made);
}
