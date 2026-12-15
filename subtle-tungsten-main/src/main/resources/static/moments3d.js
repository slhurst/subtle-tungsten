// The stage that key moments are played on (docs/3d-moments.md). It draws a MomentScript, which the server works out:
// where everything is, in metres and milliseconds. Nothing here decides where anything goes. It interpolates the
// script's tracks, works out which way a figure faces and how its legs go from how its track is moving, and hangs
// poses, the stumps' flight and the celebrations off the script's cues.
//
// Everything shown is a pure function of the script and a time in it, so a replay from another angle, in slow motion,
// is the same moment played again, and one frame can be drawn on its own.
//
// The script's axes: the ball is bowled towards +z, a right-hander's off side is +x, and y is up. A figure is posed in
// its own space, in which it faces +z and its left is +x, and a left-hander is the same figure mirrored.
//
// This is the page's one ES module, and it is imported with import() when the first moment is played, so a page
// that never plays one never downloads three.js.

import * as THREE from "three";

const STUMPS_Z = 10.06;
const CREASE_Z = STUMPS_Z - 1.22;
const BALL_RADIUS = .036;
const GRAVITY = 9.8;

// What a ground and its sides look like when nothing says otherwise: a match outside a career, or a script that
// carries no more than its rope and comes with no setting. A league fixture's are in the reply's setting, which the
// page hands on with the script (docs/3d-moments.md, "The contract")
const PLAIN = {
    boundaryM: 68,
    standsFrom: 6,
    stands: [
        { fromDeg: 0, toDeg: 58, rows: 31 }, { fromDeg: 62, toDeg: 118, rows: 15 },
        { fromDeg: 122, toDeg: 178, rows: 24 }, { fromDeg: 182, toDeg: 238, rows: 35 },
        { fromDeg: 242, toDeg: 298, rows: 13 }, { fromDeg: 302, toDeg: 358, rows: 22 }
    ].map(function (stand) {
        return Object.assign(stand, { state: "OPEN", fill: .45 });
    }),
    crowd: { home: "#7b1e3a", away: "#1f4e8c", homeShare: .75 },
    batting: 0x7b1e3a,
    fielding: 0x1f4e8c,
    whites: 0xf3efe2
};

// How a stand is built from its rows: each a step back and a step up, with two seats to the metre along it, which is
// how the server sizes a stand for its capacity (Stands.java)
const ROW_DEPTH = .8;
const ROW_RISE = .45;
const SEAT_WIDTH = .5;
// The most spectators drawn. A bigger crowd is drawn as fewer, wider figures, which from across a ground look the same
const CROWD_MOST = 20000;

// What the sky and the light do to the picture. The sun's place is where its light comes from
const SKIES = {
    CLEAR: { sky: 0x6fb2ee, above: 0xdcecff, below: 0x4a6b3c, ambient: 1.5, sun: 2.1 },
    CLOUDY: { sky: 0x9ccbf0, above: 0xdcecff, below: 0x4a6b3c, ambient: 1.5, sun: 1.8 },
    OVERCAST: { sky: 0xb4bcc4, above: 0xe6eaee, below: 0x556b4c, ambient: 1.9, sun: .55 },
    RAIN: { sky: 0x7c858e, above: 0xcfd6dd, below: 0x4a5d44, ambient: 1.55, sun: .3 }
};
const LIGHTS = {
    DAY: { dusk: 0, ambient: 1, sun: 1, sunColour: 0xfff2d8, sunFrom: [40, 80, -30], floods: 0 },
    EVENING: { dusk: .6, ambient: .8, sun: .75, sunColour: 0xffb070, sunFrom: [-80, 22, 30], floods: .5 },
    NIGHT: { dusk: 1, ambient: .2, sun: 0, sunColour: 0xfff2d8, sunFrom: [40, 80, -30], floods: 1.15 }
};
const DUSK = { EVENING: 0xf0b888, NIGHT: 0x0a1226 };

// ---- Sums ----

function clamp(x, low, high) {
    return Math.max(low === undefined ? 0 : low, Math.min(high === undefined ? 1 : high, x));
}

// Eases from 0 at a to 1 at b
function smooth(a, b, x) {
    const t = clamp((x - a) / (b - a));
    return t * t * (3 - 2 * t);
}

function lerp(a, b, t) {
    return a + (b - a) * t;
}

function lerp3(a, b, t) {
    return [lerp(a[0], b[0], t), lerp(a[1], b[1], t), lerp(a[2], b[2], t)];
}

function add3(a, b, scale) {
    const k = scale === undefined ? 1 : scale;
    return [a[0] + b[0] * k, a[1] + b[1] * k, a[2] + b[2] * k];
}

function length3(a) {
    return Math.hypot(a[0], a[1], a[2]);
}

function unit3(a, otherwise) {
    const length = length3(a);
    return length < 1e-6 ? otherwise : [a[0] / length, a[1] / length, a[2] / length];
}

// The angle between two headings, the short way round
function turn(from, to) {
    let by = (to - from) % (2 * Math.PI);
    if (by > Math.PI) {
        by -= 2 * Math.PI;
    } else if (by < -Math.PI) {
        by += 2 * Math.PI;
    }
    return by;
}

// The same numbers every time for a seed, so a moment looks the same whenever it's replayed
function seeded(seed) {
    return function () {
        seed = seed + 0x6D2B79F5 | 0;
        let t = Math.imul(seed ^ seed >>> 15, 1 | seed);
        t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t;
        return ((t ^ t >>> 14) >>> 0) / 4294967296;
    };
}

// ---- The script ----

// Where a track is at a time, and how far along the ground it has come. Before its first keyframe it is at it, and
// after its last it stays there
function along(track, t) {
    const keys = track.keys;
    if (t <= keys[0].t) {
        return { x: keys[0].x, y: keys[0].y, z: keys[0].z, gone: 0 };
    }
    const last = keys.length - 1;
    if (t >= keys[last].t) {
        return { x: keys[last].x, y: keys[last].y, z: keys[last].z, gone: track.gone[last] };
    }
    let low = 0;
    let high = last;
    while (high - low > 1) {
        const middle = low + high >> 1;
        if (keys[middle].t <= t) {
            low = middle;
        } else {
            high = middle;
        }
    }
    const a = keys[low];
    const b = keys[high];
    const u = (t - a.t) / (b.t - a.t);
    return {
        x: lerp(a.x, b.x, u), y: lerp(a.y, b.y, u), z: lerp(a.z, b.z, u),
        gone: lerp(track.gone[low], track.gone[high], u)
    };
}

// How a track is moving at a time, in metres a second, taken over a quarter of a second so that a figure turns and
// gets into its stride rather than snapping
function moving(track, t) {
    const before = along(track, t - 125);
    const after = along(track, t + 125);
    const x = (after.x - before.x) * 4;
    const z = (after.z - before.z) * 4;
    return { x: x, z: z, speed: Math.hypot(x, z) };
}

// What is known of where a script is played: what the script says of its ground, then what the match's setting
// says, then the plain ground. A script from the server says only where its rope is, and the rest comes with the
// reply, once for all its scripts; one that carries its own ground (the development page's) needs no setting
function groundOf(script, setting) {
    const said = script.ground || {};
    const sent = setting && setting.ground || {};
    const pick = function (name, otherwise) {
        return said[name] != null ? said[name] : sent[name] != null ? sent[name] : otherwise;
    };
    return {
        boundaryM: pick("boundaryM", PLAIN.boundaryM), stands: pick("stands", PLAIN.stands),
        floodlights: pick("floodlights", "NONE"), crowd: pick("crowd", PLAIN.crowd), sky: pick("sky", "CLOUDY"),
        light: pick("light", "DAY"), boards: pick("boards", []),
        // The rope's distance on each of 16 bearings, or null for a round one, boundaryM away all round
        boundary: pick("boundary", null),
        // A ground isn't the same all the way round, so it matters which end the ball is bowled towards. The script
        // always bowls it towards +z, so it is the ground that turns
        turned: script.end === "B"
    };
}

// What the two sides wear: the script's cast's, or the setting's, or null for the page's own colours
function kitsOf(script, setting) {
    const cast = script.cast || {};
    const sent = setting || {};
    return { batting: cast.batting || sent.batting || null, fielding: cast.fielding || sent.fielding || null };
}

// How a stand is drawn: how many of its rows are there to sit or land on, how deep and how high they go
function shapeOf(stand) {
    const rows = Math.max(1, stand.rows || 1);
    // A stand going up has its lower half
    const built = stand.state === "BUILDING" ? Math.ceil(rows / 2) : rows;
    return { rows: rows, built: built, depth: built * ROW_DEPTH, rise: built * ROW_RISE, full: rows * ROW_DEPTH,
        top: STAND_WALL + rows * ROW_RISE };
}

// How high the stand is at a place, or 0 where there's none: between stands, short of them or behind them. It is the
// slope buildSurround gives each stand
const STAND_WALL = 1.2;
const CROWD_HEIGHT = .9;

// How far the rope is on a bearing, in radians from bearing 0, interpolated between the ground's 16 as the server's
// Boundary.distanceTowards does
function ropeAt(ground, angle) {
    const radii = ground.boundary;
    if (!radii || radii.length < 2) {
        return ground.boundaryM;
    }
    const at = ((angle / (2 * Math.PI) * radii.length) % radii.length + radii.length) % radii.length;
    const below = Math.floor(at);
    const along = at - below;
    return radii[below] * (1 - along) + radii[(below + 1) % radii.length] * along;
}

// Where a stand's front row starts: behind the furthest the rope comes along it, so that it never stands inside it
function innerOf(ground, stand) {
    let furthest = ground.boundaryM;
    if (ground.boundary) {
        for (let deg = stand.fromDeg; deg <= stand.toDeg; deg += 2) {
            furthest = Math.max(furthest, ropeAt(ground, deg * Math.PI / 180));
        }
        furthest = Math.max(furthest, ropeAt(ground, stand.toDeg * Math.PI / 180));
    }
    return furthest + PLAIN.standsFrom;
}

function standAt(ground, x, z) {
    const r = Math.hypot(x, z);
    const turn = ground.turned ? -1 : 1;
    const bearing = Math.atan2(turn * x, turn * z) * 180 / Math.PI;
    const stand = ground.stands.find(function (one) {
        return ((bearing - one.fromDeg) % 360 + 360) % 360 <= one.toDeg - one.fromDeg;
    });
    if (!stand) {
        return 0;
    }
    const inner = innerOf(ground, stand);
    if (r < inner) {
        return 0;
    }
    const shape = shapeOf(stand);
    return r > inner + shape.depth + .5 ? 0 : STAND_WALL + clamp((r - inner) / shape.depth) * shape.rise;
}

// Where and when a script's ball comes down into a stand, or null if it never does. The script's ball flies on to
// the ground behind the rope, as the server scripts it without the stands, and would pass out of sight inside one
function lodging(ground, ball) {
    if (!ball) {
        return null;
    }
    for (let i = 0; i < ball.keys.length; i++) {
        const key = ball.keys[i];
        const height = standAt(ground, key.x, key.z);
        // It stops at the height of the crowd's heads, where it can still be seen among them
        if (height > 0 && key.y < height + CROWD_HEIGHT) {
            return { t: key.t, x: key.x, y: height + CROWD_HEIGHT, z: key.z };
        }
    }
    return null;
}

