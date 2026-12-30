// The 3D stage's figures (moments3d.js): the bat, and a jointed figure that is posed by where its hands and feet go.

import * as THREE from "three";
import { clamp, smooth, lerp, lerp3, add3, unit3 } from "./sums.js";
import { mesh, shadow } from "./ground.js";

// ---- The bat ----

export const BAT = { handle: .29, blade: .565, halfWidth: .054, grip: .07, hands: .12, middle: .6 };

// A cricket bat, hanging down from the top of its handle at the origin, with its flat face towards +z: a round
// handle in a rubber grip, shoulders sloping out to a blade whose back rises to a spine, thickest a third of the
// way up from a rounded toe
function buildBat(sticker) {
    const bat = new THREE.Group();
    const willow = new THREE.Color(0xe9d4a4);
    const face = new THREE.Color(0xf1dfb4);
    const edge = new THREE.Color(0xdcc391);
    const badge = new THREE.Color(sticker);

    // The blade's outline at a place down it, from 0 at the shoulders to 1 at the toe, going round from one edge of
    // the face
    function ring(s) {
        const shoulder = Math.pow(Math.sin(Math.PI / 2 * clamp(s / .1)), .8);
        const toe = clamp((s - .93) / .07);
        const half = lerp(.02, BAT.halfWidth, shoulder) * Math.sqrt(1 - .5 * toe * toe);
        const swell = s < .67 ? smooth(.04, .67, s) : 1 - .7 * Math.pow(smooth(.67, 1, s), 1.3);
        const thin = 1 - .4 * toe * toe;
        const spine = (.022 + .04 * swell) * thin;
        const edges = (.015 + .009 * swell) * thin;
        const bow = .004 * shoulder;
        const y = -BAT.handle - s * BAT.blade;
        return [[-half, y, 0], [-half / 2, y, bow * .75], [0, y, bow], [half / 2, y, bow * .75], [half, y, 0],
            [half, y, -edges], [.007, y, -spine], [-.007, y, -spine], [-half, y, -edges]];
    }

    const rings = [];
    const down = [];
    for (let i = 0; i <= 30; i++) {
        // Closer together at the shoulders and the toe, where the shape changes fastest
        down.push(.5 - .5 * Math.cos(Math.PI * i / 30));
        rings.push(ring(down[i]));
    }
    const positions = [];
    const colours = [];
    const triangle = function (a, b, c, colour) {
        [a, b, c].forEach(function (point) {
            positions.push(point[0], point[1], point[2]);
            colours.push(colour.r, colour.g, colour.b);
        });
    };
    for (let i = 0; i < 30; i++) {
        for (let j = 0; j < 9; j++) {
            const k = (j + 1) % 9;
            const stickered = j >= 5 && j <= 7 && down[i] > .13 && down[i + 1] < .4;
            const colour = j < 4 ? face : j === 4 || j === 8 ? edge : stickered ? badge : j === 6 ? edge : willow;
            triangle(rings[i][j], rings[i][k], rings[i + 1][k], colour);
            triangle(rings[i][j], rings[i + 1][k], rings[i + 1][j], colour);
        }
    }
    [rings[0], rings[30]].forEach(function (end) {
        const middle = [0, end[0][1], -.012];
        for (let j = 0; j < 9; j++) {
            triangle(middle, end[j], end[(j + 1) % 9], edge);
        }
    });
    const blade = new THREE.BufferGeometry();
    blade.setAttribute("position", new THREE.Float32BufferAttribute(positions, 3));
    blade.setAttribute("color", new THREE.Float32BufferAttribute(colours, 3));
    // Each triangle has corners of its own, so the faces are flat and the edges and the spine are crisp
    blade.computeVertexNormals();
    bat.add(new THREE.Mesh(blade, new THREE.MeshLambertMaterial({ vertexColors: true, side: THREE.DoubleSide })));

    const part = function (radius, from, to, colour) {
        const cylinder = mesh(new THREE.CylinderGeometry(radius, radius, from - to, 10), colour);
        cylinder.position.y = (from + to) / 2;
        bat.add(cylinder);
    };
    // The cane of the handle, which runs down into the blade, its rubber grip, and the cap on its end
    part(.0155, 0, -BAT.handle - .04, 0xc9a773);
    part(.018, -.012, -BAT.handle + .025, sticker);
    part(.019, 0, -.014, 0xd8d8d8);
    // The splice, where the handle is let into the blade in a V, on the face and on the back
    [[.0052, .0052], [-.0235, -.033]].forEach(function (depth) {
        const splice = new THREE.BufferGeometry();
        splice.setAttribute("position", new THREE.Float32BufferAttribute([
            -.017, -BAT.handle + .005, depth[0], .017, -BAT.handle + .005, depth[0],
            0, -BAT.handle - .13, depth[1]], 3));
        splice.computeVertexNormals();
        bat.add(new THREE.Mesh(splice, new THREE.MeshLambertMaterial({ color: 0xb58a50, side: THREE.DoubleSide })));
    });
    return bat;
}

