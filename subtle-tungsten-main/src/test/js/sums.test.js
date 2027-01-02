// The 3D stage's sums (static/moments3d/sums.js) that turn a bat as one thing and that ease a movement, which need no
// picture. It's an ES module, so it's imported, where the other scripts are loaded into a context
const { describe, test, before } = require("node:test");
const assert = require("node:assert/strict");
const path = require("node:path");
const { pathToFileURL } = require("node:url");

let sums;

before(async function () {
    sums = await import(pathToFileURL(path.join(__dirname, "../../main/resources/static/moments3d/sums.js")));
});

function near(actual, expected) {
    actual.forEach(function (value, i) {
        assert.ok(Math.abs(value - expected[i]) < 1e-9, `${actual} isn't ${expected}`);
    });
}

const DOWN = [0, -1, 0];
const BOWLER = [1, 0, 0];
const UP = [0, 1, 0];
const KEEPER = [-1, 0, 0];
const OFF = [0, 0, 1];
const LEG = [0, 0, -1];

describe("turning a vector", () => {
    test("goes round the axis the way a right hand's fingers curl", () => {
        near(sums.turned3(DOWN, OFF, Math.PI / 2), BOWLER);
        near(sums.turned3(OFF, UP, Math.PI / 2), BOWLER);
    });

    test("leaves the axis where it is", () => {
        near(sums.turned3(UP, UP, 1.3), UP);
    });
});

describe("the turn between two bats", () => {
    // A bat hanging down with its face to the bowler, and one swung up to point at the bowler with its face to the sky
    test("is about the one axis that takes both the blade and the face", () => {
        const turn = sums.turnBetween(DOWN, BOWLER, BOWLER, UP);
        near(turn.axis, OFF);
        assert.ok(Math.abs(turn.angle - Math.PI / 2) < 1e-9);
    });

    test("carries each direction to where the other bat has it", () => {
        const from = sums.unit3([-.33, -.94, .04]);
        const face = sums.square3(BOWLER, from);
        const to = sums.unit3([.55, .05, .83]);
        const toFace = sums.square3([.83, 0, -.55], to);
        const turn = sums.turnBetween(from, face, to, toFace);
        near(sums.turned3(from, turn.axis, turn.angle), to);
        near(sums.turned3(face, turn.axis, turn.angle), toFace);
    });

    test("is the short way round", () => {
        // Three quarters of a turn one way is a quarter the other
        const turn = sums.turnBetween(DOWN, BOWLER, KEEPER, DOWN);
        near(turn.axis, LEG);
        assert.ok(Math.abs(turn.angle - Math.PI / 2) < 1e-9);
    });

    test("is no turn at all between two bats held alike", () => {
        assert.equal(sums.turnBetween(DOWN, BOWLER, DOWN, BOWLER).angle, 0);
    });

    test("is half a turn about the blade for a bat turned back to front", () => {
        const turn = sums.turnBetween(DOWN, BOWLER, DOWN, KEEPER);
        assert.equal(turn.angle, Math.PI);
        near(sums.turned3(BOWLER, turn.axis, turn.angle), KEEPER);
        near(sums.turned3(DOWN, turn.axis, turn.angle), DOWN);
    });

    test("is half a turn for a bat swung from straight down to straight up", () => {
        const turn = sums.turnBetween(DOWN, BOWLER, UP, KEEPER);
        assert.equal(turn.angle, Math.PI);
        near(sums.turned3(DOWN, turn.axis, turn.angle), UP);
        near(sums.turned3(BOWLER, turn.axis, turn.angle), KEEPER);
    });
});

describe("squaring a direction to another", () => {
    test("takes out what lies along it", () => {
        near(sums.square3([1, 1, 0], UP), BOWLER);
    });

    test("gives what it's told to when there's nothing left", () => {
        assert.deepEqual(sums.square3(UP, UP, OFF), OFF);
    });
});

