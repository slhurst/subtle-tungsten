// A prototype of docs/3d-moments.md: four canned moments, played on a stage built from primitives. It isn't wired
// into a match. The plan has the server work out each moment's geometry and send it as a script; here the scripts are
// made up in this file, so that the look can be judged before any of that is built.
//
// Everything on the stage is a pure function of the script's time, so a replay from another angle, in slow motion,
// is the same moment played again, and ?moment=six&w=3.5 shows one frame, which is how the drawing gets checked.
//
// Distances are metres. The bowler runs towards +z, a right-hander's off side is +x, and y is up.

import * as THREE from "three";

var STUMPS_Z = 10.06;
var ROPE = 64;
var STAND = { inner: 70, outer: 92, wall: 1.2 };
var BALL_RADIUS = .05;
var HOME = 0x7b1e3a;
var AWAY = 0x1f4e8c;

// The stands, as the League would give them: each a part of the ring, with its own height
var STANDS = [
    { from: 0, to: 58, height: 15 }, { from: 62, to: 118, height: 8 }, { from: 122, to: 178, height: 12 },
    { from: 182, to: 238, height: 17 }, { from: 242, to: 298, height: 7 }, { from: 302, to: 358, height: 11 }
];

function clamp(x) {
    return Math.max(0, Math.min(1, x));
}

// Eases from 0 at a to 1 at b
function smooth(a, b, x) {
    var t = clamp((x - a) / (b - a));
    return t * t * (3 - 2 * t);
}

function lerp(a, b, t) {
    return a + (b - a) * t;
}

// The same crowd every time, so a frame can be compared with the last one
function seeded(seed) {
    return function () {
        seed = seed + 0x6D2B79F5 | 0;
        var t = Math.imul(seed ^ seed >>> 15, 1 | seed);
        t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t;
        return ((t ^ t >>> 14) >>> 0) / 4294967296;
    };
}

// How high the seating is at a place, or 0 where there's none
function standHeightAt(x, z) {
    var r = Math.hypot(x, z);
    var degrees = (Math.atan2(x, z) * 180 / Math.PI + 360) % 360;
    var stand = STANDS.find(function (s) {
        return degrees >= s.from && degrees <= s.to;
    });
    if (!stand || r < STAND.inner || r > STAND.outer) {
        return 0;
    }
    return STAND.wall + (r - STAND.inner) / (STAND.outer - STAND.inner) * (stand.height - STAND.wall);
}

function mesh(geometry, colour, options) {
    return new THREE.Mesh(geometry, new THREE.MeshLambertMaterial(Object.assign({ color: colour }, options)));
}

function buildGround(scene) {
    var around = mesh(new THREE.CircleGeometry(400, 48), 0x3d5a3a);
    around.rotation.x = -Math.PI / 2;
    around.position.y = -.02;
    scene.add(around);

    // Mown in stripes across the line of the pitch
    var canvas = document.createElement("canvas");
    canvas.width = canvas.height = 512;
    var context = canvas.getContext("2d");
    for (var i = 0; i < 16; i++) {
        context.fillStyle = i % 2 ? "#4c9a45" : "#449040";
        context.fillRect(0, i * 32, 512, 32);
    }
    var texture = new THREE.CanvasTexture(canvas);
    texture.colorSpace = THREE.SRGBColorSpace;
    var outfield = new THREE.Mesh(new THREE.CircleGeometry(STAND.inner, 96),
            new THREE.MeshLambertMaterial({ map: texture }));
    outfield.rotation.x = -Math.PI / 2;
    scene.add(outfield);

    var rope = mesh(new THREE.TorusGeometry(ROPE, .12, 6, 128), 0xffffff);
    rope.rotation.x = Math.PI / 2;
    rope.position.y = .1;
    scene.add(rope);

    var square = mesh(new THREE.PlaneGeometry(22, 26), 0x5aa650);
    square.rotation.x = -Math.PI / 2;
    square.position.y = .005;
    scene.add(square);
    var pitch = mesh(new THREE.PlaneGeometry(3.05, 2 * STUMPS_Z + 2.6), 0xcdb98a);
    pitch.rotation.x = -Math.PI / 2;
    pitch.position.y = .01;
    scene.add(pitch);

    [-1, 1].forEach(function (end) {
        // The popping crease, the bowling crease and the two return creases
        [[3.05, .05, 0, STUMPS_Z - 1.22], [2.64, .05, 0, STUMPS_Z], [.05, 2.44, 1.32, STUMPS_Z - .2],
            [.05, 2.44, -1.32, STUMPS_Z - .2]].forEach(function (line) {
            var crease = mesh(new THREE.PlaneGeometry(line[0], line[1]), 0xffffff);
            crease.rotation.x = -Math.PI / 2;
            crease.position.set(line[2], .015, end * line[3]);
            scene.add(crease);
        });
        var screen = mesh(new THREE.BoxGeometry(12, 6, .4), 0xf4f4f4);
        screen.position.set(0, 3, end * 67.5);
        scene.add(screen);
    });
}