// Reads a script into what playing it needs: its tracks and cues by name, and the variety its seed gives
function prepare(script, ground) {
    const tracks = {};
    (script.tracks || []).forEach(function (track) {
        if (!track.keyframes || !track.keyframes.length) {
            return;
        }
        const gone = [0];
        for (let i = 1; i < track.keyframes.length; i++) {
            const a = track.keyframes[i - 1];
            const b = track.keyframes[i];
            gone.push(gone[i - 1] + Math.hypot(b.x - a.x, b.z - a.z));
        }
        tracks[track.actor] = { keys: track.keyframes, gone: gone };
    });
    const cues = {};
    (script.cues || []).forEach(function (cue) {
        if (!cues[cue.kind]) {
            cues[cue.kind] = cue;
        }
    });
    const ball = tracks.ball;
    const released = cues.RELEASE ? cues.RELEASE.t : ball ? ball.keys[0].t : 0;
    const cast = script.cast || {};
    const random = seeded(script.seed | 0);
    const variety = [];
    for (let i = 0; i < 16; i++) {
        variety.push(random());
    }
    const shots = (script.shots || []).filter(function (shot) {
        return shot.toMs > shot.fromMs && shot.rate > 0;
    });
    const lasts = shots.reduce(function (sum, shot) {
        return sum + (shot.toMs - shot.fromMs) / shot.rate;
    }, 0);
    // The ball is in a hand once it's caught, or once a fielder has broken the wicket with it
    const taken = cues.CATCH || (cues.STUMPS && cues.STUMPS.actor && cues.STUMPS.actor !== "striker" ? cues.STUMPS
            : null);
    const party = cues.CELEBRATE || null;
    // A season's moment has the club's side and nobody else (squad1 to squad11, the captain first)
    const squad = Object.keys(tracks).filter(function (actor) {
        return /^squad\d+$/.test(actor);
    }).sort(function (a, b) {
        return a.slice(5) - b.slice(5);
    });
    return {
        script: script, tracks: tracks, cues: cues, ball: ball, released: released, cast: cast, variety: variety,
        shots: shots, lasts: lasts, ground: ground, lodged: lodging(ground, ball),
        // Whose moment it is: a review's is whoever its verdict is for, whatever was given on the field. Otherwise
        // it's the side the script says is celebrating, or when it doesn't say, a wicket is the fielding side's
        // and anything else the batters'
        wicket: cues.VERDICT ? cues.VERDICT.detail === "OUT"
                : party && party.actor ? party.actor !== "striker" && party.actor !== "nonStriker"
                : !!(cues.STUMPS || cues.CATCH || cues.FINGER),
        // What there is to celebrate beyond the ball: a MILESTONE or a WIN, or nothing
        party: party ? party.detail : null,
        taken: taken,
        squad: squad,
        fielders: Object.keys(tracks).filter(function (actor) {
            return ["ball", "bowler", "striker", "nonStriker", "keeper", "umpire", "squareLegUmpire"]
                    .indexOf(actor) < 0 && squad.indexOf(actor) < 0;
        })
    };
}

// Where the script's ball is at a time, or null before it's let go or when the script has none
function ballAt(playing, t) {
    if (!playing.ball || t < playing.ball.keys[0].t) {
        return null;
    }
    // A six that comes down in a stand stays where it landed, among the crowd
    if (playing.lodged && t >= playing.lodged.t) {
        return playing.lodged;
    }
    return along(playing.ball, t);
}

// ---- The ground ----

function mesh(geometry, colour, options) {
    return new THREE.Mesh(geometry, new THREE.MeshLambertMaterial(Object.assign({ color: colour }, options)));
}

function flat(geometry, colour, y) {
    const part = mesh(geometry, colour);
    part.rotation.x = -Math.PI / 2;
    part.position.y = y;
    return part;
}

