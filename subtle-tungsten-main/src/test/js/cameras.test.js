// The 3D stage's cameras (static/moments3d/cameras.js), whose sums need no picture: who is in each one and who is in
// its way. It's an ES module, so it's imported, where the other scripts are loaded into a context
const { test, before } = require("node:test");
const assert = require("node:assert/strict");
const path = require("node:path");
const { pathToFileURL } = require("node:url");

const DIRECTORY = path.join(__dirname, "../../main/resources/static/moments3d");
let cameras;
let script;

before(async function () {
    cameras = await import(pathToFileURL(path.join(DIRECTORY, "cameras.js")));
    script = await import(pathToFileURL(path.join(DIRECTORY, "script.js")));
});

const RELEASE = 2600;
const BAT = 3100;
const END = 6000;

function still(actor, x, z) {
    return { actor: actor, keyframes: [{ t: 0, x: x, y: 0, z: z }] };
}

function moving(actor, places) {
    return { actor: actor, keyframes: places.map(function (place) {
        return { t: place[0], x: place[1], y: 0, z: place[2] };
    }) };
}

// A ball that goes from the bowler's hand past the bat to a place, with whoever else is given
function playing(others, cues, shots, ballTo) {
    const made = {
        seed: 1, durationMs: END, end: "A", ground: { boundaryM: 64 }, cast: {},
        tracks: [{ actor: "ball", keyframes: [{ t: RELEASE, x: 0, y: 2, z: -9 }, { t: BAT, x: 0, y: .7, z: 9 },
            Object.assign({ t: 4500, y: 1.5 }, ballTo || { x: 0, z: 20 })] },
        moving("bowler", [[0, -1, -20], [RELEASE, -1, -9], [RELEASE + 900, -1.2, -4]]), still("striker", .3, 9),
        still("nonStriker", 1.5, -9), still("keeper", 0, 20), still("umpire", 0, -12)].concat(others),
        cues: [{ t: RELEASE, kind: "RELEASE" }, { t: BAT, kind: "BAT", detail: "MISS" }].concat(cues), shots: shots
    };
    return script.prepare(made, script.groundOf(made, null));
}

function shot(kind, fromMs, toMs) {
    return { kind: kind, fromMs: fromMs, toMs: toMs, rate: 1, replay: false };
}

function filmed(play, one, t) {
    return cameras.CAMERAS[one.kind](cameras.viewOf(play, one, t), { x: 0, y: 1, z: 9 });
}

// Where a place comes in a 16:10 picture, from -1 to 1 across and up it
function inPicture(view, x, y, z) {
    const sub = function (a, b) {
        return [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
    };
    const dot = function (a, b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    };
    const unit = function (a) {
        const length = Math.sqrt(dot(a, a));
        return a.map(function (each) {
            return each / length;
        });
    };
    const ahead = unit(sub(view.at, view.from));
    const right = unit([-ahead[2], 0, ahead[0]]);
    const up = [right[1] * ahead[2] - right[2] * ahead[1], right[2] * ahead[0] - right[0] * ahead[2],
        right[0] * ahead[1] - right[1] * ahead[0]];
    const to = sub([x, y, z], view.from);
    const half = Math.tan(view.fov * Math.PI / 360) * dot(to, ahead);
    return { across: dot(to, right) / half / 1.6, up: dot(to, up) / half };
}

function assertSeen(view, x, z, who) {
    [0, 1.9].forEach(function (y) {
        const at = inPicture(view, x, y, z);
        assert.ok(Math.abs(at.across) <= 1 && Math.abs(at.up) <= 1, who + " is out of the picture: "
                + JSON.stringify(at));
    });
}

test("behind the arm takes in the middle all through, and closes in once the ball is let go", function () {
    const arm = shot("BEHIND_ARM", RELEASE - 800, END);
    const play = playing([still("GULLY", 14, 18)], [], [arm]);
    [arm.fromMs, RELEASE, BAT, BAT + 300].forEach(function (t) {
        const view = filmed(play, arm, t);
        ["bowler", "striker", "nonStriker", "keeper"].forEach(function (actor) {
            const at = script.along(play.tracks[actor], t);
            assertSeen(view, at.x, at.z, actor + " at " + t);
        });
    });
    assert.ok(filmed(play, arm, BAT + 300).fov < filmed(play, arm, arm.fromMs).fov);
});

test("behind the arm makes room for a catch it shows, but not for one another camera does", function () {
    const caught = { t: 4500, kind: "CATCH", actor: "GULLY" };
    const gully = still("GULLY", 14, 18);
    const all = shot("BEHIND_ARM", RELEASE - 800, END);
    const view = filmed(playing([gully], [caught], [all], { x: 14, z: 18 }), all, 4500);
    assertSeen(view, 14, 18, "gully");
    const cutAway = shot("BEHIND_ARM", RELEASE - 800, BAT + 150);
    const nearer = filmed(playing([gully], [caught], [cutAway], { x: 14, z: 18 }), cutAway, 4500);
    assert.ok(nearer.fov < view.fov);
});

test("an umpire is filmed from the side nobody is standing on", function () {
    [-1, 1].forEach(function (side) {
        const umpire = shot("UMPIRE", 4000, 5000);
        // In the way of one side's camera, three metres in front of the umpire
        const play = playing([still("MID_OFF", side * .9, -9)], [{ t: 4300, kind: "FINGER", actor: "umpire" }],
                [umpire]);
        delete play.tracks.nonStriker;
        delete play.tracks.bowler;
        const view = filmed(play, umpire, 4300);
        assert.equal(Math.sign(view.from[0]), -side);
        assert.ok(view.from[2] > -12, "from in front");
        // Close enough that the feet are cut off, but not a raised finger
        [1, 2.2].forEach(function (y) {
            const at = inPicture(view, 0, y, -12);
            assert.ok(Math.abs(at.across) <= 1 && Math.abs(at.up) <= 1, JSON.stringify(at));
        });
    });
});

test("a catch in the field is filmed from the striker's side of it", function () {
    const again = shot("CATCH", 4000, 4750);
    const play = playing([still("COVER", 25, -8)], [{ t: 4500, kind: "CATCH", actor: "COVER" }], [again],
            { x: 25, z: -8 });
    const view = filmed(play, again, 4500);
    assertSeen(view, 25, -8, "the catcher");
    // Room for a dive
    assertSeen(view, 23.5, -8, "a diver");
    assert.ok(Math.hypot(view.from[0] - .3, view.from[2] - 9) < Math.hypot(25 - .3, -8 - 9));
});

test("two batters who have won are both in the picture as they run to each other", function () {
    const party = shot("CELEBRATION", 4000, END);
    const play = playing([], [{ t: 3900, kind: "CELEBRATE", actor: "striker", detail: "WIN" }], [party]);
    play.tracks.striker = script.prepare({ tracks: [moving("striker", [[4000, 1.7, 7], [5500, 1, .5]])] },
            play.ground).tracks.striker;
    play.tracks.nonStriker = script.prepare({ tracks: [moving("nonStriker", [[4000, -1.7, -7], [5500, 1, -.5]])] },
            play.ground).tracks.nonStriker;
    [4000, 4700, END].forEach(function (t) {
        const view = filmed(play, party, t);
        ["striker", "nonStriker"].forEach(function (actor) {
            const at = script.along(play.tracks[actor], t);
            assertSeen(view, at.x, at.z, actor + " at " + t);
        });
    });
    assert.ok(filmed(play, party, END).fov < filmed(play, party, 4000).fov);
});