function buildStands(scene) {
    var random = seeded(7);
    var places = [];
    STANDS.forEach(function (stand) {
        var profile = [new THREE.Vector2(STAND.inner, 0), new THREE.Vector2(STAND.inner, STAND.wall),
            new THREE.Vector2(STAND.outer, stand.height), new THREE.Vector2(STAND.outer + .5, stand.height + 3),
            new THREE.Vector2(STAND.outer + .5, 0)];
        var from = stand.from * Math.PI / 180;
        var sweep = (stand.to - stand.from) * Math.PI / 180;
        scene.add(mesh(new THREE.LatheGeometry(profile, 24, from, sweep), 0x8d9299, { side: THREE.DoubleSide }));
        for (var i = 0; i < 1500; i++) {
            // Fuller at the front, as grounds are
            var r = STAND.inner + .8 + Math.pow(random(), 1.3) * (STAND.outer - STAND.inner - 1.6);
            var angle = from + random() * sweep;
            places.push({ x: r * Math.sin(angle), z: r * Math.cos(angle), angle: angle, pick: random() });
        }
    });
    var crowd = new THREE.InstancedMesh(new THREE.BoxGeometry(.5, .8, .45), new THREE.MeshLambertMaterial(),
            places.length);
    var at = new THREE.Object3D();
    var colour = new THREE.Color();
    var others = [0xe8e2d0, 0xd9d9d9, 0x3a3a44, 0xcaa24a, 0x9fb7c9, 0xb5533c];
    places.forEach(function (place, i) {
        at.position.set(place.x, standHeightAt(place.x, place.z) + .4, place.z);
        at.rotation.y = place.angle;
        at.updateMatrix();
        crowd.setMatrixAt(i, at.matrix);
        colour.set(place.pick < .45 ? HOME : place.pick < .6 ? AWAY : others[Math.floor(place.pick * 997) % 6]);
        crowd.setColorAt(i, colour);
    });
    scene.add(crowd);
}

// Three stumps and two bails, each able to be knocked about on its own
function buildStumps(scene, z) {
    var stumps = [-.1143, 0, .1143].map(function (x) {
        var pivot = new THREE.Group();
        pivot.position.set(x, 0, z);
        var stump = mesh(new THREE.CylinderGeometry(.019, .019, .71, 8), 0xf1e2b0);
        stump.position.y = .355;
        pivot.add(stump);
        scene.add(pivot);
        return pivot;
    });
    var bails = [-.057, .057].map(function (x) {
        var bail = mesh(new THREE.CylinderGeometry(.012, .012, .11, 6), 0xf1e2b0);
        bail.userData.home = new THREE.Vector3(x, .725, z);
        scene.add(bail);
        return bail;
    });
    return { stumps: stumps, bails: bails };
}

// A blob on the grass, which says where something is far better than proper shadows would at this size
function shadow(radius) {
    var disc = new THREE.Mesh(new THREE.CircleGeometry(radius, 16),
            new THREE.MeshBasicMaterial({ color: 0x000000, transparent: true, opacity: .28, depthWrite: false }));
    disc.rotation.x = -Math.PI / 2;
    return disc;
}

