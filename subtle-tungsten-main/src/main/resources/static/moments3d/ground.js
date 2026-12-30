// The 3D stage's ground (moments3d.js): the middle, the stands, the crowd, the boards and the trees around it, and
// the stumps with how they fly.

import * as THREE from "three";
import { STUMPS_Z, CREASE_Z, GRAVITY, clamp, smooth, unit3, seeded } from "./sums.js";
import { PLAIN, ROW_DEPTH, SEAT_WIDTH, along, shapeOf, STAND_WALL, ropeAt, innerOf } from "./script.js";

// The most spectators drawn. A bigger crowd is drawn as fewer, wider figures, which from across a ground look the same
const CROWD_MOST = 20000;

// ---- The ground ----

export function mesh(geometry, colour, options) {
    return new THREE.Mesh(geometry, new THREE.MeshLambertMaterial(Object.assign({ color: colour }, options)));
}

function flat(geometry, colour, y) {
    const part = mesh(geometry, colour);
    part.rotation.x = -Math.PI / 2;
    part.position.y = y;
    return part;
}

// The middle, which is the same at every ground: the square, the pitch and its creases
export function buildMiddle() {
    const middle = new THREE.Group();
    middle.add(flat(new THREE.PlaneGeometry(22, 26), 0x5aa650, .005));
    middle.add(flat(new THREE.PlaneGeometry(3.05, 2 * STUMPS_Z + 2.6), 0xcdb98a, .01));
    [-1, 1].forEach(function (end) {
        // The popping crease, the bowling crease and the two return creases
        [[3.05, .05, 0, CREASE_Z], [2.64, .05, 0, STUMPS_Z], [.05, 2.44, 1.32, STUMPS_Z - .2],
            [.05, 2.44, -1.32, STUMPS_Z - .2]].forEach(function (line) {
            const crease = flat(new THREE.PlaneGeometry(line[0], line[1]), 0xffffff, .015);
            crease.position.x = line[2];
            crease.position.z = end * line[3];
            middle.add(crease);
        });
    });
    return middle;
}

// A colour the script or the setting names, or the one given when it names none that can be read
export function colourOf(named, otherwise) {
    return typeof named === "string" && /^#[0-9a-f]{6}$/i.test(named) ? named : otherwise;
}

// A band round the ground between two bearings, in radians, whose cross-section is the given [radius, height] points
function band(points, from, sweep, colour) {
    const profile = points.map(function (point) {
        return new THREE.Vector2(point[0], point[1]);
    });
    return mesh(new THREE.LatheGeometry(profile, Math.max(3, Math.ceil(sweep * 180 / Math.PI / 4)), from, sweep),
            colour, { side: THREE.DoubleSide });
}

// Many of one box, each put where and how `each` says by setting up the Object3D it is given
function boxes(size, colour, count, each) {
    const made = new THREE.InstancedMesh(new THREE.BoxGeometry(size[0], size[1], size[2]),
            new THREE.MeshLambertMaterial({ color: colour }), count);
    const at = new THREE.Object3D();
    for (let i = 0; i < count; i++) {
        at.position.set(0, 0, 0);
        at.rotation.set(0, 0, 0);
        at.scale.set(1, 1, 1);
        each(at, i);
        at.updateMatrix();
        made.setMatrixAt(i, at.matrix);
    }
    return made;
}

// The scaffolding round a stand that is being built or extended: poles behind it and at its ends, tied by rails
function buildScaffold(surround, from, sweep, radius, height) {
    const poles = Math.max(2, Math.round(sweep * radius / 3.5) + 1);
    surround.add(boxes([.14, height, .14], 0x6f7780, poles, function (at, i) {
        const angle = from + sweep * i / (poles - 1);
        at.position.set(radius * Math.sin(angle), height / 2, radius * Math.cos(angle));
        at.rotation.y = angle;
    }));
    for (let h = 2; h < height; h += 2.4) {
        surround.add(band([[radius - .06, h], [radius + .06, h], [radius + .06, h + .12], [radius - .06, h + .12],
            [radius - .06, h]], from, sweep, 0x6f7780));
    }
}