// The middle, which is the same at every ground: the square, the pitch and its creases
function buildMiddle() {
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
function colourOf(named, otherwise) {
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
function brandTexture(brand, width, height, canvas) {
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
function buildSurround(ground) {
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

// Has the crowd up and down, a third of it at a time, for so many seconds of a celebration, or sits it down
function bounceCrowd(surround, seconds) {
    (surround.userData.crowd || []).forEach(function (crowd, third) {
        crowd.position.y = seconds > 0 ? .28 * smooth(0, .5, seconds) * Math.abs(Math.sin(seconds * 4.4 + third * 2.1))
                : 0;
    });
}

// Frees what a part of the scene holds on the graphics card
function discard(object) {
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
function buildStumps(scene, z) {
    const stumps = [-.1143, 0, .1143].map(function (x) {
        const pivot = new THREE.Group();
        pivot.position.set(x, 0, z);
        const stump = mesh(new THREE.CylinderGeometry(.019, .019, .71, 8), 0xf1e2b0);
        stump.position.y = .355;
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

// Stands a wicket up, or, once the script's ball has hit it, knocks it about: the stumps the ball's line says it
// hit go back the way the ball was going, and the bails fly as the script's seed has them
function poseWicket(wicket, playing, t) {
    const cue = playing.cues.STUMPS;
    const hit = cue && playing.ball ? along(playing.ball, cue.t) : null;
    const since = hit && Math.sign(hit.z) === Math.sign(wicket.z) ? (t - cue.t) / 1000 : -1;
    let way = [0, 0, Math.sign(wicket.z)];
    if (since > 0) {
        const before = along(playing.ball, cue.t - 40);
        way = unit3([hit.x - before.x, 0, hit.z - before.z], way);
    }
    const nearest = hit ? Math.min.apply(null, wicket.stumps.map(function (stump) {
        return Math.abs(hit.x - stump.position.x);
    })) : 0;
    wicket.stumps.forEach(function (stump, i) {
        stump.quaternion.identity();
        if (since > 0) {
            const off = Math.abs(hit.x - stump.position.x);
            // The one it hit goes, and one beside it that it clipped goes a little way
            const struck = off === nearest ? 1 : clamp(1 - (off - .03) / .09) * .5;
            // A wicket broken by a hand or a boot loses its bails and is only knocked askew
            const hard = !cue.actor ? 1 : cue.actor === "striker" ? .45 : .15;
            const lean = struck * hard * (.7 + .45 * playing.variety[i]) * smooth(0, .35, since);
            axis.set(way[2] + (playing.variety[i + 3] - .5) * .5, 0, -way[0]).normalize();
            stump.quaternion.setFromAxisAngle(axis, lean);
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
function shadow(radius) {
    const disc = new THREE.Mesh(new THREE.CircleGeometry(radius, 16),
            new THREE.MeshBasicMaterial({ color: 0x000000, transparent: true, opacity: .28, depthWrite: false }));
    disc.rotation.x = -Math.PI / 2;
    return disc;
}

// ---- The bat ----

const BAT = { handle: .29, blade: .565, halfWidth: .054, grip: .07, hands: .12, middle: .6 };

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

const BODY = {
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
function buildFigure(scene, kit) {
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
    scene.add(root);
    return figure;
}

// Makes a player's figure a woman's or a man's, for the match the script is of
function castAs(figure, woman) {
    figure.size = woman ? WOMAN.size : 1;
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
function onBody(pose, x, y) {
    tilt.set(pose.lean, pose.twist, pose.roll);
    turned.setFromEuler(tilt);
    corner.set(x, y, 0).applyQuaternion(turned);
    return [pose.hip[0] + corner.x, pose.hip[1] + corner.y, pose.hip[2] + corner.z];
}

// Puts a figure in a pose
function strike(figure, pose) {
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
function seenBy(figure, place) {
    const x = place.x - figure.root.position.x;
    const z = place.z - figure.root.position.z;
    const cos = Math.cos(figure.heading);
    const sin = Math.sin(figure.heading);
    const size = figure.size;
    return [(x * cos - z * sin) * figure.mirror / size, (place.y - figure.root.position.y) / size,
        (x * sin + z * cos) / size];
}

// A place in a figure's own space, on the ground
function fromFigure(figure, place) {
    const cos = Math.cos(figure.heading);
    const sin = Math.sin(figure.heading);
    const size = figure.size;
    const x = place[0] * figure.mirror * size;
    return {
        x: figure.root.position.x + x * cos + place[2] * size * sin, y: figure.root.position.y + place[1] * size,
        z: figure.root.position.z - x * sin + place[2] * size * cos
    };
}

// ---- Poses ----

// A pose says where the hips are, how the body leans forward, turns to its left and rolls, where the head looks, and
// where the hands and feet are. A batter's also says where the bat is held, which way it points from handle to toe,
// which way its face looks, and how many hands are on it
const STAND = {
    hip: [0, BODY.hip, 0], lean: 0, twist: 0, roll: 0, look: 0, lift: 0,
    handL: [.25, .86, .04], handR: [-.25, .86, .04], footL: [.11, BODY.ankle, 0], footR: [-.11, BODY.ankle, 0],
    // The way each elbow points, which only a pose that needs its forearms somewhere in particular changes
    elbowL: [.5, -.5, -.7], elbowR: [-.5, -.5, -.7],
    bat: null
};

function pose(changes) {
    return Object.assign({}, STAND, changes);
}

function mixBat(a, b, t) {
    if (!a || !b) {
        return a || b;
    }
    return {
        grip: lerp3(a.grip, b.grip, t), dir: unit3(lerp3(a.dir, b.dir, t), b.dir),
        face: unit3(lerp3(a.face, b.face, t), b.face), hands: lerp(a.hands, b.hands, t)
    };
}

// Part of the way from one pose to another
function mix(a, b, t) {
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
function keyed(keys, t) {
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
function running(phase, amount) {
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

const READY = pose({
    hip: [0, .84, -.04], lean: .32, handL: [.2, .74, .3], handR: [-.2, .74, .3], footL: [.2, BODY.ankle, 0],
    footR: [-.2, BODY.ankle, 0]
});
const CLOSE = pose({
    hip: [0, .62, -.14], lean: .62, handL: [.08, .42, .36], handR: [-.08, .42, .36], footL: [.28, BODY.ankle, .02],
    footR: [-.28, BODY.ankle, .02]
});
const CROUCHED = pose({
    hip: [0, .42, -.16], lean: .5, handL: [.07, .2, .34], handR: [-.07, .2, .34], footL: [.22, BODY.ankle, .02],
    footR: [-.22, BODY.ankle, .02]
});
const OFFICIATING = pose({ handL: [.07, .86, .17], handR: [-.07, .86, .17] });
const APPEALING = pose({
    hip: [0, .86, 0], lean: -.2, handL: [.42, 1.9, .1], handR: [-.42, 1.9, .1], footL: [.24, BODY.ankle, .05],
    footR: [-.24, BODY.ankle, -.05]
});

// Asking for a review: one forearm upright and the other laid flat across the top of it, in a T
const T_SIGN = pose({
    handL: [.1, 1.38, .21], handR: [.12, 1.47, .23], elbowL: [0, -1, .3], elbowR: [-.7, .2, .7]
});
// A batter makes it with the bat: held upright by the handle, with the other glove flat on top of it
const T_SIGN_WITH_BAT = pose({
    handR: [.05, 1.31, .34], elbowR: [-1, .15, .1],
    bat: { grip: [.05, 1.22, .34], dir: [0, -1, 0], face: [0, 0, 1], hands: 1 }
});
const FINGER_UP = pose({ handL: [.07, .86, .17], handR: [-.2, 1.98, .2] });
// An umpire who changes a decision first crosses their arms to touch each shoulder with the other hand
const ARMS_CROSSED = pose({
    handL: [-.17, 1.36, .15], handR: [.17, 1.36, .15], elbowL: [.3, -1, .3], elbowR: [-.3, -1, .3]
});

// How much an actor is asking for the review the script gives them, which they do for a second or so
function reviewing(playing, actor, t) {
    const cue = playing.cues.REVIEW;
    if (!cue || cue.actor !== actor) {
        return 0;
    }
    return smooth(cue.t, cue.t + 300, t) * (1 - smooth(cue.t + 1150, cue.t + 1500, t));
}

// A chance gone down: hands on the head
const DESPAIRING = pose({
    hip: [0, .88, 0], lean: .22, handL: [.14, 1.6, .1], handR: [-.14, 1.6, .1]
});
// A bowler with five wickets holds the ball up to the crowd
const HOLDING_UP = pose({ lean: -.08, handL: [.27, .9, .06], handR: [-.3, 2, .1] });
// A throw as the ball goes, and a batter stretching to ground the bat over the crease
const THROWN = pose({
    hip: [0, .86, .15], lean: .5, twist: .5, handL: [.3, .9, -.2], handR: [-.12, 1.25, .62],
    footL: [.12, BODY.ankle, .5], footR: [-.12, BODY.ankle + .1, -.35]
});
const STRETCHING = pose({
    hip: [0, .7, 0], lean: .8, handR: [-.3, .8, -.25], footL: [.11, BODY.ankle, .55],
    footR: [-.11, BODY.ankle + .05, -.5],
    bat: { grip: [.2, .4, .6], dir: [0, -.33, .94], face: [0, 1, 0], hands: 1 }
});

// Arms up and a jump or two, so long after it starts
function cheering(since) {
    const seconds = since / 1000;
    return pose({
        lean: -.1, handL: [.34, 1.95, .05], handR: [-.34, 1.95, .05],
        lift: .28 * Math.abs(Math.sin(seconds * 6)) * Math.exp(-seconds * .8)
    });
}

// Going to a catch: the hands go to where the ball will be, the body after them, and all of it at full stretch along
// the ground when that is too far to reach standing
function catching(figure, playing, cue) {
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
const STANCE = pose({
    hip: [0, .78, -.1], lean: .45, twist: .15, look: TOWARDS_BOWLER, footL: [.24, BODY.ankle, 0],
    footR: [-.24, BODY.ankle, 0],
    bat: { grip: [.04, .76, .24], dir: [-.33, -.94, .04], face: [1, 0, 0], hands: 2 }
});
const BACKLIFT = pose({
    hip: [0, .8, -.1], lean: .45, twist: .1, look: TOWARDS_BOWLER, footL: [.24, BODY.ankle, 0],
    footR: [-.24, BODY.ankle, 0],
    bat: { grip: [-.16, .98, .2], dir: [-.6, .75, .28], face: [.75, .6, .1], hands: 2 }
});
// The bat carried at the non-striker's end, and raised to the crowd
const CARRYING = pose({
    handL: [.28, .8, .1], bat: { grip: [.28, .8, .1], dir: [.04, -.99, .12], face: [0, 0, 1], hands: 1 }
});
const SALUTING = pose({
    lean: -.06, bat: { grip: [.36, 1.72, .12], dir: [.12, .99, 0], face: [0, 0, 1], hands: 1 }
});
// A milestone: the bat up in one hand and the helmet, taken off, in the other
const ACKNOWLEDGING = pose({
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
function stroke(kind, ball, inside) {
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
            met = played(Object.assign({}, back, { lean: .45, twist: -.15 }), [.2, -.12, .97], [.95, -.25, -.2]);
            return [met, finished(Object.assign({}, back, { lean: .4, twist: .5 }), [.1, 1.12, .32],
                    [.9, .2, .4], [.4, -.2, -.9])];
        case "PULL":
            met = played(Object.assign({}, back, { twist: 1.1, lean: .15, footL: [.16, BODY.ankle, -.22] }),
                    [.55, .05, .83], [.83, 0, -.55]);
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

// ---- Who does what, and when ----

// Stands a figure where its track has it, facing the way it is going, or the given way when it's standing. It
// gives back how the figure is moving
function place(figure, track, t, rest, turnsAt) {
    const where = along(track, t);
    const motion = moving(track, t);
    const going = smooth(turnsAt, turnsAt + 1.6, motion.speed);
    figure.heading = going > 0 ? rest + turn(rest, Math.atan2(motion.x, motion.z)) * going : rest;
    figure.root.position.set(where.x, where.y, where.z);
    figure.root.rotation.y = figure.heading;
    figure.root.scale.set(figure.mirror * figure.size, figure.size, figure.size);
    return { where: where, speed: motion.speed, gone: where.gone };
}

// Lifts a figure by its pose's jump, and keeps its shadow on the grass under its hips
function finish(figure, made) {
    figure.root.position.y += made.lift * figure.size;
    figure.shadow.position.set(made.hip[0], (.02 - figure.root.position.y) / figure.size, made.hip[2]);
    strike(figure, made);
}

// How far into celebrating a figure is, which those further from the middle start a little later, or less than
// nothing before it starts
function celebrating(playing, t, where, fieldingSide) {
    const cue = playing.cues.CELEBRATE;
    if (!cue || playing.wicket !== fieldingSide) {
        return -1;
    }
    return t - cue.t - 150 - Math.hypot(where.x, where.z - STUMPS_Z) * 8;
}

// How much a figure is appealing, which lasts until the answer or a second or two
function appealing(playing, t) {
    const cue = playing.cues.APPEAL;
    if (!cue) {
        return 0;
    }
    const until = playing.cues.FINGER ? playing.cues.FINGER.t + 300 : cue.t + 1600;
    return smooth(cue.t, cue.t + 260, t) * (1 - smooth(until, until + 450, t));
}

function strideOf(playing) {
    return playing.cast.bowlerPace === "FAST" ? 2.9 : playing.cast.bowlerPace === "SPIN" ? 2 : 2.5;
}

// The script's catch or drop for an actor, if it has one
function catchOf(playing, actor) {
    const cues = playing.cues;
    return cues.CATCH && cues.CATCH.actor === actor ? cues.CATCH : cues.DROP && cues.DROP.actor === actor ? cues.DROP
            : null;
}

// A pose with the going to a catch laid over it, when the time for that has come
function reaching(figure, playing, cue, made, t) {
    const going = smooth(cue.t - 420, cue.t - 40, t);
    // A catch that is dropped is let go of at once
    const held = cue.kind === "DROP" ? 1 - smooth(cue.t + 100, cue.t + 500, t) : 1;
    return going * held > 0 ? mix(made, catching(figure, playing, cue), going * held) : made;
}

// A pose with the celebrating of a wicket laid over it. The catcher keeps hold of the ball, and holds it up
function cheered(playing, made, t, where, cue, speed) {
    const since = celebrating(playing, t, where, true);
    if (since <= 0) {
        return made;
    }
    let up = cheering(since);
    if (cue && cue.kind === "CATCH") {
        up.handR = [-.3, 2, .1];
    }
    if (speed > 1.5) {
        // Running in to the others with arms up: the legs are still running
        up = Object.assign({}, made, { handL: up.handL, handR: up.handR });
    }
    return mix(made, up, smooth(0, 300, since));
}

// A pose with the hands gone to a ball that is within reach, low or high
function gathering(figure, made, ball) {
    const chest = fromFigure(figure, [0, .9, .2]);
    const reach = 1 - smooth(.9, 1.8, Math.hypot(ball.x - chest.x, ball.y - chest.y, ball.z - chest.z));
    if (reach <= 0) {
        return made;
    }
    const hands = seenBy(figure, ball);
    const low = 1 - smooth(.3, .9, hands[1]);
    return mix(made, Object.assign({}, made, {
        handR: add3(hands, [-.04, 0, 0]), handL: lerp3(made.handL, add3(hands, [.06, 0, 0]), low),
        hip: [made.hip[0], clamp(hands[1] + .3, .5, made.hip[1]), made.hip[2]], lean: made.lean + .5 * low
    }), reach);
}

// A pose with the fielding of a ball that is thrown in laid over it: down to it, up with it, and the arm through
function throwing(figure, playing, cue, made, t, ball) {
    if (t <= cue.t) {
        return ball ? gathering(figure, made, ball) : made;
    }
    return mix(made, THROWN, smooth(cue.t, cue.t + 110, t) * (1 - smooth(cue.t + 350, cue.t + 800, t)));
}

// The umpire the script's appeal is made to: the one who answers it, or the one at the bowler's end
function appealedTo(playing, t) {
    const actor = playing.cues.FINGER && playing.cues.FINGER.actor || "umpire";
    return playing.tracks[actor] ? along(playing.tracks[actor], t) : { x: 0, z: -STUMPS_Z - 2 };
}

// How much a batter is stretching to ground the bat: coming up to a popping crease at a run
function stretching(track, t) {
    const here = along(track, t);
    const before = along(track, t - 200);
    const z = (here.z - before.z) * 5;
    const short = CREASE_Z - Math.abs(here.z);
    // Only towards the crease they're nearest, and not once they're past it
    return z * here.z > 0 ? smooth(2.5, 4.5, Math.abs(z)) * (1 - smooth(.3, 1.9, short)) * smooth(-1.2, -.5, short) : 0;
}

// The bowler runs in as the track has it, and bowls so that the hand comes over as the script lets the ball go
function poseBowler(figure, playing, t) {
    const track = playing.tracks.bowler;
    figure.mirror = playing.cast.bowlerLeftArm ? -1 : 1;
    const appeal = appealing(playing, t);
    const asking = reviewing(playing, "bowler", t);
    const umpire = appealedTo(playing, t);
    const here = along(track, t);
    // An appeal is made to the umpire, who is behind the bowler unless it's the other one's to answer, and so is a
    // review asked for
    let rest = turn(0, Math.atan2(umpire.x - here.x, umpire.z - here.z)) * Math.max(appeal, asking);
    const thrown = playing.cues.THROW;
    const throwBall = thrown ? ballAt(playing, t) : null;
    if (throwBall && appeal <= 0) {
        // Back at the stumps for a throw, the bowler watches it in
        rest = turn(0, towards(here, throwBall)) * smooth(thrown.t - 1500, thrown.t - 900, t);
    }
    const motion = place(figure, track, t, rest, .8);
    const run = smooth(.5, 4.5, motion.speed);
    let made = mix(STAND, running(motion.gone / strideOf(playing) * 2 * Math.PI, run), smooth(0, .3, run));

    const pace = playing.cast.bowlerPace;
    const slow = pace === "SPIN" ? 1.15 : 1;
    const since = (t - playing.released) / slow;
    const acting = smooth(-600, -400, since) * (1 - smooth(260, 620, since));
    if (acting > 0) {
        const leap = pace === "FAST" ? .24 : pace === "SPIN" ? .03 : .13;
        const sideOn = pace === "SPIN" ? -.8 : -1.1;
        const gather = pose({
            hip: [0, .9, 0], lean: -.2, twist: sideOn, handL: [.15, 1.95, .3],
            footR: [-.1, BODY.ankle, -.15], footL: [.1, .5, .45]
        });
        const landed = pose({
            hip: [0, .88, .3], lean: .35, twist: .1, roll: -.22, handL: [.27, .95, -.05],
            footL: [.1, BODY.ankle, .7], footR: [-.1, .2, -.45]
        });
        const through = pose({
            hip: [0, .84, .2], lean: pace === "SPIN" ? .45 : .8, twist: .9, handL: [.3, .9, -.3],
            footL: [.1, BODY.ankle, -.2], footR: [-.1, .25, .5]
        });
        const action = keyed([[-320, gather], [0, landed], [280, through]], since);
        // The bowling arm comes over straight, from down behind the bowler to straight up as the ball goes
        const angle = keyedNumber([[-320, -3.05], [-160, -1.66], [0, .14], [160, 2.1], [340, 3.05]], since);
        const shoulder = onBody(action, -BODY.halfShoulders, BODY.shoulder);
        const length = BODY.upperArm + BODY.forearm;
        let hand = add3(shoulder, [-.05, Math.cos(angle) * length, Math.sin(angle) * length]);
        const first = playing.ball ? playing.ball.keys[0] : null;
        if (first) {
            // At the moment it's let go, the hand is where the script's ball starts
            hand = lerp3(hand, seenBy(figure, first), 1 - clamp(Math.abs(since) / 110));
        }
        action.handR = hand;
        action.lift = leap * Math.sin(Math.PI * clamp((since + 580) / 260));
        made = mix(made, action, acting);
    }
    // A bowler can catch one off their own bowling
    const cue = playing.ball ? catchOf(playing, "bowler") : null;
    if (cue) {
        made = reaching(figure, playing, cue, made, t);
        if (cue.kind === "DROP") {
            made = mix(made, DESPAIRING, smooth(cue.t + 600, cue.t + 1000, t));
        }
    } else if (throwBall && playing.cues.STUMPS && playing.cues.STUMPS.actor === "bowler" && t > thrown.t) {
        made = gathering(figure, made, throwBall);
    }
    made = cheered(playing, mix(mix(made, APPEALING, appeal), T_SIGN, asking), t, motion.where, cue, motion.speed);
    if (playing.party === "MILESTONE") {
        // Five wickets: the ball is held up while the others come in
        const since = celebrating(playing, t, motion.where, true);
        made = since > 0 ? mix(made, HOLDING_UP, smooth(0, 400, since)) : made;
    }
    finish(figure, made);
}

function keyedNumber(keys, t) {
    if (t <= keys[0][0]) {
        return keys[0][1];
    }
    for (let i = 1; i < keys.length; i++) {
        if (t < keys[i][0]) {
            return lerp(keys[i - 1][1], keys[i][1], (t - keys[i - 1][0]) / (keys[i][0] - keys[i - 1][0]));
        }
    }
    return keys[keys.length - 1][1];
}

// A bat carried while running: in the top hand, pointing ahead
function carried(made) {
    return Object.assign({}, made, {
        bat: { grip: made.handL, dir: [0, -.45, .9], face: [0, 1, 0], hands: 1 }
    });
}

// Whether the ball bowls the striker: it's missed, and breaks the wicket without anyone's help. A throw that hits
// breaks it without anyone's help too, but that is a run out
function bowled(playing) {
    const cues = playing.cues;
    return !!(cues.BAT && cues.BAT.detail === "MISS" && cues.STUMPS && !cues.STUMPS.actor && !cues.THROW);
}

// When the striker knows they are out, or null if the script doesn't say: a ball that breaks the wicket or is caught
// tells them at once, and an appeal tells them when the finger goes up. A run out or a review tells nothing here, as
// either batter may be the one out and a verdict can go either way
function dismissedAt(playing) {
    const cues = playing.cues;
    if (cues.THROW || cues.REVIEW || cues.VERDICT) {
        return null;
    }
    if (cues.FINGER) {
        return cues.FINGER.t + 250;
    }
    if (cues.CATCH) {
        return cues.CATCH.t + 200;
    }
    return cues.STUMPS && (!cues.STUMPS.actor || cues.STUMPS.actor === "striker") ? cues.STUMPS.t + 130 : null;
}

// A pose with what a batter does on getting out laid over it, as nobody holds the stroke they were out to. They
// stand up out of it with their head down and the bat hanging from the top hand. One whose wicket was broken behind
// them looks round at it first, as nobody believes it until they've seen it
function beaten(made, playing, t) {
    const at = dismissedAt(playing);
    if (at === null || t <= at) {
        return made;
    }
    const since = t - at;
    const down = Object.assign({}, CARRYING, { hip: [made.hip[0] * .3, BODY.hip, made.hip[2] * .5], lean: .2,
        look: -.3 });
    if (playing.cues.FINGER || playing.cues.CATCH) {
        return mix(made, down, smooth(0, 750, since));
    }
    const chest = [made.hip[0] * .4, 1.02, made.hip[2] + .2];
    const looking = Object.assign({}, made, {
        hip: [made.hip[0] * .6, .84, made.hip[2]], lean: .3, twist: -.5, look: -1.45,
        bat: { grip: chest, dir: [.2, -.97, .1], face: [.97, .2, 0], hands: 2 }
    });
    return mix(mix(made, looking, smooth(0, 350, since)), down, smooth(920, 1570, since));
}

// The striker stands in the stance, picks the bat up as the ball is let go, and plays the stroke the script names
// so that the bat is where the script's ball is when it gets there
function poseStriker(figure, playing, t) {
    const left = !!playing.cast.strikerLeftHanded;
    figure.mirror = left ? -1 : 1;
    const asking = reviewing(playing, "striker", t);
    const side = left ? -Math.PI / 2 : Math.PI / 2;
    const track = playing.tracks.striker;
    // A batter who asks for a review turns to the umpire at the bowler's end to do it
    const motion = place(figure, track, t, side + (Math.PI - side) * asking * figure.mirror, 2);
    // The step a script has the striker take to the ball, forward or back, is the stroke's own stride, which the
    // pose makes with the legs. So the figure isn't slid along by it as well, which would stride twice. Further
    // than a stride is running, and follows the track, as does every step of a striker who goes further at any time:
    // one who runs comes back past where they stood, and one stumped is only just out of their ground
    if (track.furthest === undefined) {
        track.furthest = Math.max.apply(null, track.keys.map(function (key) {
            return Math.hypot(key.x - track.keys[0].x, key.z - track.keys[0].z);
        }));
    }
    const stepped = Math.hypot(motion.where.x - track.keys[0].x, motion.where.z - track.keys[0].z);
    const striding = track.furthest > .7 ? 0 : 1 - smooth(.7, 1.4, stepped);
    figure.root.position.x = lerp(motion.where.x, track.keys[0].x, striding);
    figure.root.position.z = lerp(motion.where.z, track.keys[0].z, striding);
    let made = mix(STANCE, BACKLIFT, smooth(playing.released - 150, playing.released + 260, t));
    const cue = playing.cues.BAT;
    if (cue && playing.ball) {
        const ends = stroke(cue.detail, seenBy(figure, along(playing.ball, cue.t)), bowled(playing));
        const body = mix(made, ends[0], smooth(cue.t - 400, cue.t - 60, t));
        // The bat comes down faster than the feet move, and is at its quickest as it meets the ball
        const down = Math.pow(clamp((t - cue.t + 240) / 240), 2);
        made = Object.assign({}, body, { bat: mixBat(made.bat, ends[0].bat, down) });
        made = mix(made, ends[1], smooth(cue.t, cue.t + 340, t));
    }
    made = beaten(made, playing, t);
    // Once the striker has run, the stroke is over and the bat is carried
    made = mix(made, CARRYING, smooth(3, 5, motion.gone));
    const run = smooth(2, 4.5, motion.speed);
    if (run > 0) {
        made = mix(made, carried(running(motion.gone / 2.5 * 2 * Math.PI, run)), run);
    }
    made = mix(made, T_SIGN_WITH_BAT, asking);
    made = mix(made, STRETCHING, stretching(playing.tracks.striker, t));
    const cheer = celebrating(playing, t, motion.where, false);
    const milestone = playing.party === "MILESTONE";
    if (cheer > 0) {
        const up = playing.party === "WIN" ? Object.assign(cheering(cheer), { bat: SALUTING.bat })
                : milestone ? ACKNOWLEDGING : SALUTING;
        made = mix(made, up, smooth(0, 450, cheer));
    }
    finish(figure, made);
    // For a milestone the helmet comes off, and is held up in the other hand
    const off = milestone && cheer > 250;
    figure.helmet.visible = !off;
    figure.helmetOff.visible = off;
    if (off) {
        figure.helmetOff.position.set(figure.handR[0], figure.handR[1] + .1, figure.handR[2]);
    }
}

function poseNonStriker(figure, playing, t) {
    const motion = place(figure, playing.tracks.nonStriker, t, 0, 1.2);
    const run = smooth(.6, 4.5, motion.speed);
    let made = mix(CARRYING, carried(running(motion.gone / 2.5 * 2 * Math.PI, run)), smooth(0, .3, run));
    made = mix(made, STRETCHING, stretching(playing.tracks.nonStriker, t));
    const cheer = celebrating(playing, t, motion.where, false);
    if (cheer > 0 && playing.party === "WIN") {
        // The match is won, and both batters have their arms up
        const up = Object.assign(cheering(cheer), { bat: SALUTING.bat });
        made = mix(made, motion.speed > 1.5 ? Object.assign({}, made, { handR: up.handR }) : up, smooth(0, 450, cheer));
    }
    finish(figure, made);
}

// The way from one place to another, as a heading
function towards(from, to) {
    return Math.atan2(to.x - from.x, to.z - from.z);
}

// A fielder watches the striker until the ball is hit and the ball after that, waits low when close to the bat,
// runs as its track has it, and goes to a catch the script gives it. The keeper is one who starts crouched
function poseFielder(figure, playing, actor, t, ball) {
    const track = playing.tracks[actor];
    const keeper = actor === "keeper";
    const here = along(track, t);
    const striker = playing.tracks.striker ? along(playing.tracks.striker, t) : { x: 0, z: CREASE_Z };
    let rest = towards(here, striker);
    const hit = playing.cues.BAT;
    if (ball && hit) {
        // Not a ball that is on top of the fielder, which has no way to look
        const watching = smooth(hit.t, hit.t + 400, t) * smooth(.6, 2.5, Math.hypot(ball.x - here.x, ball.z - here.z));
        rest += turn(rest, towards(here, ball)) * watching;
    }
    const appeal = appealing(playing, t);
    if (appeal > 0 && keeper) {
        // The keeper appeals to the umpire whose answer it is
        rest += turn(rest, towards(here, appealedTo(playing, t))) * appeal;
    }
    const motion = place(figure, track, t, rest, .8);
    const near = 1 - smooth(11, 16, Math.hypot(here.x - striker.x, here.z - striker.z));
    let made = mix(READY, CLOSE, near);
    if (keeper) {
        const rises = playing.cues.PITCH ? playing.cues.PITCH.t : playing.released + 200;
        made = mix(CROUCHED, CLOSE, smooth(rises - 100, rises + 250, t));
    }
    const run = smooth(.6, 5, motion.speed);
    made = mix(made, running(motion.gone / 2.5 * 2 * Math.PI, run), smooth(0, .35, run));

    const cue = playing.ball ? catchOf(playing, actor) : null;
    const thrown = playing.cues.THROW;
    if (cue) {
        made = reaching(figure, playing, cue, made, t);
        if (cue.kind === "DROP") {
            made = mix(made, DESPAIRING, smooth(cue.t + 600, cue.t + 1000, t));
        }
    } else if (thrown && thrown.actor === actor) {
        made = throwing(figure, playing, thrown, made, t, ball);
    } else if (keeper && ball) {
        // The keeper's gloves go to a ball that comes within reach
        const chest = fromFigure(figure, [0, 1, .2]);
        const reach = 1 - smooth(.8, 1.7, Math.hypot(ball.x - chest.x, ball.y - chest.y, ball.z - chest.z));
        if (reach > 0) {
            const gloves = seenBy(figure, ball);
            made = mix(made, Object.assign({}, made, {
                handL: add3(gloves, [.06, 0, 0]), handR: add3(gloves, [-.06, 0, 0]),
                hip: [made.hip[0], clamp(gloves[1] + .1, .45, made.hip[1]), made.hip[2]]
            }), reach);
        }
    }
    if (keeper || near > 0) {
        made = mix(made, APPEALING, appeal * (keeper ? 1 : near));
    }
    finish(figure, cheered(playing, made, t, motion.where, cue, motion.speed));
}

// An umpire stands and watches, gives the batter out when the script has it, and the one at the bowler's end
// signals a boundary once the ball is over the rope
function poseUmpire(figure, playing, actor, t) {
    const track = playing.tracks[actor];
    const here = along(track, t);
    const striker = playing.tracks.striker ? along(playing.tracks.striker, t) : { x: 0, z: CREASE_Z };
    place(figure, track, t, actor === "umpire" ? 0 : towards(here, striker), .8);
    let made = OFFICIATING;
    const finger = playing.cues.FINGER;
    if (finger && (finger.actor || "umpire") === actor) {
        // The finger comes down when the decision is sent to be looked at again
        const review = playing.cues.REVIEW;
        made = mix(made, FINGER_UP, smooth(finger.t, finger.t + 380, t)
                * (review ? 1 - smooth(review.t, review.t + 400, t) : 1));
    }
    const verdict = playing.cues.VERDICT;
    if (verdict && (verdict.actor || "umpire") === actor) {
        const since = t - verdict.t;
        if (verdict.detail === "OUT") {
            made = mix(made, FINGER_UP, smooth(0, 380, since));
        } else if (finger) {
            // Out on the field and not out now: the decision is taken back
            made = mix(made, ARMS_CROSSED, smooth(0, 350, since));
        } else if (since > 0) {
            // Still not out: both hands swept apart, low in front, twice
            const apart = .12 + .3 * Math.abs(Math.sin(Math.min(since, 1250) / 1250 * 2 * Math.PI));
            made = mix(made, pose({ handL: [apart, .95, .32], handR: [-apart, .95, .32] }), smooth(0, 250, since)
                    * (1 - smooth(1250, 1600, since)));
        }
    }
    const rope = playing.cues.ROPE;
    if (rope && actor === "umpire" && playing.ball) {
        const since = t - rope.t - 500;
        // Over the rope in the air is six, with both arms up, and along the ground four, with one waved across
        const signal = along(playing.ball, rope.t).y > .5 ? pose({ handL: [.22, 1.98, .06], handR: [-.22, 1.98, .06] })
                : pose({ handL: OFFICIATING.handL, handR: [-.2 + .4 * Math.sin(since / 140), 1.3, .45] });
        made = mix(made, signal, smooth(0, 350, since));
    }
    finish(figure, made);
}

// ---- A season's moment ----

// A trophy to be held up in both hands, its middle at the origin and its front towards +z: a shield on a wooden
// back for a league title, and a two-handled cup for the cup. `grip` is how far apart the hands hold it
function buildTrophy(kind) {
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

const CONFETTI = 420;

// Paper in the club's colours, fired up from either side of whoever is celebrating
function buildConfetti() {
    const confetti = new THREE.InstancedMesh(new THREE.PlaneGeometry(.11, .065),
            new THREE.MeshBasicMaterial({ color: 0xffffff, side: THREE.DoubleSide }), CONFETTI);
    confetti.frustumCulled = false;
    confetti.visible = false;
    return confetti;
}

const paper = new THREE.Object3D();

// Where every piece of paper is so many seconds after it went up. Each piece's flight is made from the script's
// seed, so it is the same paper every time, at any speed and in any order of frames
function flyConfetti(confetti, playing, about, seconds) {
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
function poseSquad(figure, playing, actor, number, t) {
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
    // Everyone jumps in their own time, and goes on jumping
    const beat = since * (5.2 + (number % 3) * .5) + number * 1.7;
    const jump = since > 0 ? .2 * Math.abs(Math.sin(beat)) * smooth(0, .3, since) : 0;
    if (lifted && lifted.actor === actor) {
        const grip = (playing.trophyGrip || .4) / 2;
        const carried = pose({ handL: [grip, 1.12, .3], handR: [-grip, 1.12, .3] });
        const pump = t > lifted.t ? .06 * Math.sin((t - lifted.t) / 1000 * 7) : 0;
        const aloft = pose({ lean: -.1, handL: [grip, 2.02 + pump, .12], handR: [-grip, 2.02 + pump, .12],
            lift: jump * .3 });
        made = mix(Object.assign({}, made, { handL: carried.handL, handR: carried.handR }), aloft,
                smooth(lifted.t - 150, lifted.t + 380, t));
    } else if (since > 0) {
        const reach = .08 * Math.sin(beat * .5);
        made = mix(made, pose({
            lean: -.1, handL: [.34, 1.95 + reach, .05], handR: [-.34, 1.95 - reach, .05], lift: jump
        }), smooth(0, .3, since));
    } else if (!lifted) {
        const clap = .05 + .16 * Math.abs(Math.sin(t / 1000 * 6 + number));
        made = Object.assign({}, made, { handL: [clap, 1.9, .16], handR: [-clap, 1.9, .16] });
    }
    finish(figure, made);
}

// ---- Cameras ----

// Where each kind of shot is filmed from, what it looks at and its lens. Each is worked out from the script, so
// that it frames what happens wherever the director put it
const CAMERAS = {
    BEHIND_ARM: function (view) {
        const back = view.rope + 20;
        return { from: [0, 15, -back], at: [0, .9, 2.5], fov: 2 * Math.atan(4.84 / (back + 2.5)) * 180 / Math.PI };
    },
    // Square of the wicket on the side the striker faces. When the ball goes on behind the wicket it moves round in
    // front of square and looks back, so that the catchers there are side by side and not in each other's way
    SIDE_ON: function (view) {
        if (view.end > 0 && view.furthest > STUMPS_Z + 3) {
            const far = Math.min(view.furthest, STUMPS_Z + 14);
            return {
                from: [view.off * 7.5, 2.4, CREASE_Z - 11], at: [view.off * .5, 1, (CREASE_Z + far) / 2 - .5],
                fov: 24
            };
        }
        // Side on to the crease at the end where the wicket was broken, which for a run out may be the bowler's
        return {
            from: [view.off * 11, 2.2, view.end * (CREASE_Z + .3)], at: [0, .95, view.end * (CREASE_Z + .3)], fov: 22
        };
    },
    // Low and close to the striker's stumps, from the side the striker faces
    STUMP: function (view) {
        return { from: [view.off * 6.6, 1.1, STUMPS_Z - 3.5], at: [0, .7, STUMPS_Z + .2], fov: 30 };
    },
    // Close on whoever is celebrating, from the side the striker faces: one batter, or the bowler and those who
    // have run in
    CELEBRATION: function (view) {
        if (view.season) {
            const season = view.season;
            const who = season.who;
            if (season.trophy) {
                // In front of the side and closing in on the captain, with the crowd behind them
                const back = 11.5 - 3 * season.through;
                return {
                    from: [who.x - season.out[0] * back + season.out[1] * 1.6, 1.9,
                        who.z - season.out[1] * back - season.out[0] * 1.6],
                    at: [who.x + season.out[0] * .6, 1.5, who.z + season.out[1] * .6], fov: 27
                };
            }
            // Behind the side and to one hand, looking past them to the crowd they are saluting
            const back = 14 - 2 * season.through;
            return {
                from: [who.x - season.out[0] * back + season.out[1] * 5, 3,
                    who.z - season.out[1] * back - season.out[0] * 5],
                at: [who.x + season.out[0] * 5, 2.4, who.z + season.out[1] * 5], fov: 33
            };
        }
        const who = view.party;
        const back = view.fielding ? 13 : 8.5;
        return {
            from: [who.x + view.off * back, 2.3, who.z - back * .55], at: [who.x, view.fielding ? 1 : 1.15, who.z],
            fov: 26
        };
    },
    // From behind the striker, away from where the ball ends up, looking under the ball so that the ground it is
    // flying over stays in the picture
    FOLLOW_BALL: function (view, ball) {
        const from = [view.striker.x - view.away[0] * 22 + view.away[1] * 5, 4.5,
            view.striker.z - view.away[1] * 22 - view.away[0] * 5];
        const far = Math.hypot(ball.x - from[0], ball.z - from[2]);
        // The lens closes in as the ball goes away, but never so far that the ball is out of the top of the picture
        const fov = Math.max(clamp(1200 / far, 12, 40), 2 * Math.atan(.6 * ball.y / far) * 180 / Math.PI);
        return { from: from, at: [ball.x, ball.y * .55, ball.z], fov: fov };
    },
    WIDE: function (view, ball) {
        if (view.season) {
            // From over the middle of the ground, taking in the side and the stand they are in front of
            const season = view.season;
            const to = season.ends;
            return {
                from: [to.x - season.out[0] * 46 + season.out[1] * 13, 13,
                    to.z - season.out[1] * 46 - season.out[0] * 13],
                at: [to.x + season.out[0] * 8, 6, to.z + season.out[1] * 8], fov: 33
            };
        }
        return {
            from: [view.striker.x - view.away[0] * 38 - view.away[1] * 16, 26,
                view.striker.z - view.away[1] * 38 + view.away[0] * 16],
            at: [ball.x * .75, 0, ball.z * .75], fov: 34
        };
    },
    // The ball-tracking picture: from high behind the bowler's stumps as the ball sets off, coming down and round
    // to beside the pitch as it gets to the striker, so that both its line and its height at the stumps can be seen
    TRACKING: function (view, ball) {
        const gone = smooth(-6, STUMPS_Z - 1.5, ball.z);
        return {
            from: lerp3([view.off * .8, 7, -21], [view.off * 2.1, 2.4, .6], gone),
            at: lerp3([0, 0, 3.5], [0, .3, STUMPS_Z - 1.7], gone), fov: lerp(21, 17, gone)
        };
    }
};

// ---- Ball-tracking ----

const TRACKED = { real: 0xe2382d, projected: 0x52b6ff, out: "#d93a2f", notOut: "#2e9e55", call: "#e89b1c" };
const JUDGED = {
    IN_LINE: "In line", OUTSIDE_OFF: "Outside off", OUTSIDE_LEG: "Outside leg", HITTING: "Hitting",
    MISSING: "Missing", UMPIRES_CALL: "Umpire\u2019s call"
};

// The colour of one of ball-tracking's three judgements, as television has them: red for one that leaves the
// batter out, green for one that saves them, and amber where the umpire's decision stands. Pitching outside off
// saves nobody, but being struck there does
function judgedColour(judgement, struck) {
    return judgement === "UMPIRES_CALL" ? TRACKED.call
            : judgement === "OUTSIDE_LEG" || judgement === "MISSING" || struck && judgement === "OUTSIDE_OFF"
                    ? TRACKED.notOut : TRACKED.out;
}

// A stretch of the ball's path as a tube as wide as the ball, which can be shown up to any time along it
function buildTube(keys, colour) {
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
function revealTube(tube, t) {
    const lengths = tube.track.gone;
    const share = along(tube.track, t).gone / (lengths[lengths.length - 1] || 1);
    tube.mesh.geometry.setDrawRange(0, Math.round(share * tube.segments) * 60);
    tube.mesh.visible = t > tube.track.keys[0].t;
}

// What the cameras need to know of a script and a shot of it
function viewOf(playing, shot, t) {
    const striker = playing.tracks.striker ? along(playing.tracks.striker, 0) : { x: 0, z: CREASE_Z };
    const keys = playing.ball ? playing.ball.keys : [];
    const last = keys.length ? keys[keys.length - 1] : { x: 0, z: -1 };
    const away = unit3([last.x - striker.x, 0, last.z - striker.z], [0, 0, -1]);
    let furthest = STUMPS_Z;
    keys.forEach(function (key) {
        if (key.t >= shot.fromMs && key.t <= shot.toMs) {
            furthest = Math.max(furthest, key.z);
        }
    });
    // The end the wicket was broken at, and where whoever is celebrating is as the shot ends
    const stumps = playing.cues.STUMPS && playing.ball ? along(playing.ball, playing.cues.STUMPS.t) : null;
    const celebrant = playing.tracks[playing.wicket ? "bowler" : "striker"];
    let season = null;
    if (playing.squad.length) {
        // A season's moment is filmed about its side: the captain with the trophy, and otherwise the middle of them
        const trophy = !!playing.cues.TROPHY;
        const middle = function (when) {
            const some = trophy ? [playing.squad[0]] : playing.squad;
            const sum = some.reduce(function (total, actor) {
                const at = along(playing.tracks[actor], when);
                return { x: total.x + at.x / some.length, z: total.z + at.z / some.length };
            }, { x: 0, z: 0 });
            return sum;
        };
        const ends = middle(shot.toMs);
        const out = unit3([ends.x, 0, ends.z], [1, 0, 0]);
        season = {
            trophy: trophy, who: middle(t), ends: ends, out: [out[0], out[2]],
            through: clamp((t - shot.fromMs) / Math.max(1, shot.toMs - shot.fromMs))
        };
    }
    return {
        season: season,
        rope: playing.ground.boundaryM, off: playing.cast.strikerLeftHanded ? -1 : 1, striker: striker,
        away: [away[0], away[2]], furthest: furthest, end: stumps && stumps.z < 0 ? -1 : 1,
        fielding: playing.wicket, party: celebrant ? along(celebrant, shot.toMs) : striker
    };
}

// ---- The stage ----

const UNSUPPORTED = "This browser can't draw the moment";

/**
 * Builds the stage in an element, which it fills. There is one for a page: it is built once, and each moment is
 * played on it.
 *
 * It gives back:
 * - supported: whether moments can be played. When they can't, play refuses, and the caller keeps its flourish.
 * - play(script, options): plays a MomentScript through its camera shots, and gives a promise of { skipped } that
 *   is kept when it has been watched or skipped, and broken when it can't be drawn.
 * - frame(script, options): draws one frame and gives back its canvas: the frame options.watchedMs into the shots,
 *   or the script's time options.atMs. The canvas only holds the picture until the browser next draws.
 * - skip(): ends the moment being played.
 * - dispose(): frees everything, for a page that is done with it.
 *
 * In both, options.camera films it all from one camera instead of the script's: a kind of shot, or
 * { from, at, fov }. In play, options.onCue(cue) is called the first time the picture gets to each of the script's
 * cues, which is how the page keeps a result back until it has been seen.
 */
export function createStage(container) {
    const canvas = document.createElement("canvas");
    // The result is told to screen readers by the page, so the picture is hidden from them
    canvas.setAttribute("aria-hidden", "true");
    canvas.style.cssText = "display:block;width:100%;height:100%";
    let renderer;
    try {
        renderer = new THREE.WebGLRenderer({ canvas: canvas, antialias: true });
    } catch (e) {
        return {
            supported: false,
            play: function () {
                return Promise.reject(new Error(UNSUPPORTED));
            },
            frame: function () {
                return null;
            },
            skip: function () {
            },
            dispose: function () {
            }
        };
    }
    const frameElement = document.createElement("div");
    frameElement.style.cssText = "position:relative;width:100%;height:100%;overflow:hidden";
    const tag = document.createElement("div");
    tag.textContent = "REPLAY";
    tag.setAttribute("aria-hidden", "true");
    tag.style.cssText = "position:absolute;right:12px;top:12px;padding:4px 10px;border-radius:4px;color:#fff;"
            + "background:#c22;font:700 .85rem system-ui,sans-serif;letter-spacing:.1em;display:none";
    // What ball-tracking found and what the review came to, over the picture. Like the canvas it is hidden from
    // screen readers, who are told the result by the page
    const overlay = document.createElement("div");
    overlay.setAttribute("aria-hidden", "true");
    overlay.style.cssText = "position:absolute;inset:0;pointer-events:none;font-family:system-ui,sans-serif;"
            + "color:#fff;container-type:size";
    const panel = document.createElement("div");
    panel.style.cssText = "position:absolute;left:3%;bottom:12%;display:none;min-width:15em;"
            + "font-size:clamp(.7rem,3.2cqh,1.15rem);border-radius:.4em;overflow:hidden;"
            + "box-shadow:0 2px 10px rgba(0,0,0,.45)";
    const rows = ["Pitching", "Impact", "Wickets"].map(function (name) {
        const row = document.createElement("div");
        row.style.cssText = "display:flex;margin-top:2px;transition:opacity .2s";
        const label = document.createElement("span");
        label.textContent = name.toUpperCase();
        label.style.cssText = "flex:0 0 7.6em;box-sizing:border-box;padding:.4em .7em;"
                + "background:rgba(8,16,32,.9);font-weight:600;letter-spacing:.06em";
        const judged = document.createElement("span");
        judged.style.cssText = "flex:1;padding:.4em .8em;font-weight:700;white-space:nowrap";
        row.appendChild(label);
        row.appendChild(judged);
        panel.appendChild(row);
        return { row: row, judged: judged };
    });
    const banner = document.createElement("div");
    banner.style.cssText = "position:absolute;right:3%;bottom:12%;display:none;"
            + "text-align:center;font-size:clamp(.8rem,3.6cqh,1.3rem);border-radius:.4em;overflow:hidden;"
            + "box-shadow:0 2px 10px rgba(0,0,0,.45);min-width:9em";
    const bannerVerdict = document.createElement("div");
    bannerVerdict.style.cssText = "padding:.25em 1em;font-weight:800;font-size:1.7em;letter-spacing:.08em";
    const bannerWhy = document.createElement("div");
    bannerWhy.style.cssText = "padding:.3em 1em;background:rgba(8,16,32,.9);font-weight:600;white-space:nowrap";
    banner.appendChild(bannerVerdict);
    banner.appendChild(bannerWhy);
    overlay.appendChild(panel);
    overlay.appendChild(banner);
    frameElement.appendChild(canvas);
    frameElement.appendChild(tag);
    frameElement.appendChild(overlay);
    container.appendChild(frameElement);
    // Sharp enough on a dense screen without drawing four times the pixels
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));

    const scene = new THREE.Scene();
    scene.background = new THREE.Color(SKIES.CLOUDY.sky);
    const ambient = new THREE.HemisphereLight(0xdcecff, 0x4a6b3c, 1.5);
    scene.add(ambient);
    const sun = new THREE.DirectionalLight(0xfff2d8, 1.8);
    sun.position.set(40, 80, -30);
    scene.add(sun);
    // The floodlights' light, from the pylons at two opposite corners, which is only there when they are on
    const floods = [[1, 1], [-1, -1]].map(function (corner) {
        const flood = new THREE.DirectionalLight(0xf2f6ff, 0);
        flood.position.set(corner[0] * 70, 50, corner[1] * 70);
        scene.add(flood);
        return flood;
    });
    const camera = new THREE.PerspectiveCamera(30, 1, .3, 700);
    const middle = buildMiddle();
    scene.add(middle);
    const wickets = [buildStumps(scene, STUMPS_Z), buildStumps(scene, -STUMPS_Z)];
    let surround = null;
    let surroundOf = null;

    // The sides' colours, which each figure's parts share, so that a cast with colours of its own changes them all
    const colours = {
        skin: new THREE.MeshLambertMaterial({ color: 0xd9a47a }),
        hair: new THREE.MeshLambertMaterial({ color: 0x4b3323 }),
        whites: new THREE.MeshLambertMaterial({ color: PLAIN.whites }),
        pads: new THREE.MeshLambertMaterial({ color: 0xfbfaf4 }),
        boots: new THREE.MeshLambertMaterial({ color: 0xe6e6e6 }),
        dark: new THREE.MeshLambertMaterial({ color: 0x22262e }),
        batting: new THREE.MeshLambertMaterial({ color: PLAIN.batting }),
        fielding: new THREE.MeshLambertMaterial({ color: PLAIN.fielding }),
        battingShirt: new THREE.MeshLambertMaterial({ color: PLAIN.whites }),
        battingSponsor: new THREE.MeshLambertMaterial({ visible: false }),
        fieldingSponsor: new THREE.MeshLambertMaterial({ visible: false }),
        battingLegs: new THREE.MeshLambertMaterial({ color: PLAIN.whites }),
        fieldingShirt: new THREE.MeshLambertMaterial({ color: PLAIN.whites }),
        fieldingLegs: new THREE.MeshLambertMaterial({ color: PLAIN.whites }),
        gloves: new THREE.MeshLambertMaterial({ color: 0xc9762f }),
        coat: new THREE.MeshLambertMaterial({ color: 0xf6f6f2 }),
        hat: new THREE.MeshLambertMaterial({ color: 0xf1ead6 })
    };
    const fielderKit = {
        shirt: colours.fieldingShirt, legs: colours.fieldingLegs, skin: colours.skin, hair: colours.hair,
        boots: colours.boots, cap: colours.fielding, dark: colours.dark, sponsor: colours.fieldingSponsor
    };
    const batterKit = Object.assign({}, fielderKit, {
        shirt: colours.battingShirt, legs: colours.battingLegs, cap: colours.batting, sponsor: colours.battingSponsor, hat: "helmet", pads: colours.pads, gloves: colours.pads, bat: true,
        sticker: PLAIN.batting, sleeves: true
    });
    const umpireKit = Object.assign({}, fielderKit, {
        shirt: colours.coat, legs: colours.dark, cap: colours.hat, hat: "wide", boots: colours.dark, sleeves: true,
        sponsor: null
    });
    const figures = {
        bowler: buildFigure(scene, fielderKit),
        striker: buildFigure(scene, batterKit),
        nonStriker: buildFigure(scene, batterKit),
        keeper: buildFigure(scene, Object.assign({}, fielderKit, { pads: colours.pads, gloves: colours.gloves })),
        umpire: buildFigure(scene, umpireKit),
        squareLegUmpire: buildFigure(scene, umpireKit)
    };
    const fielders = [];
    for (let i = 0; i < 9; i++) {
        fielders.push(buildFigure(scene, fielderKit));
    }

    // Whether the script's players are women, and how big its ball is against the one built, which is a men's
    let women = false;
    let ballSize = 1;

    // What only a season's moment has, which is built when the first one is played: the club's side, in the kit the
    // script gives the batting side but capped as fielders are, the two trophies and the paper
    let season = null;
    function seasonal() {
        if (!season) {
            const squadKit = Object.assign({}, fielderKit, {
                shirt: colours.battingShirt, legs: colours.battingLegs, cap: colours.batting,
                sponsor: colours.battingSponsor
            });
            season = { squad: [], trophies: { LEAGUE: buildTrophy("LEAGUE"), CUP: buildTrophy("CUP") },
                confetti: buildConfetti(), dressed: null };
            for (let i = 0; i < 11; i++) {
                const player = buildFigure(scene, squadKit);
                castAs(player, women);
                season.squad.push(player);
            }
            scene.add(season.trophies.LEAGUE);
            scene.add(season.trophies.CUP);
            scene.add(season.confetti);
        }
        return season;
    }

    // Puts a season's side where it is at a time, the trophy in its captain's hands and the paper in the air, or
    // puts them all away for a script that has no side
    function celebrate(playing, t) {
        if (!playing.squad.length) {
            if (season) {
                season.squad.forEach(function (figure) {
                    figure.root.visible = false;
                });
                season.trophies.LEAGUE.visible = season.trophies.CUP.visible = season.confetti.visible = false;
            }
            bounceCrowd(surround, 0);
            return;
        }
        const made = seasonal();
        const lifted = playing.cues.TROPHY;
        const trophy = lifted ? made.trophies[lifted.detail] || made.trophies.CUP : null;
        playing.trophyGrip = trophy ? trophy.userData.grip : 0;
        made.squad.forEach(function (figure, i) {
            figure.root.visible = i < playing.squad.length;
            if (figure.root.visible) {
                poseSquad(figure, playing, playing.squad[i], i, t);
            }
        });
        Object.keys(made.trophies).forEach(function (kind) {
            made.trophies[kind].visible = made.trophies[kind] === trophy;
        });
        const holder = lifted ? made.squad[playing.squad.indexOf(lifted.actor)] : null;
        if (trophy && holder) {
            const hands = fromFigure(holder, lerp3(holder.handL, holder.handR, .5));
            trophy.position.set(hands.x, hands.y, hands.z);
            trophy.rotation.y = holder.heading;
        } else if (trophy) {
            trophy.visible = false;
        }
        const party = playing.cues.CELEBRATE;
        const since = party ? (t - party.t) / 1000 : -1;
        if (made.dressed !== playing.script) {
            // The paper is in the side's colours, with some white and gold
            const kit = kitsOf(playing.script, null).batting || {};
            const papers = [colourOf(kit.shirt, "#7b1e3a"), colourOf(kit.cap, "#f4c430"), "#ffffff", "#f4c430"];
            const colour = new THREE.Color();
            for (let i = 0; i < CONFETTI; i++) {
                made.confetti.setColorAt(i, colour.set(papers[(i * 7 + (i >> 3)) % 4]));
            }
            made.confetti.instanceColor.needsUpdate = true;
            made.dressed = playing.script;
        }
        const about = along(playing.tracks[playing.squad[0]], party ? party.t : 0);
        // The sun is behind the cameras, which are on the middle's side of the celebration, so that the side isn't
        // filmed in its own shade. It's as high as the hour has it
        const sunFrom = (LIGHTS[playing.ground.light] || LIGHTS.DAY).sunFrom;
        const away = unit3([about.x, 0, about.z], [1, 0, 0]);
        const far = Math.hypot(sunFrom[0], sunFrom[2]);
        sun.position.set(-away[0] * far + away[2] * far * .4, sunFrom[1], -away[2] * far - away[0] * far * .4);
        flyConfetti(made.confetti, playing, about, since);
        bounceCrowd(surround, since);
    }

    const ball = mesh(new THREE.SphereGeometry(BALL_RADIUS, 12, 10), 0xb3171d);
    scene.add(ball);
    const ballShadow = shadow(.09);
    scene.add(ballShadow);
    const TRAIL = 22;
    const trail = new THREE.Line(new THREE.BufferGeometry().setAttribute("position",
            new THREE.BufferAttribute(new Float32Array(TRAIL * 3), 3)),
            new THREE.LineBasicMaterial({ color: 0xffffff, transparent: true, opacity: .55 }));
    trail.frustumCulled = false;
    scene.add(trail);
    // A ring round a six that has come down in a stand, where a small ball among the crowd is hard to find. It is
    // drawn over whatever is in front of it
    const lodgedMark = new THREE.Mesh(new THREE.RingGeometry(.82, 1, 40), new THREE.MeshBasicMaterial({
        color: 0xffffff, transparent: true, depthTest: false, depthWrite: false, side: THREE.DoubleSide
    }));
    lodgedMark.renderOrder = 2;
    lodgedMark.visible = false;
    scene.add(lodgedMark);

    // The ball-tracking picture's own ground: the pitch alone, with the strip between the two wickets picked out,
    // and marks for where the ball pitched, where it struck the pad and where it was when it got to the stumps
    const tracker = new THREE.Group();
    tracker.visible = false;
    scene.add(tracker);
    const trackerPitch = new THREE.Mesh(new THREE.PlaneGeometry(3.05, 2 * STUMPS_Z + 2.6),
            new THREE.MeshBasicMaterial({ color: 0x1b3352 }));
    trackerPitch.rotation.x = -Math.PI / 2;
    trackerPitch.position.y = .004;
    tracker.add(trackerPitch);
    const corridor = new THREE.Mesh(new THREE.PlaneGeometry(.2286, 2 * STUMPS_Z),
            new THREE.MeshBasicMaterial({ color: 0x3f74b5 }));
    corridor.rotation.x = -Math.PI / 2;
    corridor.position.y = .008;
    tracker.add(corridor);
    [-CREASE_Z, CREASE_Z, -STUMPS_Z, STUMPS_Z].forEach(function (z) {
        const crease = new THREE.Mesh(new THREE.PlaneGeometry(Math.abs(z) === STUMPS_Z ? 2.64 : 3.05, .05),
                new THREE.MeshBasicMaterial({ color: 0xdfe8f5 }));
        crease.rotation.x = -Math.PI / 2;
        crease.position.set(0, .012, z);
        tracker.add(crease);
    });
    const marker = function (geometry) {
        const made = new THREE.Mesh(geometry, new THREE.MeshBasicMaterial({ transparent: true, opacity: .85 }));
        tracker.add(made);
        return made;
    };
    const pitchedMark = marker(new THREE.CircleGeometry(.075, 24));
    pitchedMark.rotation.x = -Math.PI / 2;
    const impactMark = marker(new THREE.SphereGeometry(BALL_RADIUS * 1.5, 16, 12));
    const stumpsMark = marker(new THREE.SphereGeometry(BALL_RADIUS * 1.25, 16, 12));
    const sky = new THREE.Color(SKIES.CLOUDY.sky);
    const dusk = new THREE.Color();
    // How bright the ground's light is, which the tracking picture's replaces while it is shown
    const lit = { ambient: SKIES.CLOUDY.ambient, sun: SKIES.CLOUDY.sun };
    const trackerSky = new THREE.Color(0x0a1424);
    let tubes = [];
    let tubesOf = null;

    // Draws the ball-tracking picture of a script at a time, or puts the ground back as it was when there is none
    // to draw. It gives back where the tracked ball is, which once it has struck the pad is on the projected path
    function track(playing, tracking, t) {
        tracker.visible = !!tracking;
        middle.visible = !tracking;
        if (surround) {
            surround.visible = !tracking;
        }
        scene.background = tracking ? trackerSky : sky;
        // The tracking picture is lit the same whatever the hour and the weather
        ambient.intensity = tracking ? SKIES.CLOUDY.ambient : lit.ambient;
        sun.intensity = tracking ? SKIES.CLOUDY.sun : lit.sun;
        panel.style.display = tracking ? "block" : "none";
        if (!tracking) {
            return null;
        }
        if (tubesOf !== playing.script) {
            tubes.forEach(function (tube) {
                tracker.remove(tube.mesh);
                discard(tube.mesh);
            });
            const struck = tracking.impactAt.t;
            const pitched = tracking.pitchedAt ? tracking.pitchedAt.t : struck;
            const real = playing.ball ? playing.ball.keys : [];
            // The real path has a corner where it pitched, so it's two tubes there
            tubes = [real.filter(function (key) {
                return key.t <= pitched;
            }), real.filter(function (key) {
                return key.t >= pitched && key.t <= struck;
            })].filter(function (keys) {
                return keys.length > 1;
            }).map(function (keys) {
                return buildTube(keys, TRACKED.real);
            });
            if (tracking.projected.length > 1) {
                tubes.push(buildTube(tracking.projected, TRACKED.projected));
            }
            tubes.forEach(function (tube) {
                tracker.add(tube.mesh);
            });
            tubesOf = playing.script;
        }
        tubes.forEach(function (tube) {
            revealTube(tube, t);
        });
        const projected = tracking.projected;
        const last = projected[projected.length - 1];
        // The one in the plane of the stumps, which a ball that misses goes on past
        const atStumps = projected.reduce(function (nearest, key) {
            return Math.abs(key.z - STUMPS_Z) < Math.abs(nearest.z - STUMPS_Z) ? key : nearest;
        }, last);
        const marks = [
            [pitchedMark, tracking.pitchedAt, tracking.pitching, rows[0]],
            [impactMark, tracking.impactAt, tracking.impact, rows[1]],
            [stumpsMark, atStumps, tracking.wickets, rows[2]]
        ];
        marks.forEach(function (mark, i) {
            const at = mark[1];
            const shown = at ? t >= at.t : t >= tracking.impactAt.t;
            mark[0].visible = !!at && shown;
            if (at) {
                mark[0].position.set(at.x, i ? Math.max(at.y, BALL_RADIUS) : .016, at.z);
                mark[0].material.color.set(judgedColour(mark[2], i === 1));
            }
            mark[3].row.style.opacity = shown ? "1" : ".35";
            mark[3].judged.textContent = shown ? at ? JUDGED[mark[2]] : "Full toss" : "";
            mark[3].judged.style.background = shown ? at ? judgedColour(mark[2], i === 1) : "#5b6676"
                    : "rgba(8,16,32,.75)";
        });
        if (t <= tracking.impactAt.t) {
            return ballAt(playing, t);
        }
        return along({ keys: projected, gone: projected.map(function () {
            return 0;
        }) }, t);
    }

    // Puts the verdict up, once a review has one: over the ball-tracking when the ball has got to the stumps, and
    // otherwise as the umpire gives it
    function announce(playing, tracking, t) {
        const cue = playing.cues.VERDICT;
        const reviewed = playing.script.tracking;
        const projected = tracking ? tracking.projected : [];
        const out = tracking ? tracking.verdict === "OUT" : cue && cue.detail === "OUT";
        const shown = tracking ? t >= projected[projected.length - 1].t + 60 : cue && t >= cue.t;
        banner.style.display = shown ? "block" : "none";
        if (!shown) {
            return;
        }
        const given = reviewed ? reviewed.decision === "OUT" : !!playing.cues.FINGER;
        bannerVerdict.textContent = out ? "OUT" : "NOT OUT";
        bannerVerdict.style.background = out ? TRACKED.out : TRACKED.notOut;
        bannerWhy.textContent = reviewed && reviewed.umpiresCall ? "Umpire\u2019s call" : given === out ? "Decision stands"
                : "Decision overturned";
    }

    // Builds the ground the script is played at, unless the last one was played there too, turns it for the end the
    // ball is bowled towards, lights it, and puts the sides in their colours. It gives back the ground
    function dress(script, options) {
        const setting = options && options.setting || null;
        const ground = groundOf(script, setting);
        // The sky, the light and the end change during a match, and none of them changes what is built
        const built = JSON.stringify([ground.boundaryM, ground.boundary, ground.stands, ground.floodlights,
            ground.crowd, ground.boards]);
        if (built !== surroundOf) {
            if (surround) {
                scene.remove(surround);
                discard(surround);
            }
            surround = buildSurround(ground);
            surroundOf = built;
            scene.add(surround);
        }
        surround.rotation.y = ground.turned ? Math.PI : 0;

        const weather = SKIES[ground.sky] || SKIES.CLOUDY;
        const light = LIGHTS[ground.light] || LIGHTS.DAY;
        sky.set(weather.sky);
        if (light.dusk) {
            sky.lerp(dusk.set(DUSK[ground.light]), light.dusk);
        }
        ambient.color.set(weather.above);
        ambient.groundColor.set(weather.below);
        lit.ambient = ambient.intensity = weather.ambient * light.ambient;
        sun.color.set(light.sunColour);
        lit.sun = sun.intensity = weather.sun * light.sun;
        sun.position.fromArray(light.sunFrom);
        floods.forEach(function (flood) {
            flood.intensity = ground.floodlights === "ON" ? light.floods : 0;
        });

        const kits = kitsOf(script, setting);
        ["batting", "fielding"].forEach(function (side) {
            const kit = kits[side] || {};
            colours[side + "Shirt"].color.set(colourOf(kit.shirt, PLAIN.whites));
            colours[side + "Legs"].color.set(colourOf(kit.trousers, PLAIN.whites));
            colours[side].color.set(colourOf(kit.cap, PLAIN[side]));
            dressSponsor(colours[side + "Sponsor"], kit.sponsor);
        });
        // A script from before there were women's matches says nothing, and is a men's
        const cast = script.cast || {};
        women = cast.category === "WOMEN";
        Object.keys(figures).forEach(function (actor) {
            if (actor !== "umpire" && actor !== "squareLegUmpire") {
                castAs(figures[actor], women);
            }
        });
        fielders.forEach(function (fielder) {
            castAs(fielder, women);
        });
        if (season) {
            season.squad.forEach(function (player) {
                castAs(player, women);
            });
        }
        ballSize = (cast.ballRadiusM || BALL_RADIUS) / BALL_RADIUS;
        return ground;
    }

    // Writes a side's sponsor on its shirts, or takes it off when it has none. The name is only drawn again when it
    // changes, which is once a match
    function dressSponsor(material, sponsor) {
        const said = sponsor && sponsor.name ? JSON.stringify(sponsor) : "";
        if (material.userData.said === said) {
            return;
        }
        material.userData.said = said;
        if (material.map) {
            material.map.dispose();
            material.map = null;
        }
        if (said) {
            material.map = brandTexture(sponsor, 288, 96);
        }
        material.visible = !!said;
        material.needsUpdate = true;
    }

    // Puts everything where it is at a time in the script, and films it
    function show(playing, t, shot, options) {
        const trackBall = ballAt(playing, t);
        Object.keys(figures).forEach(function (actor) {
            figures[actor].root.visible = !!playing.tracks[actor];
        });
        if (playing.tracks.bowler) {
            poseBowler(figures.bowler, playing, t);
        }
        if (playing.tracks.striker) {
            poseStriker(figures.striker, playing, t);
        }
        if (playing.tracks.nonStriker) {
            poseNonStriker(figures.nonStriker, playing, t);
        }
        if (playing.tracks.keeper) {
            poseFielder(figures.keeper, playing, "keeper", t, trackBall);
        }
        ["umpire", "squareLegUmpire"].forEach(function (actor) {
            if (playing.tracks[actor]) {
                poseUmpire(figures[actor], playing, actor, t);
            }
        });
        fielders.forEach(function (figure, i) {
            figure.root.visible = i < playing.fielders.length;
            if (figure.root.visible) {
                poseFielder(figure, playing, playing.fielders[i], t, trackBall);
            }
        });
        wickets.forEach(function (wicket) {
            poseWicket(wicket, playing, t);
        });
        celebrate(playing, t);

        const filmed = options && options.camera;
        // Ball-tracking is a picture of its own, which the script's tracking shot or a camera asked for shows
        const tracking = playing.script.tracking && (filmed ? filmed === "TRACKING" : shot.kind === "TRACKING")
                ? playing.script.tracking : null;
        const tracked = track(playing, tracking, t);
        announce(playing, tracking, t);
        if (tracking) {
            // Only the ball, its path and the stumps
            Object.keys(figures).forEach(function (actor) {
                figures[actor].root.visible = false;
            });
            fielders.forEach(function (figure) {
                figure.root.visible = false;
            });
        }

        let where = tracking ? tracked : trackBall;
        const taken = playing.taken;
        const catcher = taken ? figures[taken.actor] || fielders[playing.fielders.indexOf(taken.actor)] : null;
        if (where && catcher && t > taken.t) {
            // Once it's caught the ball is in the catcher's hand, wherever that goes
            const hand = fromFigure(catcher, catcher.handR);
            const held = smooth(taken.t, taken.t + 120, t);
            where = { x: lerp(where.x, hand.x, held), y: lerp(where.y, hand.y, held), z: lerp(where.z, hand.z, held) };
        }
        ball.visible = ballShadow.visible = trail.visible = where !== null;
        if (tracking) {
            ballShadow.visible = trail.visible = false;
        }
        if (where) {
            ball.position.set(where.x, Math.max(where.y, BALL_RADIUS * ballSize), where.z);
            ballShadow.position.set(where.x, .03, where.z);
            const positions = trail.geometry.attributes.position;
            let last = where;
            for (let i = 0; i < TRAIL; i++) {
                const earlier = i && !(catcher && t > taken.t) ? ballAt(playing, t - i * 12) || last : last;
                positions.setXYZ(i, earlier.x, Math.max(earlier.y, BALL_RADIUS * ballSize), earlier.z);
                last = earlier;
            }
            positions.needsUpdate = true;
        }

        const chosen = options && options.camera;
        const view = chosen && chosen.from ? chosen
                : (CAMERAS[chosen] || CAMERAS[shot.kind] || CAMERAS.WIDE)(viewOf(playing, shot, t),
                        where || (playing.ball ? playing.ball.keys[0] : { x: 0, y: 1, z: 0 }));
        camera.position.fromArray(view.from);
        // A narrow picture keeps what a wide one shows from side to side, by seeing more above and below
        camera.fov = 2 * Math.atan(Math.tan(view.fov * Math.PI / 360) * Math.max(1, 1.6 / camera.aspect))
                * 180 / Math.PI;
        camera.lookAt(view.at[0], view.at[1], view.at[2]);
        camera.updateProjectionMatrix();
        // Drawn bigger the further off it is, or it would be lost against the crowd, as television picks it out
        ball.scale.setScalar(ballSize * (tracking ? 1 : Math.max(1, camera.position.distanceTo(ball.position)
                * Math.tan(camera.fov * Math.PI / 360) / 2.9)));
        const lodged = tracking ? null : playing.lodged;
        lodgedMark.visible = !!lodged && t >= lodged.t;
        if (lodgedMark.visible) {
            // It closes in on the ball over half a second and stays, the same size in the picture however far off
            const closing = 1 - smooth(lodged.t, lodged.t + 500, t);
            lodgedMark.position.set(lodged.x, lodged.y, lodged.z);
            lodgedMark.quaternion.copy(camera.quaternion);
            lodgedMark.scale.setScalar(camera.position.distanceTo(lodgedMark.position)
                    * Math.tan(camera.fov * Math.PI / 360) * (.045 + .13 * closing));
            lodgedMark.material.opacity = .95 - .45 * closing;
        }
        tag.style.display = shot.replay && !chosen ? "block" : "none";
        renderer.render(scene, camera);
    }

    // The shot being shown so long into watching a script, the script's time within it, and whether there is more
    // to watch
    function after(playing, watched) {
        const shots = playing.shots;
        for (let i = 0; i < shots.length; i++) {
            const lasts = (shots[i].toMs - shots[i].fromMs) / shots[i].rate;
            if (watched < lasts) {
                return { shot: shots[i], t: shots[i].fromMs + watched * shots[i].rate, more: true };
            }
            watched -= lasts;
        }
        const last = shots[shots.length - 1] || { kind: "WIDE", fromMs: 0, toMs: playing.script.durationMs };
        return { shot: last, t: last.toMs, more: false };
    }

    // Shows the frame so long into watching a script, and gives back what after does
    function showAfter(playing, watched, options) {
        const now = after(playing, watched);
        show(playing, now.t, now.shot, options);
        return now;
    }

    // Tells whoever is playing the moment of each cue the first time the picture gets to it, so that the page can
    // hold a result back until it has been seen. A slow-motion replay goes over cues that have been told already
    function tell(playing, told, t, options) {
        if (!options || typeof options.onCue !== "function") {
            return;
        }
        (playing.script.cues || []).forEach(function (cue, i) {
            if (!told[i] && t >= cue.t) {
                told[i] = true;
                try {
                    options.onCue(cue);
                } catch (e) {
                    // The page's mistake mustn't stop the moment, whose end something may be waiting for
                    console.error(e);
                }
            }
        });
    }

    let lost = false;
    let disposed = false;
    let current = null;
    let request = 0;
    let shown = null;

    function resize() {
        const width = Math.max(1, frameElement.clientWidth);
        const height = Math.max(1, frameElement.clientHeight);
        renderer.setSize(width, height, false);
        camera.aspect = width / height;
        camera.updateProjectionMatrix();
    }

    function stop(outcome, error) {
        const was = current;
        current = null;
        cancelAnimationFrame(request);
        request = 0;
        tag.style.display = "none";
        panel.style.display = banner.style.display = "none";
        if (was) {
            if (error) {
                was.reject(error);
            } else {
                was.resolve(outcome);
            }
        }
    }

    function tick(now) {
        request = 0;
        if (!current) {
            return;
        }
        // The time is only counted while it's being watched, so a moment waits for a tab that was hidden
        current.watched += Math.min(100, now - (current.last === null ? now : current.last));
        current.last = now;
        shown = { playing: current.playing, watched: current.watched, options: current.options };
        const reached = showAfter(current.playing, current.watched, current.options);
        tell(current.playing, current.told, reached.t, current.options);
        // Being told of a cue may have ended the moment
        if (!current) {
            return;
        }
        if (reached.more) {
            request = requestAnimationFrame(tick);
        } else {
            stop({ skipped: false });
        }
    }

    function wake() {
        if (current && !request && !document.hidden) {
            current.last = null;
            request = requestAnimationFrame(tick);
        }
    }

    // Nothing is drawn for a tab nobody is looking at
    function onVisibility() {
        if (document.hidden) {
            cancelAnimationFrame(request);
            request = 0;
        } else {
            wake();
        }
    }

    function onLost(event) {
        // Asking for it back is what lets a later moment be played
        event.preventDefault();
        lost = true;
        stop(null, new Error("The 3D picture was lost"));
    }

    function onRestored() {
        lost = false;
    }

    document.addEventListener("visibilitychange", onVisibility);
    canvas.addEventListener("webglcontextlost", onLost);
    canvas.addEventListener("webglcontextrestored", onRestored);
    // The stage is as big as the element it's in, which can change without the window changing
    const observer = new ResizeObserver(function () {
        resize();
        if (shown && !request && !lost) {
            showAfter(shown.playing, shown.watched, shown.options);
        }
    });
    observer.observe(frameElement);
    resize();

    return {
        get supported() {
            return !lost && !disposed;
        },
        play: function (script, options) {
            stop({ skipped: true });
            if (lost || disposed) {
                return Promise.reject(new Error(UNSUPPORTED));
            }
            return new Promise(function (resolve, reject) {
                try {
                    current = {
                        playing: prepare(script, dress(script, options)), watched: 0, last: null,
                        options: options || null, told: [],
                        resolve: resolve, reject: reject
                    };
                    shown = { playing: current.playing, watched: 0, options: current.options };
                    showAfter(current.playing, 0, current.options);
                } catch (e) {
                    current = null;
                    reject(e);
                    return;
                }
                wake();
            });
        },
        frame: function (script, options) {
            stop({ skipped: true });
            if (lost || disposed) {
                return null;
            }
            const playing = prepare(script, dress(script, options));
            resize();
            if (options && options.atMs !== undefined) {
                const kind = CAMERAS[options.camera] ? options.camera : "WIDE";
                show(playing, options.atMs, { kind: kind, fromMs: 0, toMs: script.durationMs, replay: false },
                        options);
            } else {
                showAfter(playing, options && options.watchedMs || 0, options);
            }
            shown = null;
            return canvas;
        },
        skip: function () {
            stop({ skipped: true });
        },
        dispose: function () {
            if (disposed) {
                return;
            }
            stop({ skipped: true });
            disposed = true;
            observer.disconnect();
            document.removeEventListener("visibilitychange", onVisibility);
            canvas.removeEventListener("webglcontextlost", onLost);
            canvas.removeEventListener("webglcontextrestored", onRestored);
            discard(scene);
            Object.keys(colours).forEach(function (name) {
                colours[name].dispose();
            });
            renderer.dispose();
            frameElement.remove();
        }
    };
}