// A figure facing +z, whose arms and legs swing from the shoulder and the hip. Its right arm is on its -x side
function buildFigure(scene, shirt, legs, cap) {
    var group = new THREE.Group();
    var body = new THREE.Group();
    group.add(body);
    var torso = mesh(new THREE.CapsuleGeometry(.17, .36, 4, 10), shirt);
    torso.position.y = 1.2;
    body.add(torso);
    var head = mesh(new THREE.SphereGeometry(.115, 12, 10), 0xd9a47a);
    head.position.y = 1.68;
    body.add(head);
    var hat = mesh(new THREE.CylinderGeometry(.12, .125, .08, 12), cap);
    hat.position.y = 1.76;
    body.add(hat);
    var limb = function (x, y, radius, length, colour) {
        var pivot = new THREE.Group();
        pivot.position.set(x, y, 0);
        var part = mesh(new THREE.CapsuleGeometry(radius, length, 4, 8), colour);
        part.position.y = -length / 2 - radius;
        pivot.add(part);
        body.add(pivot);
        return pivot;
    };
    var figure = {
        group: group, body: body,
        armR: limb(-.25, 1.47, .055, .5, shirt), armL: limb(.25, 1.47, .055, .5, shirt),
        legR: limb(-.1, .9, .075, .72, legs), legL: limb(.1, .9, .075, .72, legs)
    };
    var blob = shadow(.4);
    blob.position.y = .02;
    group.add(blob);
    scene.add(group);
    return figure;
}

// Stands a figure somewhere, facing a point, with its limbs at rest
function place(figure, x, z, towardsX, towardsZ) {
    figure.group.position.set(x, 0, z);
    figure.group.rotation.y = Math.atan2(towardsX - x, towardsZ - z);
    figure.body.position.y = 0;
    [figure.armL, figure.armR, figure.legL, figure.legR].forEach(function (part) {
        part.rotation.set(0, 0, 0);
    });
}

function run(figure, phase) {
    figure.legL.rotation.x = .9 * Math.sin(phase);
    figure.legR.rotation.x = -.9 * Math.sin(phase);
    figure.armL.rotation.x = -.7 * Math.sin(phase);
    figure.armR.rotation.x = .7 * Math.sin(phase);
    figure.body.position.y = .06 * Math.abs(Math.cos(phase));
}

// Arms up and a jump or two, from the given moment
function cheer(figure, since) {
    if (since <= 0) {
        return;
    }
    var up = -Math.PI * smooth(0, .3, since);
    figure.armL.rotation.x = up;
    figure.armR.rotation.x = up;
    figure.armL.rotation.z = -.3;
    figure.armR.rotation.z = .3;
    figure.body.position.y = .3 * Math.abs(Math.sin(since * 6)) * Math.exp(-since * .8);
}

function reach(figure, amount) {
    figure.armL.rotation.x = figure.armR.rotation.x = -1.5 * amount;
}

// The fielders of a field with two slips, for a right-hander, each where they start
var FIELD = {
    keeper: [.35, 19.2], firstSlip: [1.6, 19.6], secondSlip: [2.7, 19.3], gully: [7.5, 16], point: [28, 10],
    cover: [25, -10], midOff: [12, -26], midOn: [-12, -26], midwicket: [-25, -2], fineLeg: [-24, 50]
};

// The path of a delivery, from the hand, off the pitch and on to where it is met. o has the ball's release, where it
// lands, how far it swings (towards +x), and where it is at the batter
function delivery(o) {
    var released = 2.2;
    var flight = .72;
    var from = { x: o.releaseX, y: 2.15, z: -8.9 };
    var pitched = released + flight * (o.landZ - from.z) / (o.atZ - from.z);
    return {
        released: released, pitched: pitched, met: released + flight,
        at: function (t) {
            if (t < pitched) {
                var s = (t - released) / (pitched - released);
                // Swing is late: the ball sets off for a spot short of where the swing takes it
                return new THREE.Vector3(from.x + (o.landX - o.swing - from.x) * s + o.swing * s * s,
                        from.y * (1 - s) * (1 + .45 * s) + BALL_RADIUS, lerp(from.z, o.landZ, s));
            }
            var u = (t - pitched) / (released + flight - pitched);
            return new THREE.Vector3(lerp(o.landX, o.atX, u), o.atY * u + o.pop * u * (1 - u) + BALL_RADIUS * (1 - u),
                    lerp(o.landZ, o.atZ, u));
        }
    };
}