// A tower crane behind the middle of a stand that is going up, its jib over the work
function buildCrane(surround, angle, radius, height) {
    const crane = new THREE.Group();
    const mast = mesh(new THREE.BoxGeometry(1.1, height, 1.1), 0xe0a81c);
    mast.position.y = height / 2;
    crane.add(mast);
    const jib = mesh(new THREE.BoxGeometry(.8, .8, 34), 0xe0a81c);
    jib.position.set(0, height - 1, -9);
    crane.add(jib);
    const weight = mesh(new THREE.BoxGeometry(1.6, 1.8, 3), 0x555a61);
    weight.position.set(0, height - 1.6, 7);
    crane.add(weight);
    crane.position.set(radius * Math.sin(angle), 0, radius * Math.cos(angle));
    // The jib points in towards the middle and a little along the stand
    crane.rotation.y = angle + .35;
    surround.add(crane);
}

// A sponsor's name in its colours, drawn on a canvas of the given size as large as it will go
export function brandTexture(brand, width, height, canvas) {
    const drawn = canvas || document.createElement("canvas");
    drawn.width = width;
    drawn.height = height;
    const context = drawn.getContext("2d");
    context.fillStyle = colourOf(brand.colour, "#ffffff");
    context.fillRect(0, 0, width, height);
    const name = String(brand.name || "").toUpperCase();
    let size = height * .62;
    context.font = "bold " + size + "px sans-serif";
    const room = width * .92;
    const measured = context.measureText(name).width;
    if (measured > room) {
        size *= room / measured;
        context.font = "bold " + size + "px sans-serif";
    }
    context.fillStyle = colourOf(brand.trim, "#000000");
    context.textAlign = "center";
    context.textBaseline = "middle";
    context.fillText(name, width / 2, height / 2 + size * .05);
    const texture = new THREE.CanvasTexture(drawn);
    texture.colorSpace = THREE.SRGBColorSpace;
    texture.anisotropy = 4;
    return texture;
}

// The sponsors' boards just beyond the rope, each sponsor's taking its turn along it, with gaps behind the sight
// screens. Which sponsors they are is the server's to say (MomentGround.boards); the page only lays them out
const BOARD = { width: 5, height: .8, depth: .12, gap: .3, behindRope: 1.6 };

function buildBoards(surround, boards, ground) {
    if (!boards.length) {
        return;
    }
    const rope = ground.boundaryM;
    const radius = rope + BOARD.behindRope;
    const step = (BOARD.width + BOARD.gap) / radius;
    // Nothing in front of the sight screens, which the batter must see the ball against
    const screen = Math.atan2(6 + BOARD.width / 2, rope + 3.5);
    const faces = boards.map(function (brand) {
        const front = new THREE.MeshLambertMaterial({ map: brandTexture(brand, 512, 80) });
        const plain = new THREE.MeshLambertMaterial({ color: colourOf(brand.colour, "#ffffff") });
        return [plain, plain, plain, plain, front, plain];
    });
    const geometry = new THREE.BoxGeometry(BOARD.width, BOARD.height, BOARD.depth);
    const count = Math.floor(2 * Math.PI / step);
    let placed = 0;
    for (let i = 0; i < count; i++) {
        const angle = i * step;
        const fromEnd = Math.min(angle, Math.abs(angle - Math.PI), 2 * Math.PI - angle);
        if (fromEnd < screen) {
            continue;
        }
        const board = new THREE.Mesh(geometry, faces[placed % faces.length]);
        placed++;
        const behind = ropeAt(ground, angle) + BOARD.behindRope;
        board.position.set(behind * Math.sin(angle), BOARD.height / 2, behind * Math.cos(angle));
        // Its front, +z, faces the middle
        board.rotation.y = angle + Math.PI;
        surround.add(board);
    }
}