// ---- Figures ----

export const BODY = {
    hip: .925, shoulder: .5, halfShoulders: .2, halfHips: .1, head: .72, upperArm: .29, forearm: .27, thigh: .43,
    shin: .43, ankle: .07
};

// How a woman's figure differs: the whole of it a little shorter, scaled about the feet so that every pose still
// stands on the grass and reaches what it reaches for, and a little narrower at the shoulders
const WOMAN = { size: .93, shoulders: .9 };

const DOWN = new THREE.Vector3(0, -1, 0);
const to = new THREE.Vector3();
const pole = new THREE.Vector3();
const elbow = new THREE.Vector3();
const forearm = new THREE.Vector3();
const turned = new THREE.Quaternion();
const lower = new THREE.Quaternion();
const tilt = new THREE.Euler(0, 0, 0, "YXZ");
const basis = new THREE.Matrix4();
const corner = new THREE.Vector3();

// A figure standing at its origin and facing +z, with its left towards +x. Its body leans and turns from the hips,
// and each arm and leg bends in the middle to put its hand or foot where a pose wants it. What it wears says who
// it is: a batter's pads, gloves and helmet, a keeper's pads and gloves, an umpire's coat and hat
export function buildFigure(scene, kit) {
    const root = new THREE.Group();
    const body = new THREE.Group();
    root.add(body);
    const chest = new THREE.Mesh(new THREE.CapsuleGeometry(.165, .3, 4, 10), kit.shirt);
    chest.position.y = .29;
    chest.scale.z = .78;
    body.add(chest);
    if (kit.sponsor) {
        // The sponsor's name across the front of the shirt, bent a little round the chest
        const front = new THREE.Mesh(new THREE.CylinderGeometry(.168, .168, .1, 12, 1, true, -.85, 1.7),
                kit.sponsor);
        front.position.y = .36;
        front.scale.z = .8;
        body.add(front);
    }
    const head = new THREE.Group();
    head.position.y = BODY.head;
    body.add(head);
    head.add(new THREE.Mesh(new THREE.SphereGeometry(.105, 12, 10), kit.skin));
    // Hair over the top and back of the head, which shows below a cap and once a helmet is off
    const crop = new THREE.Mesh(new THREE.SphereGeometry(.112, 12, 8, 0, Math.PI * 2, 0, Math.PI * .5), kit.hair);
    crop.rotation.x = -.5;
    crop.position.y = .004;
    head.add(crop);
    // A woman's hair, tied back in a ponytail that shows below the cap or helmet, which only a women's match shows
    const hair = new THREE.Group();
    const tie = new THREE.Mesh(new THREE.SphereGeometry(.042, 8, 6), kit.hair);
    tie.position.set(0, -.01, -.1);
    hair.add(tie);
    const tail = new THREE.Mesh(new THREE.CapsuleGeometry(.03, .11, 4, 8), kit.hair);
    tail.position.set(0, -.085, -.118);
    tail.rotation.x = -.2;
    hair.add(tail);
    hair.visible = false;
    head.add(hair);
    let helmet = null;
    let helmetOff = null;
    if (kit.hat === "helmet") {
        // Made twice: one on the head, and one to hold up when a milestone has it taken off
        const make = function () {
            const made = new THREE.Group();
            const shell = new THREE.Mesh(new THREE.SphereGeometry(.128, 12, 10, 0, Math.PI * 2, 0, Math.PI * .62),
                    kit.cap);
            shell.position.y = .015;
            made.add(shell);
            const peak = new THREE.Mesh(new THREE.BoxGeometry(.2, .018, .1), kit.cap);
            peak.position.set(0, .03, .13);
            made.add(peak);
            const grille = new THREE.Mesh(new THREE.BoxGeometry(.17, .09, .015), kit.dark);
            grille.position.set(0, -.045, .125);
            made.add(grille);
            return made;
        };
        helmet = make();
        head.add(helmet);
        helmetOff = make();
        helmetOff.visible = false;
        root.add(helmetOff);
    } else {
        const wide = kit.hat === "wide";
        const crown = new THREE.Mesh(new THREE.CylinderGeometry(.1, .112, .075, 12), kit.cap);
        crown.position.y = .085;
        head.add(crown);
        const brim = wide ? new THREE.Mesh(new THREE.CylinderGeometry(.19, .19, .012, 16), kit.cap)
                : new THREE.Mesh(new THREE.BoxGeometry(.15, .012, .1), kit.cap);
        brim.position.set(0, .052, wide ? 0 : .13);
        head.add(brim);
    }

    const limb = function (upperLength, lowerLength, radius, upperColour, lowerColour) {
        const upper = new THREE.Group();
        const top = new THREE.Mesh(new THREE.CapsuleGeometry(radius, upperLength - radius, 4, 8), upperColour);
        top.position.y = -upperLength / 2;
        upper.add(top);
        const lowerPart = new THREE.Group();
        lowerPart.position.y = -upperLength;
        const bottom = new THREE.Mesh(new THREE.CapsuleGeometry(radius * .85, lowerLength - radius, 4, 8),
                lowerColour);
        bottom.position.y = -lowerLength / 2;
        lowerPart.add(bottom);
        upper.add(lowerPart);
        root.add(upper);
        return { upper: upper, lower: lowerPart, upperLength: upperLength, lowerLength: lowerLength };
    };
    const arm = function () {
        const made = limb(BODY.upperArm, BODY.forearm, .05, kit.shirt, kit.sleeves ? kit.shirt : kit.skin);
        const hand = new THREE.Mesh(new THREE.SphereGeometry(kit.gloves ? .062 : .045, 8, 6),
                kit.gloves || kit.skin);
        hand.position.y = -BODY.forearm;
        made.lower.add(hand);
        return made;
    };
    const leg = function () {
        const made = limb(BODY.thigh, BODY.shin, .078, kit.legs, kit.legs);
        const boot = new THREE.Mesh(new THREE.BoxGeometry(.1, .07, .25), kit.boots);
        boot.position.set(0, -BODY.shin - .03, .06);
        made.lower.add(boot);
        if (kit.pads) {
            // A pad covers the shin and stands up over the knee
            const pad = new THREE.Mesh(new THREE.CapsuleGeometry(.082, BODY.shin - .02, 4, 8), kit.pads);
            pad.position.set(0, -BODY.shin / 2 + .04, .025);
            pad.scale.z = .85;
            made.lower.add(pad);
        }
        return made;
    };
    const figure = {
        root: root, body: body, head: head, armL: arm(), armR: arm(), legL: leg(), legR: leg(), bat: null,
        handL: [0, 0, 0], handR: [0, 0, 0], heading: 0, mirror: 1, helmet: helmet, helmetOff: helmetOff,
        chest: chest, hair: hair, size: 1, shoulders: BODY.halfShoulders
    };
    if (kit.bat) {
        figure.bat = buildBat(kit.sticker);
        root.add(figure.bat);
    }
    figure.shadow = shadow(.4);
    root.add(figure.shadow);
    // What of it is skin and hair, which change with who it is
    figure.skin = [];
    figure.hairs = [];
    root.traverse(function (part) {
        if (part.material === kit.skin) {
            figure.skin.push(part);
        } else if (part.material === kit.hair) {
            figure.hairs.push(part);
        }
    });
    scene.add(root);
    return figure;
}