// Each moment says where the ball is after it's met, what the bat does, what the fielders do, and how it's filmed
function bowled() {
    var ball = delivery({ releaseX: -.75, landX: .42, landZ: 4.2, swing: .3, atX: .1143, atY: .58, atZ: STUMPS_Z,
        pop: .12 });
    return {
        title: "Bowled him!", text: "38.2 Hartley to Okafor: swings in late, nips back, and the off stump is gone",
        ball: ball, bat: { stroke: .1, through: .35 }, wicketAt: ball.met, end: ball.met + 1.6,
        after: function (since) {
            return new THREE.Vector3(.1143 + .25 * since, Math.max(BALL_RADIUS, .58 + .6 * since - 4.9 * since * since),
                    STUMPS_Z + 5 * (1 - Math.exp(-1.3 * since)));
        },
        cuts: [
            { from: 1, to: ball.met + 1.1, rate: 1, camera: "behindArm" },
            { from: ball.released - .05, to: ball.met + 1.5, rate: .3, camera: "stumps", replay: true }
        ]
    };
}

function caught() {
    var ball = delivery({ releaseX: -.75, landX: .5, landZ: 3.4, swing: -.2, atX: .62, atY: .95, atZ: 8.9, pop: .2 });
    var hands = new THREE.Vector3(2.3, .95, 19.1);
    var edge = .5;
    return {
        title: "Caught at second slip!", text: "12.5 Hartley to Okafor: leaves him off the seam, takes the edge",
        ball: ball, bat: { stroke: .1, through: .55 }, wicketAt: ball.met + edge, catcher: "secondSlip", hands: hands,
        edge: edge, end: ball.met + 2.6,
        after: function (since) {
            if (since < edge) {
                var u = since / edge;
                var p = new THREE.Vector3(.62, .95 + BALL_RADIUS, 8.9).lerp(hands, u);
                p.y += .25 * u * (1 - u);
                return p;
            }
            // Held, then thrown up
            var thrown = since - edge - .45;
            var up = thrown > 0 ? Math.max(0, 9 * thrown - 4.9 * thrown * thrown) : 0;
            return new THREE.Vector3(hands.x, (thrown > 0 ? 2.1 : hands.y) + up, hands.z);
        },
        cuts: [
            { from: 1, to: ball.met + 1.5, rate: 1, camera: "behindArm" },
            { from: ball.pitched - .1, to: ball.met + 2.5, rate: .3, camera: "slips", replay: true }
        ]
    };
}

function six() {
    var ball = delivery({ releaseX: -.75, landX: .05, landZ: 6.4, swing: .1, atX: .05, atY: .75, atZ: 8.8, pop: .1 });
    var hit = new THREE.Vector3(.05, .75, 8.8);
    var lands = new THREE.Vector3(-24, 0, -75);
    lands.y = standHeightAt(lands.x, lands.z) + .5;
    var hang = 4.4;
    var lift = (lands.y - hit.y + 4.9 * hang * hang) / hang;
    return {
        title: "Six!", text: "17.3 Hartley to Okafor: too full, and that's gone a long way back over long on",
        ball: ball, bat: { stroke: 2.5, through: .2 }, end: ball.met + hang + 1.6,
        after: function (since) {
            if (since >= hang) {
                return lands.clone();
            }
            var p = hit.clone().lerp(lands, since / hang);
            p.y = hit.y + lift * since - 4.9 * since * since;
            return p;
        },
        cuts: [
            { from: 1, to: ball.met + .3, rate: 1, camera: "behindArm" },
            { from: ball.met + .3, to: ball.met + hang + 1.5, rate: 1, camera: "behindBatter" }
        ]
    };
}