// Everything that depends on the ground: the outfield out to the stands, the rope at the boundary, the sight screens,
// the stands with their crowd, the floodlights, and the trees beyond. It is built with bearing 0 towards +z, and
// the stage turns it for a ball bowled towards the other end
export function buildSurround(ground) {
    const rope = ground.boundaryM;
    const furthest = (ground.boundary || []).reduce(function (most, radius) {
        return Math.max(most, radius);
    }, rope);
    const inner = furthest + PLAIN.standsFrom;
    const wall = STAND_WALL;
    const surround = new THREE.Group();

    surround.add(flat(new THREE.CircleGeometry(400, 48), 0x3d5a3a, -.02));
    // Mown in stripes across the line of the pitch
    const canvas = document.createElement("canvas");
    canvas.width = canvas.height = 512;
    const context = canvas.getContext("2d");
    for (let i = 0; i < 16; i++) {
        context.fillStyle = i % 2 ? "#4c9a45" : "#449040";
        context.fillRect(0, i * 32, 512, 32);
    }
    const texture = new THREE.CanvasTexture(canvas);
    texture.colorSpace = THREE.SRGBColorSpace;
    const outfield = new THREE.Mesh(new THREE.CircleGeometry(inner, 96),
            new THREE.MeshLambertMaterial({ map: texture }));
    outfield.rotation.x = -Math.PI / 2;
    surround.add(outfield);

    if (ground.boundary) {
        // A rope that isn't a circle, laid through a point every few degrees round the ground
        const points = [];
        for (let i = 0; i < 120; i++) {
            const angle = i * 2 * Math.PI / 120;
            const radius = ropeAt(ground, angle);
            points.push(new THREE.Vector3(radius * Math.sin(angle), .1, radius * Math.cos(angle)));
        }
        surround.add(mesh(new THREE.TubeGeometry(new THREE.CatmullRomCurve3(points, true), 240, .12, 6, true),
                0xffffff));
    } else {
        const cord = mesh(new THREE.TorusGeometry(rope, .12, 6, 128), 0xffffff);
        cord.rotation.x = Math.PI / 2;
        cord.position.y = .1;
        surround.add(cord);
    }
    [-1, 1].forEach(function (end) {
        const screen = mesh(new THREE.BoxGeometry(12, 6, .4), 0xf4f4f4);
        screen.position.set(0, 3, end * (ropeAt(ground, end > 0 ? 0 : Math.PI) + 3.5));
        surround.add(screen);
    });
    buildBoards(surround, ground.boards || [], ground);

    const random = seeded(7);
    const people = ground.stands.reduce(function (sum, stand) {
        const length = (stand.toDeg - stand.fromDeg) * Math.PI / 180 * (inner + shapeOf(stand).depth / 2);
        return sum + (stand.state === "OPEN" ? (stand.fill || 0) * stand.rows * length / SEAT_WIDTH : 0);
    }, 0);
    const thin = Math.max(1, people / CROWD_MOST);
    const places = [];
    let deepest = 0;
    ground.stands.forEach(function (stand) {
        // Each stand stands behind the rope where it is, which on a ground that isn't round isn't everywhere the same
        const inner = innerOf(ground, stand);
        const shape = shapeOf(stand);
        const open = stand.state === "OPEN";
        const outer = inner + shape.depth;
        const top = wall + shape.rise;
        const from = stand.fromDeg * Math.PI / 180;
        const sweep = (stand.toDeg - stand.fromDeg) * Math.PI / 180;
        deepest = Math.max(deepest, shape.full);
        // Seats that nobody may sit in are bare concrete
        surround.add(band([[inner, 0], [inner, wall], [outer, top], [outer + .5, top + (open ? 2.2 : .6)],
            [outer + .5, 0]], from, sweep, open ? 0x8d9299 : 0xb9b3a4));
        if (stand.state !== "BUILDING" && shape.rows >= 20) {
            // A big stand has a roof over its back rows
            surround.add(band([[outer + .5, top + 5.2], [outer - shape.depth * .45, top + 6.6]], from, sweep,
                    0xdfe3e6));
            const posts = Math.max(2, Math.round(sweep * outer / 12) + 1);
            surround.add(boxes([.3, 5.2, .3], 0x8d9299, posts, function (at, i) {
                const angle = from + sweep * i / (posts - 1);
                at.position.set((outer + .3) * Math.sin(angle), top + 2.6, (outer + .3) * Math.cos(angle));
                at.rotation.y = angle;
            }));
        }
        if (!open) {
            const behind = inner + shape.full + 1.2;
            buildScaffold(surround, from, sweep, behind, shape.top + 4);
            buildScaffold(surround, from, sweep, outer + .2, top + 3);
            if (stand.state === "BUILDING") {
                buildCrane(surround, from + sweep / 2, behind + 5, shape.top + 22);
            }
            return;
        }
        const fill = clamp(stand.fill || 0);
        for (let row = 0; row < shape.rows; row++) {
            const back = (row + .5) / shape.rows;
            const r = inner + .45 + row * ROW_DEPTH;
            const seats = Math.floor(sweep * r / (SEAT_WIDTH * thin));
            // Fuller at the front, as grounds are, unless it's full
            const taken = fill + (1 - fill) * fill * (.5 - back) * 1.2;
            for (let seat = 0; seat < seats; seat++) {
                const pick = random();
                if (random() < taken) {
                    const angle = from + (seat + .5) / seats * sweep;
                    places.push({ x: r * Math.sin(angle), z: r * Math.cos(angle), angle: angle, pick: pick,
                        y: wall + back * shape.rise });
                }
            }
        }
    });
    // One mesh for the whole crowd, however many there are, in a mix of the two sides' colours and none
    const home = colourOf(ground.crowd.home, PLAIN.crowd.home);
    const away = colourOf(ground.crowd.away, PLAIN.crowd.away);
    const inColours = .6;
    const homeShare = clamp(ground.crowd.homeShare == null ? PLAIN.crowd.homeShare : ground.crowd.homeShare);
    const others = [0xe8e2d0, 0xd9d9d9, 0x3a3a44, 0xcaa24a, 0x9fb7c9, 0xb5533c];
    const colour = new THREE.Color();
    // The crowd is three meshes, however many there are, so that it can be on its feet a third at a time
    // (bounceCrowd). Each is in a mix of the two sides' colours and none
    surround.userData.crowd = [0, 1, 2].map(function (third) {
        return places.filter(function (place, i) {
            return i % 3 === third;
        });
    }).filter(function (some) {
        return some.length > 0;
    }).map(function (some) {
        const crowd = boxes([SEAT_WIDTH * thin * .86, .8, .45], 0xffffff, some.length, function (at, i) {
            const place = some[i];
            at.position.set(place.x, place.y + .4, place.z);
            at.rotation.y = place.angle;
        });
        some.forEach(function (place, i) {
            colour.set(place.pick < inColours * homeShare ? home : place.pick < inColours ? away
                    : others[Math.floor(place.pick * 997) % 6]);
            crowd.setColorAt(i, colour);
        });
        surround.add(crowd);
        return crowd;
    });

    const beyond = inner + deepest + 6;
    // Where the pylons are, for what their light does (sky.js)
    surround.userData.pylonsAt = beyond;
    if (ground.floodlights !== "NONE") {
        const lit = ground.floodlights === "ON";
        [45, 135, 225, 315].forEach(function (bearing) {
            const angle = bearing * Math.PI / 180;
            const pylon = new THREE.Group();
            const mast = mesh(new THREE.CylinderGeometry(.45, .8, 44, 8), 0x8a9098);
            mast.position.y = 22;
            pylon.add(mast);
            const head = mesh(new THREE.BoxGeometry(9, 6, .8), 0x3b4047);
            head.position.y = 46;
            pylon.add(head);
            // The lamps shine whatever the light, so they are drawn unlit
            const lamps = new THREE.Mesh(new THREE.PlaneGeometry(8.2, 5.2),
                    new THREE.MeshBasicMaterial({ color: lit ? 0xfffbe0 : 0x70757c }));
            lamps.position.set(0, 46, -.42);
            lamps.rotation.y = Math.PI;
            pylon.add(lamps);
            if (lit) {
                const glow = new THREE.Mesh(new THREE.CircleGeometry(9, 24), new THREE.MeshBasicMaterial({
                    color: 0xfff6c8, transparent: true, opacity: .28, depthWrite: false
                }));
                glow.position.set(0, 46, -.5);
                glow.rotation.y = Math.PI;
                pylon.add(glow);
            }
            pylon.position.set(beyond * Math.sin(angle), 0, beyond * Math.cos(angle));
            // Its lamps face the middle
            pylon.rotation.y = angle;
            surround.add(pylon);
        });
    }

    // Trees beyond the ground, so that a ground with little round it isn't on a bare plain
    const trees = [];
    for (let i = 0; i < 170; i++) {
        trees.push({ angle: random() * Math.PI * 2, r: beyond + 16 + random() * 80, size: 3.2 + random() * 3.2 });
    }
    surround.add(boxes([.7, 1, .7], 0x4a3a2a, trees.length, function (at, i) {
        const tree = trees[i];
        at.position.set(tree.r * Math.sin(tree.angle), tree.size * .6, tree.r * Math.cos(tree.angle));
        at.scale.y = tree.size * 1.2;
    }));
    const canopy = new THREE.InstancedMesh(new THREE.IcosahedronGeometry(1, 1),
            new THREE.MeshLambertMaterial({ color: 0x2f6a36, flatShading: true }), trees.length);
    const at = new THREE.Object3D();
    trees.forEach(function (tree, i) {
        at.position.set(tree.r * Math.sin(tree.angle), tree.size * 1.9, tree.r * Math.cos(tree.angle));
        at.scale.set(tree.size, tree.size * 1.15, tree.size);
        at.rotation.y = tree.angle * 7;
        at.updateMatrix();
        canopy.setMatrixAt(i, at.matrix);
    });
    surround.add(canopy);
    return surround;
}

