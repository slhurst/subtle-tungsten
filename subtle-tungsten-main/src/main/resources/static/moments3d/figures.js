// The 3D stage's figures (moments3d.js): the bat, and a jointed figure that is posed by where its hands and feet go.

import * as THREE from "three";
import { clamp, smooth, lerp, add3, cross3 } from "./sums.js";
import { mesh, shadow } from "./ground.js";
import { BAT, BODY, onBody, bent, armsOf } from "./skeleton.js";

// ---- The bat ----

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

// How a woman's figure differs: the whole of it a little shorter, scaled about the feet so that every pose still
// stands on the grass and reaches what it reaches for, and a little narrower at the shoulders
const WOMAN = { size: .93, shoulders: .9 };

// How far round a helmet's opening goes to each side of straight ahead, in radians
const FACE_OPEN = .95;

const DOWN = new THREE.Vector3(0, -1, 0);
const along = new THREE.Vector3();
const forearm = new THREE.Vector3();
const lower = new THREE.Quaternion();
const tilt = new THREE.Euler(0, 0, 0, "YXZ");
const basis = new THREE.Matrix4();

// A left hand's batting glove closed round a handle that runs through its origin, with the top of the handle towards +y:
// the back of the hand at +z, the fingers' padded rolls going round the other side, and the thumb down towards the blade.
// A right hand's is its mirror image
function buildFist(colour) {
    const fist = new THREE.Group();
    const back = new THREE.Mesh(new THREE.CapsuleGeometry(.036, .03, 4, 10), colour);
    back.scale.set(1.1, 1, .6);
    back.position.z = .032;
    fist.add(back);
    [-.037, -.012, .013, .038].forEach(function (y) {
        const finger = new THREE.Mesh(new THREE.TorusGeometry(.029, .0135, 6, 12, Math.PI * 1.3), colour);
        // Laid flat, with the gap in the ring on the wrist's side
        finger.rotation.set(Math.PI / 2, 0, Math.PI * .85);
        finger.scale.set(1, 1, .95);
        finger.position.y = y;
        fist.add(finger);
    });
    const thumb = new THREE.Mesh(new THREE.CapsuleGeometry(.014, .04, 4, 8), colour);
    thumb.position.set(-.03, -.04, -.004);
    thumb.rotation.x = .5;
    fist.add(thumb);
    fist.visible = false;
    return fist;
}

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
            // The shell is open at the front below the peak, where the face is, and comes down over the ears and neck
            [[0, Math.PI * 2, 0, .46], [Math.PI / 2 + FACE_OPEN, 2 * (Math.PI - FACE_OPEN), .46, .22]]
                    .forEach(function (band) {
                        const shell = new THREE.Mesh(new THREE.SphereGeometry(.128, 16, 8, band[0], band[1],
                                Math.PI * band[2], Math.PI * band[3]), kit.cap);
                        shell.position.y = .015;
                        made.add(shell);
                    });
            const peak = new THREE.Mesh(new THREE.BoxGeometry(.2, .018, .1), kit.cap);
            peak.position.set(0, .03, .13);
            made.add(peak);
            // The grille's bars, bent round the face from one side of the shell to the other, with the face seen
            // between them, and the two that hold them together
            [[-.018, .134], [-.05, .134], [-.082, .124]].forEach(function (bar) {
                const across = new THREE.Mesh(new THREE.TorusGeometry(bar[1], .0045, 5, 14, 2 * FACE_OPEN + .3),
                        kit.steel);
                // A torus lies upright from +x round to +y, so it's laid flat with its middle to the front
                across.rotation.set(Math.PI / 2, 0, Math.PI / 2 - FACE_OPEN - .15);
                across.position.y = bar[0];
                made.add(across);
            });
            [-.4, .4].forEach(function (round) {
                const down = new THREE.Mesh(new THREE.CylinderGeometry(.004, .004, .068, 5), kit.steel);
                down.position.set(Math.sin(round) * .131, -.05, Math.cos(round) * .131);
                made.add(down);
            });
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
    const arm = function (left) {
        const made = limb(BODY.upperArm, BODY.forearm, .05, kit.shirt, kit.sleeves ? kit.shirt : kit.skin);
        const hand = new THREE.Mesh(new THREE.SphereGeometry(kit.gloves ? .062 : .045, 8, 6),
                kit.gloves || kit.skin);
        hand.position.y = -BODY.forearm;
        made.lower.add(hand);
        made.hand = hand;
        if (kit.bat) {
            made.fist = buildFist(kit.gloves);
            made.fist.scale.x = left ? 1 : -1;
            root.add(made.fist);
            // The glove's cuff, over the wrist
            const cuff = new THREE.Mesh(new THREE.CylinderGeometry(.052, .044, .07, 10), kit.gloves);
            cuff.position.y = -BODY.forearm + .035;
            made.lower.add(cuff);
        }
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
        root: root, body: body, head: head, armL: arm(true), armR: arm(false), legL: leg(), legR: leg(), bat: null,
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

// Draws an arm or a leg as its bones are bent (skeleton.js)
function draw(limb, bones) {
    const between = function (into, from, to) {
        return into.set(to[0] - from[0], to[1] - from[1], to[2] - from[2]).normalize();
    };
    limb.upper.position.set(bones.joint[0], bones.joint[1], bones.joint[2]);
    limb.upper.quaternion.setFromUnitVectors(DOWN, between(along, bones.joint, bones.middle));
    lower.setFromUnitVectors(DOWN, between(along, bones.middle, bones.end));
    limb.lower.quaternion.copy(limb.upper.quaternion).invert().multiply(lower);
    return bones.end;
}

// Turns a part of a figure so that its own +y and +z point the given ways, which are at right angles
function orient(part, up, front) {
    const side = cross3(up, front);
    basis.set(side[0], up[0], front[0], 0, side[1], up[1], front[1], 0, side[2], up[2], front[2], 0, 0, 0, 0, 1);
    part.quaternion.setFromRotationMatrix(basis);
}

// Draws an arm, with its glove round the bat's handle if it's holding it. An arm that isn't, or only partly as it lets
// go, has its open hand there instead
function drawArm(limb, bones, up) {
    if (limb.fist) {
        limb.hand.visible = !bones.fist;
        limb.fist.visible = !!bones.fist;
        if (bones.fist) {
            orient(limb.fist, up, bones.fist.back);
            limb.fist.position.set(bones.fist.at[0], bones.fist.at[1], bones.fist.at[2]);
        }
    }
    return draw(limb, bones);
}

const onHead = new THREE.Vector3();
const asHead = new THREE.Quaternion();
const UPRIGHT = new THREE.Quaternion();

// Shows a batter's helmet on their head, or off it by so much of the way to being held up over the right hand. It
// leaves the head from where it was on it, turned as it was, so that it is taken off and doesn't jump. The figure has
// to be in its pose already
export function holdHelmet(figure, off) {
    figure.helmet.visible = off <= 0;
    figure.helmetOff.visible = off > 0;
    if (off > 0) {
        onHead.copy(figure.head.position).applyQuaternion(figure.body.quaternion).add(figure.body.position);
        asHead.copy(figure.body.quaternion).multiply(figure.head.quaternion);
        figure.helmetOff.position.set(figure.handR[0], figure.handR[1] + .1, figure.handR[2]).lerp(onHead, 1 - off);
        figure.helmetOff.quaternion.copy(asHead).slerp(UPRIGHT, off);
    }
}

// Puts a figure in a pose
export function strike(figure, pose) {
    tilt.set(pose.lean, pose.twist, pose.roll);
    figure.body.position.set(pose.hip[0], pose.hip[1], pose.hip[2]);
    figure.body.quaternion.setFromEuler(tilt);
    figure.head.rotation.set(-pose.lean * .6 - pose.nod, pose.look, 0);
    const arms = armsOf(pose, figure.shoulders);
    let up = null;
    if (arms.bat) {
        up = [-arms.bat.dir[0], -arms.bat.dir[1], -arms.bat.dir[2]];
        orient(figure.bat, up, arms.bat.face);
        figure.bat.position.set(arms.bat.top[0], arms.bat.top[1], arms.bat.top[2]);
    }
    figure.handL = drawArm(figure.armL, arms.left, up);
    figure.handR = drawArm(figure.armR, arms.right, up);
    const leg = function (limb, side, foot, knee) {
        draw(limb, bent(onBody(pose, side * BODY.halfHips, 0), foot, BODY.thigh, BODY.shin, knee));
    };
    leg(figure.legL, 1, pose.footL, pose.kneeL);
    leg(figure.legR, -1, pose.footR, pose.kneeR);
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