function four() {
    var ball = delivery({ releaseX: -.75, landX: .55, landZ: 5.6, swing: -.1, atX: .6, atY: .55, atZ: 8.6, pop: .1 });
    var hit = new THREE.Vector3(.6, 0, 8.6);
    var way = new THREE.Vector3(1, 0, -.02).normalize();
    var toRope = 62.5;
    var time = 3.3;
    return {
        title: "Four!", text: "24.1 Hartley to Okafor: width, and he threads it between point and cover",
        ball: ball, bat: { stroke: 1.7, through: .2 }, chasers: ["point", "cover"], hit: hit, way: way,
        end: ball.met + time + 1.2,
        after: function (since) {
            var u = Math.min(1, since / time);
            // It slows across the outfield, and dies against the boards
            var gone = toRope * (1.5 * u - .5 * u * u) + (since > time ? 4 * (1 - Math.exp(-2 * (since - time))) : 0);
            var p = hit.clone().addScaledVector(way, gone);
            p.y = BALL_RADIUS + .35 * Math.abs(Math.sin(since * 9)) * Math.exp(-since * 2.2);
            return p;
        },
        cuts: [
            { from: 1, to: ball.met + .3, rate: 1, camera: "behindArm" },
            { from: ball.met + .3, to: ball.met + time + 1.1, rate: 1, camera: "high" }
        ]
    };
}

var MOMENTS = { bowled: bowled, caught: caught, six: six, four: four };

// Where each camera is, what it looks at, and its lens, given where the ball is
var CAMERAS = {
    behindArm: function () {
        return { from: [0, 15, -84], at: [0, .9, 2.5], fov: 6.4 };
    },
    stumps: function () {
        return { from: [6.6, 1.1, 6.6], at: [0, .7, STUMPS_Z + .2], fov: 30 };
    },
    slips: function () {
        return { from: [7.5, 2.4, -2], at: [1.3, 1, 14.5], fov: 17 };
    },
    behindBatter: function (ball) {
        // Looking under the ball, so the ground it is flying over stays in the picture
        return { from: [5, 4.5, 30], at: [ball.x, ball.y * .45, ball.z], fov: 40 };
    },
    high: function (ball) {
        return { from: [-22, 26, 34], at: [ball.x * .75, 0, ball.z * .75], fov: 34 };
    }
};