// Makes a figure whoever the script has it as: a woman or a man, as tall as they are, and with their skin and hair,
// whose materials paint gives for a colour. A script may not say how they look, and then they're plain
export function castAs(figure, woman, look, paint) {
    figure.size = (woman ? WOMAN.size : 1) * (look && look.height || 1);
    [[figure.skin, "skin"], [figure.hairs, "hair"]].forEach(function (some) {
        const material = paint(some[1], look && look[some[1]]);
        some[0].forEach(function (part) {
            part.material = material;
        });
    });
    figure.shoulders = BODY.halfShoulders * (woman ? WOMAN.shoulders : 1);
    figure.chest.scale.x = woman ? WOMAN.shoulders : 1;
    figure.hair.visible = woman;
}

// Bends an arm or a leg from its joint to reach for a place, with its elbow or knee towards the pole. It gives back
// where the hand or foot ends up, which is short of the place when that is out of reach
function bend(limb, joint, target, towards) {
    to.set(target[0] - joint[0], target[1] - joint[1], target[2] - joint[2]);
    const far = to.length();
    const a = limb.upperLength;
    const b = limb.lowerLength;
    const reach = clamp(far, Math.abs(a - b) + .01, (a + b) * .999);
    if (far < 1e-6) {
        to.copy(DOWN);
    } else {
        to.divideScalar(far);
    }
    const alongIt = (a * a + reach * reach - b * b) / (2 * reach);
    const out = Math.sqrt(Math.max(0, a * a - alongIt * alongIt));
    pole.set(towards[0], towards[1], towards[2]);
    pole.addScaledVector(to, -pole.dot(to));
    if (pole.lengthSq() < 1e-6) {
        pole.set(0, 0, 1).addScaledVector(to, -to.z);
    }
    pole.normalize();
    elbow.copy(to).multiplyScalar(alongIt).addScaledVector(pole, out);
    forearm.copy(to).multiplyScalar(reach).sub(elbow).normalize();
    limb.upper.position.set(joint[0], joint[1], joint[2]);
    limb.upper.quaternion.setFromUnitVectors(DOWN, elbow.normalize());
    lower.setFromUnitVectors(DOWN, forearm);
    limb.lower.quaternion.copy(limb.upper.quaternion).invert().multiply(lower);
    return [joint[0] + to.x * reach, joint[1] + to.y * reach, joint[2] + to.z * reach];
}