// Has the crowd up and down, a third of it at a time, once it has been cheering for so many seconds, or sits it down.
// How excited it is says how high it gets, from 0 in its seats. A season's crowd is close to, and 1 is enough for it; a
// match's is far behind the play, and has to jump higher to be seen to
export function bounceCrowd(surround, seconds, excited) {
    (surround.userData.crowd || []).forEach(function (crowd, third) {
        crowd.position.y = seconds > 0 ? .28 * excited * smooth(0, .5, seconds)
                * Math.abs(Math.sin(seconds * 4.4 + third * 2.1)) : 0;
    });
}

// Frees what a part of the scene holds on the graphics card
export function discard(object) {
    object.traverse(function (part) {
        if (part.geometry) {
            part.geometry.dispose();
        }
        [].concat(part.material || []).forEach(function (material) {
            if (material.map) {
                material.map.dispose();
            }
            material.dispose();
        });
    });
}

// Three stumps and two bails at an end, each able to be knocked about on its own
const STUMP = { radius: .019, half: .355 };

export function buildStumps(scene, z) {
    const stumps = [-.1143, 0, .1143].map(function (x) {
        const pivot = new THREE.Group();
        pivot.position.set(x, 0, z);
        const stump = mesh(new THREE.CylinderGeometry(STUMP.radius, STUMP.radius, 2 * STUMP.half, 8), 0xf1e2b0);
        stump.position.y = STUMP.half;
        pivot.userData.home = pivot.position.clone();
        pivot.add(stump);
        scene.add(pivot);
        return pivot;
    });
    const bails = [-.057, .057].map(function (x) {
        const bail = mesh(new THREE.CylinderGeometry(.012, .012, .11, 6), 0xf1e2b0);
        bail.userData.home = new THREE.Vector3(x, .725, z);
        scene.add(bail);
        return bail;
    });
    return { stumps: stumps, bails: bails, z: z };
}

