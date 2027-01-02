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
    for (let t = 4000; t <= END; t += 50) {
        const view = filmed(play, party, t);
        ["striker", "nonStriker"].forEach(function (actor) {
            const at = script.along(play.tracks[actor], t);
            assertSeen(view, at.x, at.z, actor + " at " + t);
        });
        // The lens closes in gently, and doesn't stop dead as they meet
        if (t > 4050) {
            const lens = [t - 100, t - 50, t].map(function (when) {
                return filmed(play, party, when).fov;
            });
            assert.ok(Math.abs(lens[0] - 2 * lens[1] + lens[2]) < .4, "the lens jerks at " + t);
        }
    }
    assert.ok(filmed(play, party, END).fov < filmed(play, party, 4000).fov);
});

// The picture the camera that follows the play has of a ball at a time
function followed(play, t) {
    return cameras.CAMERAS.WIDE(cameras.viewOf(play, shot("WIDE", BAT, FIELDED_END), t), script.along(play.ball, t));
}

const FIELDED = 5500;
const FIELDED_END = 9000;
const DEEP = { x: -44, z: 20 };
// Picked up and thrown in to the keeper, as the director has a fielder do it
const THROWN_IN = [{ t: FIELDED + 350, x: DEEP.x, y: 1.3, z: DEEP.z }, { t: FIELDED + 2150, x: 0, y: 1, z: 11 }];

// A ball hit in the air to a fielder on the leg side rope while the batters run, and what the ball does after it gets
// there, which is nothing unless it's given
function hitToTheDeep(cues, after) {
    const made = {
        seed: 1, durationMs: FIELDED_END, end: "A", ground: { boundaryM: 64 }, cast: {},
        tracks: [{ actor: "ball", keyframes: [{ t: RELEASE, x: 0, y: 2, z: -9 }, { t: BAT, x: 0, y: .7, z: 9 },
            { t: 4300, x: DEEP.x / 2, y: 9, z: 14 }, { t: FIELDED, x: DEEP.x, y: 1, z: DEEP.z }].concat(after || []) },
        moving("bowler", [[0, -1, -20], [RELEASE, -1, -9], [RELEASE + 900, -1.2, -4]]),
        moving("striker", [[BAT + 100, .3, 9], [BAT + 3000, .8, -9]]),
        moving("nonStriker", [[BAT + 100, 1.5, -9], [BAT + 3000, 1.2, 9]]), still("keeper", 0, 11),
        still("umpire", 0, -12), still("DEEP_SQUARE_LEG", DEEP.x, DEEP.z)],
        cues: [{ t: RELEASE, kind: "RELEASE" }, { t: BAT, kind: "BAT", detail: "PULL" }].concat(cues),
        shots: [shot("WIDE", BAT, FIELDED_END)]
    };
    return script.prepare(made, script.groundOf(made, null));
}

function assertBallSeen(play, t) {
    const ball = script.along(play.ball, t);
    const view = followed(play, t);
    [ball.y, 0].forEach(function (y) {
        const at = inPicture(view, ball.x, y, ball.z);
        assert.ok(Math.abs(at.across) <= 1 && Math.abs(at.up) <= 1, "at " + t + " and " + y + "m up: "
                + JSON.stringify(at));
    });
}

test("a ball that is followed is led, and one that has stopped is looked at where it is", function () {
    const play = hitToTheDeep([]);
    const flying = cameras.leading(play.ball, 4000);
    const ball = script.along(play.ball, 4000);
    // Ahead of it on its way out to the leg side
    assert.ok(flying.x < ball.x - 2, JSON.stringify(flying));
    const held = cameras.leading(play.ball, FIELDED + 300);
    assert.ok(Math.hypot(held.x - DEEP.x, held.z - DEEP.z) < 1e-9);
    // Not yet let go, it is where it starts from
    const start = cameras.leading(play.ball, 0);
    assert.ok(Math.hypot(start.x, start.y - 2, start.z + 9) < 1e-9);
});

test("a ball comes to rest by degrees once it has stopped, and not at all if it's picked up and thrown", function () {
    const play = hitToTheDeep([]);
    assert.equal(cameras.resting(play.ball, 4000), 0);
    assert.equal(cameras.resting(play.ball, FIELDED), 0);
    assert.equal(cameras.resting(play.ball, FIELDED + 300), 0);
    const nearly = cameras.resting(play.ball, FIELDED + 600);
    assert.ok(nearly > 0 && nearly < 1, String(nearly));
    assert.equal(cameras.resting(play.ball, FIELDED + 1300), 1);
    const thrown = hitToTheDeep([], THROWN_IN);
    for (let t = BAT; t < FIELDED + 2150; t += 50) {
        assert.equal(cameras.resting(thrown.ball, t), 0, "at " + t);
    }
    // In the keeper's gloves it is
    assert.equal(cameras.resting(thrown.ball, FIELDED + 2150 + 1300), 1);
});

test("the camera that follows the play has the whole pitch until the ball has left it", function () {
    const view = followed(hitToTheDeep([]), BAT);
    [[.3, 9], [1.5, -9], [0, 11], [0, -12]].forEach(function (place) {
        assertSeen(view, place[0], place[1], "whoever is at " + place);
    });
});