// Where a part of the body is, given the pose's hips and how the body leans from them
export function onBody(pose, x, y) {
    tilt.set(pose.lean, pose.twist, pose.roll);
    turned.setFromEuler(tilt);
    corner.set(x, y, 0).applyQuaternion(turned);
    return [pose.hip[0] + corner.x, pose.hip[1] + corner.y, pose.hip[2] + corner.z];
}

// Puts a figure in a pose
export function strike(figure, pose) {
    tilt.set(pose.lean, pose.twist, pose.roll);
    figure.body.position.set(pose.hip[0], pose.hip[1], pose.hip[2]);
    figure.body.quaternion.setFromEuler(tilt);
    figure.head.rotation.set(-pose.lean * .6, pose.look, 0);
    let handL = pose.handL;
    let handR = pose.handR;
    if (figure.bat) {
        const bat = pose.bat;
        const dir = unit3(bat.dir, [0, -1, 0]);
        // The face is square to the blade, as near to where the pose points it as that allows
        const dot = bat.face[0] * dir[0] + bat.face[1] * dir[1] + bat.face[2] * dir[2];
        const face = unit3(add3(bat.face, dir, -dot), [0, 0, 1]);
        const side = [-dir[1] * face[2] + dir[2] * face[1], -dir[2] * face[0] + dir[0] * face[2],
            -dir[0] * face[1] + dir[1] * face[0]];
        basis.set(side[0], -dir[0], face[0], 0, side[1], -dir[1], face[1], 0, side[2], -dir[2], face[2], 0,
                0, 0, 0, 1);
        figure.bat.quaternion.setFromRotationMatrix(basis);
        const top = add3(bat.grip, dir, -BAT.grip);
        figure.bat.position.set(top[0], top[1], top[2]);
        // The top hand is the one nearer the bowler in the stance, and the other lets go for a bat carried or raised
        handL = bat.grip;
        handR = lerp3(pose.handR, add3(bat.grip, dir, BAT.hands), clamp(bat.hands - 1));
    }
    figure.handL = bend(figure.armL, onBody(pose, figure.shoulders, BODY.shoulder), handL, pose.elbowL);
    figure.handR = bend(figure.armR, onBody(pose, -figure.shoulders, BODY.shoulder), handR, pose.elbowR);
    bend(figure.legL, onBody(pose, BODY.halfHips, 0), pose.footL, [.15, .2, 1]);
    bend(figure.legR, onBody(pose, -BODY.halfHips, 0), pose.footR, [-.15, .2, 1]);
}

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

// A place in a figure's own space, on the ground
export function fromFigure(figure, place) {
    const cos = Math.cos(figure.heading);
    const sin = Math.sin(figure.heading);
    const size = figure.size;
    const x = place[0] * figure.mirror * size;
    return {
        x: figure.root.position.x + x * cos + place[2] * size * sin, y: figure.root.position.y + place[1] * size,
        z: figure.root.position.z - x * sin + place[2] * size * cos
    };
}

// Where a ball held in a figure's bowling and catching hand is: in the fingers, at the end of the forearm, as the hand
// is as big as the ball and would hide it
const IN_FINGERS = .05;
export function ballInHand(figure) {
    // The arm hangs straight from the figure's root, so its two parts' turns are all there is between them
    forearm.copy(DOWN).applyQuaternion(figure.armR.lower.quaternion).applyQuaternion(figure.armR.upper.quaternion);
    return fromFigure(figure, add3(figure.handR, [forearm.x, forearm.y, forearm.z], IN_FINGERS));
}