function start() {
    var canvas = document.getElementById("stage");
    var query = new URLSearchParams(location.search);
    var renderer;
    try {
        // A single frame has to outlast the drawing of it, to be there for a screenshot
        renderer = new THREE.WebGLRenderer({ canvas: canvas, antialias: true, preserveDrawingBuffer: query.has("w") });
    } catch (e) {
        document.getElementById("failed").classList.remove("hidden");
        document.getElementById("caption").classList.add("hidden");
        return;
    }
    renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));

    var scene = new THREE.Scene();
    scene.background = new THREE.Color(0x9ccbf0);
    scene.add(new THREE.HemisphereLight(0xdcecff, 0x4a6b3c, 1.5));
    var sun = new THREE.DirectionalLight(0xfff2d8, 1.8);
    sun.position.set(40, 80, -30);
    scene.add(sun);
    var camera = new THREE.PerspectiveCamera(30, 1, .3, 600);

    buildGround(scene);
    buildStands(scene);
    var wicket = buildStumps(scene, STUMPS_Z);
    buildStumps(scene, -STUMPS_Z);

    var whites = 0xf3efe2;
    var fielders = {};
    Object.keys(FIELD).forEach(function (name) {
        fielders[name] = buildFigure(scene, whites, whites, AWAY);
    });
    var bowler = buildFigure(scene, whites, whites, AWAY);
    var striker = buildFigure(scene, whites, whites, HOME);
    var nonStriker = buildFigure(scene, whites, whites, HOME);
    var umpire = buildFigure(scene, 0x20242c, 0x20242c, 0xf3efe2);
    // The bat swings from the hands, in the plane of the pitch
    var bat = new THREE.Group();
    bat.position.set(0, .95, .32);
    var blade = mesh(new THREE.BoxGeometry(.11, .86, .05), 0xe3c58a);
    blade.position.y = -.43;
    bat.add(blade);
    striker.body.add(bat);

    var ball = mesh(new THREE.SphereGeometry(BALL_RADIUS, 12, 10), 0xb3171d);
    scene.add(ball);
    var ballShadow = shadow(.09);
    scene.add(ballShadow);
    var TRAIL = 22;
    var trail = new THREE.Line(new THREE.BufferGeometry().setAttribute("position",
            new THREE.BufferAttribute(new Float32Array(TRAIL * 3), 3)),
            new THREE.LineBasicMaterial({ color: 0xffffff, transparent: true, opacity: .55 }));
    trail.frustumCulled = false;
    scene.add(trail);

    var moment = null;

    // Where the ball is at a time in the script, or null while it's still in the bowler's hand
    function ballAt(t) {
        if (t < moment.ball.released) {
            return null;
        }
        return t < moment.ball.met ? moment.ball.at(t) : moment.after(t - moment.ball.met);
    }

    function poseBowler(t) {
        var released = moment.ball.released;
        var z = t < released ? -9.3 - (released - t) * 6.5 : -9.3 + 4 * (1 - Math.exp(-(t - released) * 1.6));
        place(bowler, -.75, z, -.75, 100);
        if (t < released + .9) {
            run(bowler, t * 9);
        }
        var action = (t - (released - .3)) / .6;
        if (action > 0 && action < 1) {
            // Over the top: the arm is straight up as the ball goes
            bowler.armR.rotation.x = -2 * Math.PI + 2 * Math.PI * action;
            bowler.armL.rotation.x = -1.2 * (1 - action);
        }
        if (moment.wicketAt) {
            cheer(bowler, t - moment.wicketAt - .15);
        }
    }

    function poseStriker(t) {
        place(striker, -.28, STUMPS_Z - 1.15, 100, STUMPS_Z - 1.15);
        reach(striker, .5);
        var met = moment.ball.met;
        // Picked up as the bowler lets go, then through the line of the ball
        var lifted = lerp(-.35, -1.9, smooth(moment.ball.released - .2, moment.ball.released + .25, t));
        var swing = smooth(met - .2, met + moment.bat.through, t);
        bat.rotation.z = lerp(lifted, moment.bat.stroke, swing);
        striker.legL.rotation.z = -.35 * smooth(met - .3, met - .05, t);
    }

    function poseFielders(t) {
        var since = t - moment.ball.met;
        Object.keys(FIELD).forEach(function (name) {
            var figure = fielders[name];
            var x = FIELD[name][0];
            var z = FIELD[name][1];
            place(figure, x, z, 0, STUMPS_Z - 1.2);
            var chasing = moment.chasers && moment.chasers.indexOf(name) >= 0;
            if (chasing && since > .25) {
                // Towards where the ball will pass nearest, as fast as a fielder runs
                var along = Math.max(0, (x - moment.hit.x) * moment.way.x + (z - moment.hit.z) * moment.way.z) + 14;
                var targetX = moment.hit.x + moment.way.x * along;
                var targetZ = moment.hit.z + moment.way.z * along;
                var far = Math.hypot(targetX - x, targetZ - z);
                var gone = Math.min(far, 7.5 * (since - .25));
                place(figure, x + (targetX - x) * gone / far, z + (targetZ - z) * gone / far, targetX, targetZ);
                if (gone < far) {
                    run(figure, since * 10);
                }
            } else if (name === moment.catcher) {
                var moved = smooth(0, moment.edge, since);
                place(figure, lerp(x, moment.hands.x + .1, moved), lerp(z, moment.hands.z + .25, moved), 0, 9);
                reach(figure, since < moment.edge + .45 ? moved : 0);
                cheer(figure, since - moment.edge - .45);
            } else if (name === "keeper" || name === "firstSlip" || name === "secondSlip" || name === "gully") {
                reach(figure, .4);
            }
            if (moment.wicketAt && name !== moment.catcher) {
                cheer(figure, t - moment.wicketAt - .2 - (x * x + z * z) * .0004);
            }
        });
    }

    function poseWicket(t) {
        var since = moment.wicketAt && !moment.catcher ? t - moment.wicketAt : -1;
        wicket.stumps.forEach(function (stump, i) {
            // The off stump goes back out of the ground, and takes the middle one a little way with it
            var knocked = since > 0 ? smooth(0, .4, since) : 0;
            stump.rotation.x = knocked * (i === 2 ? 1.05 : i === 1 ? .22 : 0);
            stump.rotation.z = knocked * (i === 2 ? -.3 : 0);
        });
        wicket.bails.forEach(function (bail, i) {
            bail.position.copy(bail.userData.home);
            bail.rotation.set(0, 0, Math.PI / 2);
            if (since > 0) {
                var flown = Math.min(since, 1.05);
                bail.position.x += (i ? 1.3 : -.5) * flown;
                bail.position.z += (i ? 2.6 : 1.7) * flown;
                bail.position.y = Math.max(.012, .725 + (i ? 3.4 : 2.6) * since - 4.9 * since * since);
                bail.rotation.set(flown * 14, flown * 9, Math.PI / 2);
            }
        });
    }

    // Puts everything where it is at a time in the script
    function show(t, cut) {
        poseBowler(t);
        poseStriker(t);
        poseFielders(t);
        poseWicket(t);
        place(nonStriker, 1.1, -STUMPS_Z + .6, 1.1, 100);
        place(umpire, 0, -STUMPS_Z - 1.6, 0, 100);

        var where = ballAt(t);
        ball.visible = ballShadow.visible = where !== null;
        if (where) {
            ball.position.copy(where);
            ballShadow.position.set(where.x, .03, where.z);
        }
        var positions = trail.geometry.attributes.position;
        var last = where || new THREE.Vector3();
        for (var i = 0; i < TRAIL; i++) {
            var earlier = ballAt(t - i * .012) || last;
            positions.setXYZ(i, earlier.x, earlier.y, earlier.z);
            last = earlier;
        }
        positions.needsUpdate = true;
        trail.visible = where !== null;

        var view = CAMERAS[cut.camera](where || new THREE.Vector3(0, 1, 0));
        camera.position.fromArray(view.from);
        camera.fov = view.fov;
        camera.lookAt(view.at[0], view.at[1], view.at[2]);
        camera.updateProjectionMatrix();
        // Drawn bigger the further off it is, or it would be lost against the crowd, as television picks it out
        ball.scale.setScalar(Math.max(1, camera.position.distanceTo(ball.position) * Math.tan(view.fov * Math.PI / 360)
                / 4));
        document.getElementById("replayTag").classList.toggle("hidden", !cut.replay);
        renderer.render(scene, camera);
    }

    // The cut being shown after so long watching, and the script's time within it; the last frame once it's over
    function showAfter(watched) {
        var cuts = moment.cuts;
        for (var i = 0; i < cuts.length; i++) {
            var lasts = (cuts[i].to - cuts[i].from) / cuts[i].rate;
            if (watched < lasts) {
                show(cuts[i].from + watched * cuts[i].rate, cuts[i]);
                return true;
            }
            watched -= lasts;
        }
        show(cuts[cuts.length - 1].to, cuts[cuts.length - 1]);
        return false;
    }

    function resize() {
        renderer.setSize(window.innerWidth, window.innerHeight, false);
        camera.aspect = window.innerWidth / window.innerHeight;
    }

    var began = 0;
    var playing = false;

    function frame(now) {
        if (!playing) {
            return;
        }
        playing = showAfter((now - began) / 1000);
        requestAnimationFrame(frame);
    }

    function play(name) {
        moment = MOMENTS[name]();
        document.getElementById("captionTitle").textContent = moment.title;
        document.getElementById("captionText").textContent = moment.text;
        document.querySelectorAll("#controls button").forEach(function (button) {
            button.classList.toggle("active", button.dataset.moment === name);
        });
        began = performance.now();
        if (!playing) {
            playing = true;
            requestAnimationFrame(frame);
        }
    }

    Object.keys(MOMENTS).forEach(function (name) {
        var button = document.createElement("button");
        button.dataset.moment = name;
        button.textContent = name.charAt(0).toUpperCase() + name.slice(1);
        button.addEventListener("click", function () {
            play(name);
        });
        document.getElementById("controls").appendChild(button);
    });
    window.addEventListener("resize", function () {
        resize();
        if (!playing && moment) {
            showAfter(Infinity);
        }
    });
    resize();

    var chosen = MOMENTS.hasOwnProperty(query.get("moment")) ? query.get("moment") : "bowled";
    if (query.has("w")) {
        // One frame, for looking at
        moment = MOMENTS[chosen]();
        document.getElementById("captionTitle").textContent = moment.title;
        document.getElementById("captionText").textContent = moment.text;
        showAfter(parseFloat(query.get("w")));
        // As a picture in the canvas's place, because a headless browser's screenshot leaves a WebGL canvas blank
        var still = new Image();
        still.src = canvas.toDataURL();
        still.style.cssText = "display:block;width:100%;height:100%";
        canvas.replaceWith(still);
    } else {
        play(chosen);
    }
}

start();