test("the camera that follows the play keeps a ball in the picture out to the deep and back in", function () {
    const play = hitToTheDeep([], THROWN_IN);
    for (let t = BAT; t <= FIELDED_END; t += 100) {
        assertBallSeen(play, t);
    }
    // The throw brings it back to the pitch, with the batters it was racing
    const back = followed(play, FIELDED_END);
    [[.8, -9], [1.2, 9], [0, 11]].forEach(function (place) {
        assertSeen(back, place[0], place[1], "whoever is at " + place);
    });
});

test("the camera that follows the play goes back to the batters while a fielder only holds the ball", function () {
    const play = hitToTheDeep([]);
    assertBallSeen(play, FIELDED - 300);
    const held = followed(play, FIELDED + 1300);
    ["striker", "nonStriker"].forEach(function (actor) {
        const at = script.along(play.tracks[actor], FIELDED + 1300);
        assertSeen(held, at.x, at.z, actor);
    });
});

test("the camera that follows the play closes in on a catch, which is where it ends", function () {
    const caught = hitToTheDeep([{ t: FIELDED, kind: "CATCH", actor: "DEEP_SQUARE_LEG" }]);
    const flying = followed(caught, 4600);
    const taken = followed(caught, FIELDED + 1300);
    assert.ok(taken.fov < flying.fov);
    assert.ok(Math.hypot(taken.at[0] - DEEP.x, taken.at[2] - DEEP.z) < 1e-6);
    assertSeen(taken, DEEP.x, DEEP.z, "the catcher");
    for (let t = BAT; t <= FIELDED_END; t += 100) {
        assertBallSeen(caught, t);
    }
});

test("the camera that follows the play turns no faster than a camera can be turned", function () {
    [hitToTheDeep([]), hitToTheDeep([], THROWN_IN),
        hitToTheDeep([{ t: FIELDED, kind: "CATCH", actor: "DEEP_SQUARE_LEG" }])].forEach(function (play) {
        for (let t = BAT; t < FIELDED_END; t += 16) {
            const now = followed(play, t);
            const next = followed(play, t + 16);
            // What it looks at next is never more than a twelfth of the picture from what it looks at now
            const moved = inPicture(now, next.at[0], next.at[1], next.at[2]);
            assert.ok(Math.abs(moved.across) < .085 && Math.abs(moved.up) < .085, "at " + t + ": "
                    + JSON.stringify(moved));
            assert.ok(Math.abs(next.fov - now.fov) < 1, "the lens at " + t);
        }
    });
});

// Hit to the cover boundary's edge, picked up, held while the batters run a second, and thrown in, as the director has
// a run out going for two
function runForTwo() {
    const play = hitToTheDeep([{ t: FIELDED, kind: "GATHER", actor: "DEEP_SQUARE_LEG" }],
            [{ t: FIELDED + 350, x: DEEP.x, y: 1.3, z: DEEP.z }, { t: FIELDED + 1250, x: DEEP.x, y: 1.3, z: DEEP.z },
                { t: FIELDED + 2950, x: 0, y: 1, z: 11 }]);
    play.tracks.striker = script.prepare({ tracks: [moving("striker", [[BAT + 100, .3, 9], [BAT + 2900, 1.7, -8.5],
        [BAT + 3100, 1.7, -8.5], [BAT + 5700, 1.7, 7]])] }, play.ground).tracks.striker;
    return play;
}

test("the running of more than one is all in one picture, with the ball and the whole pitch", function () {
    const play = runForTwo();
    for (let t = BAT; t <= FIELDED_END; t += 50) {
        const view = followed(play, t);
        [[1.7, -8.5], [1.7, 8.5], [-1.2, -8.5], [-1.2, 8.5]].forEach(function (place) {
            assertSeen(view, place[0], place[1], "a batter at " + place + " at " + t);
        });
        assertBallSeen(play, t);
    }
});

test("a ball held and then thrown in doesn't swing the running's camera out and back again", function () {
    const play = runForTwo();
    const from = followed(play, BAT).from;
    let turnedBack = 0;
    let way = 0;
    let before = followed(play, BAT);
    for (let t = BAT + 16; t <= FIELDED_END; t += 16) {
        const now = followed(play, t);
        assert.deepEqual(now.from, from, "the camera stays where it is");
        const moved = inPicture(before, now.at[0], now.at[1], now.at[2]);
        // A hundredth of the picture in a frame is a turn of half its width in a second
        assert.ok(Math.hypot(moved.across, moved.up) < .012, "at " + t + ": " + JSON.stringify(moved));
        if (Math.abs(moved.across) > 1e-4) {
            turnedBack += way && Math.sign(moved.across) !== way ? 1 : 0;
            way = Math.sign(moved.across);
        }
        before = now;
    }
    // Out with the ball, and back with the throw
    assert.ok(turnedBack <= 1, "it turned back " + turnedBack + " times");
});

test("a catch's camera moves in on the catcher as the ball comes down", function () {
    const again = shot("CATCH", 4000, 4750);
    const play = playing([still("COVER", 25, -8)], [{ t: 4500, kind: "CATCH", actor: "COVER" }], [again],
            { x: 25, z: -8 });
    const far = function (view) {
        return Math.hypot(view.from[0] - 25, view.from[2] + 8);
    };
    assert.ok(far(filmed(play, again, 4750)) < far(filmed(play, again, 4400)));
    assert.ok(far(filmed(play, again, 4400)) < far(filmed(play, again, 4000)));
});