describe("settling", () => {
    test("starts where it was and ends where it's going", () => {
        assert.equal(sums.settle(100, 500, 100), 0);
        assert.equal(sums.settle(100, 500, 500), 1);
        assert.equal(sums.settle(100, 500, 0), 0);
        assert.equal(sums.settle(100, 500, 900), 1);
    });

    test("gets there in half the time, goes past by as much as it's told and comes back", () => {
        assert.ok(Math.abs(sums.settle(0, 400, 200, .2) - 1.2) < 1e-9);
        assert.ok(Math.abs(sums.settle(0, 400, 200) - 1.1) < 1e-9);
        let before = 0;
        for (let x = 10; x <= 200; x += 10) {
            const now = sums.settle(0, 400, x, .2);
            assert.ok(now > before, "still on its way out at " + x);
            before = now;
        }
        for (let x = 210; x <= 400; x += 10) {
            const now = sums.settle(0, 400, x, .2);
            assert.ok(now < before && now >= 1, "on its way back at " + x);
            before = now;
        }
    });

    test("is an ease with no more to it when there's nothing to go past by", () => {
        for (let x = 0; x <= 400; x += 25) {
            assert.ok(Math.abs(sums.settle(0, 400, x, 0) - sums.smooth(0, 200, x)) < 1e-9);
        }
    });

    test("never jumps", () => {
        for (let x = 0; x < 400; x++) {
            assert.ok(Math.abs(sums.settle(0, 400, x + 1, .2) - sums.settle(0, 400, x, .2)) < .02, "at " + x);
        }
    });
});

describe("a bump", () => {
    test("is nothing before and after, and all of itself at its peak", () => {
        assert.equal(sums.bump(100, 200, 500, 100), 0);
        assert.equal(sums.bump(100, 200, 500, 200), 1);
        assert.equal(sums.bump(100, 200, 500, 500), 0);
        assert.equal(sums.bump(100, 200, 500, 50), 0);
        assert.equal(sums.bump(100, 200, 500, 900), 0);
    });

    test("rises to its peak and falls from it", () => {
        assert.ok(sums.bump(100, 200, 500, 150) > sums.bump(100, 200, 500, 120));
        assert.ok(sums.bump(100, 200, 500, 300) > sums.bump(100, 200, 500, 400));
        assert.ok(Math.abs(sums.bump(100, 200, 500, 350) - .5) < 1e-9);
    });
});

describe("a hand kept out of the body", () => {
    const HEAD = .72;

    test("stays where it is outside the trunk and the head", () => {
        [[.25, .3, .04], [0, .3, .3], [.07, -.2, .17], [0, 1, .3], [-.3, 1.1, 0], [0, HEAD, .25]].forEach((hand) => {
            assert.deepEqual(sums.outOfBody(hand, HEAD), hand);
        });
    });

    test("comes out of the chest at the front, at the height it was sent to", () => {
        const out = sums.outOfBody([0, .3, 0], HEAD);
        near(out, [0, .3, .17]);
        const aside = sums.outOfBody([.05, .3, .02], HEAD);
        assert.equal(aside[1], .3);
        assert.ok(aside[2] > .1 && aside[0] > .05, `${aside} isn't in front and to the same side`);
        assert.ok(Math.abs(Math.hypot(aside[0] / .2, aside[2] / .17) - 1) < 1e-9, `${aside} isn't on the chest`);
    });

    test("comes out of the head in front of the face", () => {
        const out = sums.outOfBody([0, HEAD - .02, .01], HEAD);
        assert.ok(Math.abs(Math.hypot(out[0], out[1] - HEAD, out[2]) - .19) < 1e-9, `${out} isn't clear of the head`);
        assert.ok(out[2] > .18, `${out} isn't in front`);
        near(sums.outOfBody([0, HEAD, 0], HEAD), [0, HEAD, .19]);
    });

    test("is moved no way at all as it first touches, so it never jumps", () => {
        for (let angle = 0; angle < 2 * Math.PI; angle += .3) {
            const at = [.2 * Math.cos(angle), .3, .17 * Math.sin(angle)];
            const inside = [at[0] * .999, .3, at[2] * .999];
            const out = sums.outOfBody(inside, HEAD);
            assert.ok(Math.hypot(out[0] - at[0], out[2] - at[2]) < .002, `${out} has jumped from ${at}`);
        }
        for (let height = -.2; height < 1; height += .01) {
            const out = sums.outOfBody([.1, height, .1], HEAD);
            const next = sums.outOfBody([.1, height + .01, .1], HEAD);
            assert.ok(Math.hypot(out[0] - next[0], out[1] - next[1], out[2] - next[2]) < .03,
                    `${out} to ${next} is a jump at ${height}`);
        }
    });
});