const axis = new THREE.Vector3();
const middle = new THREE.Vector3();

// A stump the ball has hit hard, so many seconds after: out of the ground and flat on it. Some are knocked straight
// over, and others go end over end, as the script's seed has it. axis is what it turns about, and way which way it goes
function flatten(stump, way, variety, since) {
    const [kind, height, far] = variety;
    const home = stump.userData.home;
    const cartwheels = kind < .5;
    // How fast it goes up and back, and when it's down, with the end that was in the ground come up with it
    const up = cartwheels ? 2 + 1.4 * height : 0;
    const on = cartwheels ? 1.6 + far : .7;
    const down = cartwheels ? (up + Math.sqrt(up * up + 2 * GRAVITY * (STUMP.half - STUMP.radius))) / GRAVITY : .4;
    const flying = Math.min(since, down);
    // It slides a little further once it's down
    const gone = on * (flying + (since > down ? .12 * (1 - Math.exp((down - since) / .12)) : 0));
    if (cartwheels) {
        // A full half turn more than falling flat takes, or a whole one more for a stump that goes high enough
        stump.quaternion.setFromAxisAngle(axis, Math.PI * (up > 2.9 ? 2.5 : 1.5) * flying / down);
        const middleUp = since < down ? STUMP.half + up * flying - GRAVITY / 2 * flying * flying : STUMP.radius;
        middle.set(0, STUMP.half, 0).applyQuaternion(stump.quaternion);
        stump.position.set(home.x + way[0] * gone - middle.x, middleUp - middle.y, home.z + way[2] * gone - middle.z);
        return;
    }
    // The top end bounces once on landing
    const bounce = since > down ? .12 * Math.abs(Math.sin((since - down) * 14)) * Math.exp((down - since) * 9) : 0;
    const lean = Math.PI / 2 * Math.pow(flying / down, 1.3) - bounce;
    stump.quaternion.setFromAxisAngle(axis, lean);
    stump.position.set(home.x + way[0] * gone, STUMP.radius * Math.sin(lean), home.z + way[2] * gone);
}

// Stands a wicket up, or, once the script's ball has hit it, knocks it about: the stumps the ball's line says it
// hit goes down the way the ball was going, one beside it is left leaning, and the bails fly as the script's seed has them
export function poseWicket(wicket, playing, t) {
    const cue = playing.cues.STUMPS;
    const hit = cue && playing.ball ? along(playing.ball, cue.t) : null;
    const since = hit && Math.sign(hit.z) === Math.sign(wicket.z) ? (t - cue.t) / 1000 : -1;
    let way = [0, 0, Math.sign(wicket.z)];
    if (since > 0) {
        const before = along(playing.ball, cue.t - 40);
        way = unit3([hit.x - before.x, 0, hit.z - before.z], way);
    }
    const nearest = hit ? Math.min.apply(null, wicket.stumps.map(function (stump) {
        return Math.abs(hit.x - stump.userData.home.x);
    })) : 0;
    wicket.stumps.forEach(function (stump, i) {
        stump.quaternion.identity();
        stump.position.copy(stump.userData.home);
        if (since > 0) {
            const off = Math.abs(hit.x - stump.userData.home.x);
            // The one it hit goes, and one beside it that it clipped goes a little way
            const struck = off === nearest ? 1 : clamp(1 - (off - .03) / .09) * .5;
            // A wicket broken by a hand or a boot loses its bails and is only knocked askew
            const hard = !cue.actor ? 1 : cue.actor === "striker" ? .45 : .15;
            axis.set(way[2] + (playing.variety[i + 3] - .5) * .5, 0, -way[0]).normalize();
            if (off === nearest && !cue.actor) {
                // Two hit at once don't go the same way
                flatten(stump, way, [12, 13, 14].map(function (at) {
                    return playing.variety[(at + 5 * i) % playing.variety.length];
                }), since);
            } else {
                stump.quaternion.setFromAxisAngle(axis,
                        struck * hard * (.7 + .45 * playing.variety[i]) * smooth(0, .35, since));
            }
        }
    });
    wicket.bails.forEach(function (bail, i) {
        bail.position.copy(bail.userData.home);
        bail.rotation.set(0, 0, Math.PI / 2);
        if (since > 0) {
            const v = playing.variety;
            const up = 2.4 + 1.4 * v[6 + i];
            const landed = (up + Math.sqrt(up * up + 2 * GRAVITY * .71)) / GRAVITY;
            const flown = Math.min(since, landed);
            const on = 1.4 + 1.6 * v[8 + i];
            const across = (i ? 1 : -1) * (.3 + v[10 + i]);
            bail.position.x += (way[0] * on + way[2] * across) * flown;
            bail.position.z += (way[2] * on - way[0] * across) * flown;
            bail.position.y = Math.max(.012, .725 + up * flown - GRAVITY / 2 * flown * flown);
            bail.rotation.set(flown * (9 + 8 * v[12 + i]), flown * 9, Math.PI / 2);
        }
    });
}

// A blob on the grass, which says where something is far better than proper shadows would at this size
export function shadow(radius) {
    const disc = new THREE.Mesh(new THREE.CircleGeometry(radius, 16),
            new THREE.MeshBasicMaterial({ color: 0x000000, transparent: true, opacity: .28, depthWrite: false }));
    disc.rotation.x = -Math.PI / 2;
    return disc;
}
